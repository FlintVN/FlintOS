
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>
#include <math.h>
#include <string.h>
#include <unistd.h>

#include "flint_native.h"
#include "flint_java_object.h"
#include "flint_array_object.h"
#include "flint_gfx_hooks.h"
#include "flintos_conf.h"
#include "flintos_hal_devices.h"
#include "k230_log.h"
#include "k230_vg_lite_graphics.h"

#include "vg_lite.h"
extern "C" {
#include "k_type.h"
#include "k_video_comm.h"
#include "k_vb_comm.h"
#include "mpi_vb_api.h"
#include "mpi_sys_api.h"
}

/*
 * VG Lite (GC265) 2D backend for the ARGB8888 drawing path.
 *
 * Display surfaces: the first time a Java display buffer is presented it gets
 * a GPU shadow in VB memory (a copy of the Java pixels); from then on every
 * Graphics drawing into that buffer draws into the shadow, with clear/fill and
 * simple geometry on the GPU and everything else on the software rasterizer.
 * Off-screen surfaces (images) never get a shadow, so drawImage() keeps
 * reading coherent Java pixels.
 *
 * Scanout: a master canvas accumulates each present's dirty rectangle (a GPU
 * blit from a shadow, or a CPU copy from a Java buffer without one), then one
 * full-frame blit publishes it into a ring slot that the display HAL hands to
 * the VO.  The GC265 blit is not bit-exact (it scales by 255/256), so slots
 * are never copied from each other; the master is only written by dirty-rect
 * composites and the error stays one quantization step instead of drifting.
 *
 * The VO may read a slot until the frame after it is shown: present() never
 * reuses the shown slot, the one shown before it, or a slot still queued for
 * display (see k230GfxFrameConsumed()).
 */

#define VG_SLOTS                4
#define VG_FRAME_BYTES          ((size_t)DISPLAY_WIDTH * DISPLAY_HEIGHT * 4u)
/* 3 live apps x 2 double-buffered display surfaces + 1 transient surface
 * while an app switches screens + VG_SLOTS + the master canvas (18.4 MB). */
#define VG_POOL_BLOCKS          (6 + 1 + VG_SLOTS + 1)
#define VG_SLOT_WAIT_MS         50

struct VgBlock {
    vg_lite_buffer_t buf;
    uint8_t *pixels;
    uint64_t phys;
    k_vb_blk_handle block;
};

struct VgSurface {
    VgBlock mem;
    const void *javaData;
    void *owner;
    VgSurface *next;
};

struct VgSlot {
    VgBlock mem;
    uint32_t seq;   /* publish sequence number, 0 = never published */
};

typedef class : public JObject {
public:
    int32_t getX() { return getFieldByIndex(0)->getInt32(); }
    int32_t getY() { return getFieldByIndex(1)->getInt32(); }
    int32_t getW() { return getFieldByIndex(2)->getInt32(); }
    int32_t getH() { return getFieldByIndex(3)->getInt32(); }
    int32_t getClipX1() { return getFieldByIndex(4)->getInt32(); }
    int32_t getClipY1() { return getFieldByIndex(5)->getInt32(); }
    int32_t getClipX2() { return getClipX1() + getFieldByIndex(6)->getInt32() - 1; }
    int32_t getClipY2() { return getClipY1() + getFieldByIndex(7)->getInt32() - 1; }
    uint8_t *getDataPtr() { return (uint8_t *)((jbyteArray)getFieldByIndex(8)->getObj())->getData(); }
} *JGraphics;

enum VgState { VG_UNINIT, VG_READY, VG_FAILED };

static pthread_mutex_t g_vgLock = PTHREAD_MUTEX_INITIALIZER;
static volatile VgState g_state = VG_UNINIT;
static uint32_t g_poolId = VB_INVALID_POOLID;
static VgSurface *g_surfaces = NULL;
static VgBlock g_master;
static bool g_masterValid = false;  /* master holds a complete frame */
static VgSlot g_slots[VG_SLOTS];
static int g_cur = -1;              /* last published slot */
static uint32_t g_seq = 0;          /* last published sequence number */
/* Slot sequence numbers have their own lock so the display thread never
 * waits behind a GPU operation (g_vgLock is held across vg_lite_finish).
 * Lock order: g_vgLock, then g_seqLock. */
static pthread_mutex_t g_seqLock = PTHREAD_MUTEX_INITIALIZER;
static uint32_t g_shownSeq = 0;     /* newest slot consumed by the HAL */
static uint32_t g_prevShownSeq = 0; /* the one consumed before it */

static inline uint32_t argbToVgColor(uint32_t argb) {
    return (argb & 0xFF00FF00u) | ((argb & 0x000000FFu) << 16) | ((argb >> 16) & 0x000000FFu);
}

static void vgFreeBlock(VgBlock *b) {
    if (b->pixels != NULL) {
        vg_lite_unmap(&b->buf);
        kd_mpi_sys_munmap(b->pixels, (k_u32)VG_FRAME_BYTES);
    }
    if (b->block != VB_INVALID_HANDLE)
        kd_mpi_vb_release_block(b->block);
    memset(b, 0, sizeof(*b));
    b->block = VB_INVALID_HANDLE;
}

/* One full-screen ARGB buffer from the VB pool, mapped for the CPU and GPU.
 * The VO only scans buffers owned by a VB pool. */
static bool vgAllocBlock(VgBlock *b) {
    memset(b, 0, sizeof(*b));
    b->block = kd_mpi_vb_get_block(g_poolId, (k_u32)VG_FRAME_BYTES, NULL);
    if (b->block == VB_INVALID_HANDLE) return false;
    b->phys = kd_mpi_vb_handle_to_phyaddr(b->block);
    /* vg_lite_buffer_t.address is 32 bits wide. */
    if (b->phys == 0 || b->phys + VG_FRAME_BYTES > 0x100000000ull) {
        vgFreeBlock(b);
        return false;
    }
    b->pixels = (uint8_t *)kd_mpi_sys_mmap(b->phys, (k_u32)VG_FRAME_BYTES);
    if (b->pixels == NULL) {
        vgFreeBlock(b);
        return false;
    }
    b->buf.width = DISPLAY_WIDTH;
    b->buf.height = DISPLAY_HEIGHT;
    b->buf.stride = DISPLAY_WIDTH * 4;
    b->buf.format = VG_LITE_BGRA8888;
    b->buf.memory = b->pixels;
    b->buf.address = (uint32_t)b->phys;
    if (vg_lite_map(&b->buf, VG_LITE_MAP_USER_MEMORY, -1) != VG_LITE_SUCCESS) {
        kd_mpi_sys_munmap(b->pixels, (k_u32)VG_FRAME_BYTES);
        b->pixels = NULL;
        vgFreeBlock(b);
        return false;
    }
    return true;
}

/* Initializes the GPU, the pool, the master canvas and the scanout ring all
 * at once.  If anything fails the backend stays off for good, so no surface
 * ever gets a shadow and every present takes the coherent Java-buffer path. */
static bool vgEnsureReadyLocked(void) {
    if (g_state != VG_UNINIT) return g_state == VG_READY;
    g_state = VG_FAILED;

    vg_lite_error_t err = vg_lite_init(DISPLAY_WIDTH, DISPLAY_HEIGHT);
    if (err != VG_LITE_SUCCESS) {
        k230_logf("[VGLite] init failed err=%d, software rendering\r\n", (int)err);
        return false;
    }

    k_vb_pool_config cfg;
    memset(&cfg, 0, sizeof(cfg));
    cfg.blk_cnt = VG_POOL_BLOCKS;
    cfg.blk_size = VG_FRAME_BYTES;
    cfg.mode = VB_REMAP_MODE_NOCACHE;
    g_poolId = kd_mpi_vb_create_pool(&cfg);

    bool ok = (g_poolId != VB_INVALID_POOLID) && vgAllocBlock(&g_master);
    for (int i = 0; ok && i < VG_SLOTS; i++)
        ok = vgAllocBlock(&g_slots[i].mem);
    if (!ok) {
        for (int i = 0; i < VG_SLOTS; i++)
            vgFreeBlock(&g_slots[i].mem);
        vgFreeBlock(&g_master);
        if (g_poolId != VB_INVALID_POOLID)
            kd_mpi_vb_destory_pool(g_poolId);
        g_poolId = VB_INVALID_POOLID;
        vg_lite_close();
        k230_logf("[VGLite] scanout buffers unavailable, software rendering\r\n");
        return false;
    }

    g_state = VG_READY;
    k230_logf("[VGLite] ready: pool=%u, %d slots + master\r\n", (unsigned)g_poolId, VG_SLOTS);
    return true;
}

static VgSurface *vgFindLocked(const void *javaData) {
    for (VgSurface *s = g_surfaces; s != NULL; s = s->next) {
        if (s->javaData == javaData) return s;
    }
    return NULL;
}

/* Looks up the shadow of the surface a Graphics draws into. */
static VgSurface *vgFindGraphicsLocked(JGraphics g) {
    if (g->getW() != DISPLAY_WIDTH || g->getH() != DISPLAY_HEIGHT) return NULL;
    return vgFindLocked(g->getDataPtr());
}

/* Gives a display buffer its GPU shadow, starting from the Java pixels so no
 * earlier software drawing is lost.  NULL when the pool is exhausted: that
 * surface then stays on the Java buffer. */
static VgSurface *vgCreateShadowLocked(void *flint, const void *javaData) {
    VgSurface *s = (VgSurface *)calloc(1, sizeof(VgSurface));
    if (s == NULL) return NULL;
    if (!vgAllocBlock(&s->mem)) {
        free(s);
        return NULL;
    }
    memcpy(s->mem.pixels, javaData, VG_FRAME_BYTES);
    s->javaData = javaData;
    s->owner = flint;
    s->next = g_surfaces;
    g_surfaces = s;
    return s;
}

static void vgScissor(int32_t x1, int32_t y1, int32_t x2, int32_t y2) {
    /* x2/y2 exclusive.  vg_lite_clear(NULL) and vg_lite_blit_rect clip to the
     * last scissor even when scissoring is disabled, so every GPU operation
     * programs its own. */
    vg_lite_set_scissor(x1, y1, x2, y2);
}

static void vgScissorClip(JGraphics g) {
    vgScissor(g->getClipX1(), g->getClipY1(), g->getClipX2() + 1, g->getClipY2() + 1);
}

static void *vgMapSurface(void *flint, void *graphics, void *javaData, int32_t width, int32_t height) {
    (void)flint;
    if (g_state != VG_READY || width != DISPLAY_WIDTH || height != DISPLAY_HEIGHT) return javaData;
    pthread_mutex_lock(&g_vgLock);
    VgSurface *s = vgFindLocked(javaData);
    void *ret = (s != NULL) ? s->mem.pixels : javaData;
    pthread_mutex_unlock(&g_vgLock);
    (void)graphics;
    return ret;
}

/* Mirrors the software clear: a full clear ignores the clip, a rectangle is
 * clipped, and the result is always opaque. */
static bool vgClear(void *flint, void *graphics, uint32_t color, bool hasColor,
                    int32_t x, int32_t y, int32_t w, int32_t h, bool hasRect) {
    (void)flint;
    if (g_state != VG_READY) return false;
    JGraphics g = (JGraphics)graphics;

    pthread_mutex_lock(&g_vgLock);
    VgSurface *s = vgFindGraphicsLocked(g);
    bool ok = false;
    if (s != NULL) {
        uint32_t vgColor = argbToVgColor(0xFF000000u | (hasColor ? color : 0));
        if (!hasRect || (x == 0 && y == 0 && w == DISPLAY_WIDTH && h == DISPLAY_HEIGHT)) {
            vgScissor(0, 0, DISPLAY_WIDTH, DISPLAY_HEIGHT);
            ok = (vg_lite_clear(&s->mem.buf, NULL, vgColor) == VG_LITE_SUCCESS);
        }
        else {
            vgScissorClip(g);
            vg_lite_rectangle_t rect = { x, y, w, h };
            ok = (vg_lite_clear(&s->mem.buf, &rect, vgColor) == VG_LITE_SUCCESS);
        }
        /* The software rasterizer shares this surface: wait for the GPU before
         * returning so later CPU writes are not erased by a pending command. */
        if (ok) ok = (vg_lite_finish() == VG_LITE_SUCCESS);
        vg_lite_disable_scissor();
    }
    pthread_mutex_unlock(&g_vgLock);
    return ok;
}

static bool vgFillRect(void *flint, void *graphics, uint32_t color,
                       int32_t x, int32_t y, int32_t w, int32_t h) {
    (void)flint;
    if (g_state != VG_READY || (color >> 24) != 0xFF) return false;
    if (w <= 0 || h <= 0) return true;
    JGraphics g = (JGraphics)graphics;

    pthread_mutex_lock(&g_vgLock);
    VgSurface *s = vgFindGraphicsLocked(g);
    bool ok = false;
    if (s != NULL) {
        vgScissorClip(g);
        vg_lite_rectangle_t rect = { x + g->getX(), y + g->getY(), w, h };
        ok = (vg_lite_clear(&s->mem.buf, &rect, argbToVgColor(color)) == VG_LITE_SUCCESS);
        if (ok) ok = (vg_lite_finish() == VG_LITE_SUCCESS);
        vg_lite_disable_scissor();
    }
    pthread_mutex_unlock(&g_vgLock);
    return ok;
}

/* ---- geometry ---------------------------------------------------------- */

/* ---- canonical paths -------------------------------------------------
 * The GC265 v1.8 driver wedges when path *data* changes between draws, but is
 * stable when one persistent path is drawn with different matrices.  All
 * hardware geometry therefore uses constant unit paths + a 3x3 matrix.
 */
static uint8_t g_rectD[64], g_circleD[256], g_qTLD[64], g_qTRD[64], g_qBRD[64], g_qBLD[64], g_lineD[64];
static int g_rectL, g_circleL, g_qTLL, g_qTRL, g_qBRL, g_qBLL, g_lineL;
static vg_lite_path_t g_rectP, g_circleP, g_qTLP, g_qTRP, g_qBRP, g_qBLP, g_lineP;
static bool g_canonInited = false;

static void canonPutOp(uint8_t *d, int *n, uint16_t op) { memcpy(d + *n, &op, 2); *n += 2; }
static void canonPutPt(uint8_t *d, int *n, int16_t v) { memcpy(d + *n, &v, 2); *n += 2; }

static void vgCanonInit(void) {
    if (g_canonInited) return;
    g_canonInited = true;

    int n = 0;
    canonPutOp(g_rectD, &n, VLC_OP_MOVE); canonPutPt(g_rectD, &n, 0); canonPutPt(g_rectD, &n, 0);
    canonPutOp(g_rectD, &n, VLC_OP_LINE); canonPutPt(g_rectD, &n, 100); canonPutPt(g_rectD, &n, 0);
    canonPutOp(g_rectD, &n, VLC_OP_LINE); canonPutPt(g_rectD, &n, 100); canonPutPt(g_rectD, &n, 100);
    canonPutOp(g_rectD, &n, VLC_OP_LINE); canonPutPt(g_rectD, &n, 0); canonPutPt(g_rectD, &n, 100);
    canonPutOp(g_rectD, &n, VLC_OP_CLOSE); canonPutOp(g_rectD, &n, VLC_OP_END);
    g_rectL = n;

    n = 0;
    canonPutOp(g_circleD, &n, VLC_OP_MOVE); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 500);
    canonPutOp(g_circleD, &n, VLC_OP_CUBIC); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 776); canonPutPt(g_circleD, &n, 776); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 500); canonPutPt(g_circleD, &n, 1000);
    canonPutOp(g_circleD, &n, VLC_OP_CUBIC); canonPutPt(g_circleD, &n, 224); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 0); canonPutPt(g_circleD, &n, 776); canonPutPt(g_circleD, &n, 0); canonPutPt(g_circleD, &n, 500);
    canonPutOp(g_circleD, &n, VLC_OP_CUBIC); canonPutPt(g_circleD, &n, 0); canonPutPt(g_circleD, &n, 224); canonPutPt(g_circleD, &n, 224); canonPutPt(g_circleD, &n, 0); canonPutPt(g_circleD, &n, 500); canonPutPt(g_circleD, &n, 0);
    canonPutOp(g_circleD, &n, VLC_OP_CUBIC); canonPutPt(g_circleD, &n, 776); canonPutPt(g_circleD, &n, 0); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 224); canonPutPt(g_circleD, &n, 1000); canonPutPt(g_circleD, &n, 500);
    canonPutOp(g_circleD, &n, VLC_OP_CLOSE); canonPutOp(g_circleD, &n, VLC_OP_END);
    g_circleL = n;

    /* Four positively-oriented quarter discs (no mirrored matrices). */
    n = 0; /* TL: center (500,500), left (0,500), top (500,0) */
    canonPutOp(g_qTLD, &n, VLC_OP_MOVE); canonPutPt(g_qTLD, &n, 500); canonPutPt(g_qTLD, &n, 500);
    canonPutOp(g_qTLD, &n, VLC_OP_LINE); canonPutPt(g_qTLD, &n, 0); canonPutPt(g_qTLD, &n, 500);
    canonPutOp(g_qTLD, &n, VLC_OP_CUBIC); canonPutPt(g_qTLD, &n, 0); canonPutPt(g_qTLD, &n, 224); canonPutPt(g_qTLD, &n, 224); canonPutPt(g_qTLD, &n, 0); canonPutPt(g_qTLD, &n, 500); canonPutPt(g_qTLD, &n, 0);
    canonPutOp(g_qTLD, &n, VLC_OP_LINE); canonPutPt(g_qTLD, &n, 500); canonPutPt(g_qTLD, &n, 500);
    canonPutOp(g_qTLD, &n, VLC_OP_CLOSE); canonPutOp(g_qTLD, &n, VLC_OP_END);
    g_qTLL = n;

    n = 0; /* TR: center (0,500), right (500,500), top (0,0) */
    canonPutOp(g_qTRD, &n, VLC_OP_MOVE); canonPutPt(g_qTRD, &n, 0); canonPutPt(g_qTRD, &n, 500);
    canonPutOp(g_qTRD, &n, VLC_OP_LINE); canonPutPt(g_qTRD, &n, 500); canonPutPt(g_qTRD, &n, 500);
    canonPutOp(g_qTRD, &n, VLC_OP_CUBIC); canonPutPt(g_qTRD, &n, 500); canonPutPt(g_qTRD, &n, 224); canonPutPt(g_qTRD, &n, 276); canonPutPt(g_qTRD, &n, 0); canonPutPt(g_qTRD, &n, 0); canonPutPt(g_qTRD, &n, 0);
    canonPutOp(g_qTRD, &n, VLC_OP_LINE); canonPutPt(g_qTRD, &n, 0); canonPutPt(g_qTRD, &n, 500);
    canonPutOp(g_qTRD, &n, VLC_OP_CLOSE); canonPutOp(g_qTRD, &n, VLC_OP_END);
    g_qTRL = n;

    n = 0; /* BR: center (0,0), right (500,0), bottom (0,500) */
    canonPutOp(g_qBRD, &n, VLC_OP_MOVE); canonPutPt(g_qBRD, &n, 0); canonPutPt(g_qBRD, &n, 0);
    canonPutOp(g_qBRD, &n, VLC_OP_LINE); canonPutPt(g_qBRD, &n, 500); canonPutPt(g_qBRD, &n, 0);
    canonPutOp(g_qBRD, &n, VLC_OP_CUBIC); canonPutPt(g_qBRD, &n, 500); canonPutPt(g_qBRD, &n, 276); canonPutPt(g_qBRD, &n, 276); canonPutPt(g_qBRD, &n, 500); canonPutPt(g_qBRD, &n, 0); canonPutPt(g_qBRD, &n, 500);
    canonPutOp(g_qBRD, &n, VLC_OP_LINE); canonPutPt(g_qBRD, &n, 0); canonPutPt(g_qBRD, &n, 0);
    canonPutOp(g_qBRD, &n, VLC_OP_CLOSE); canonPutOp(g_qBRD, &n, VLC_OP_END);
    g_qBRL = n;

    n = 0; /* BL: center (500,0), left (0,0), bottom (500,500) */
    canonPutOp(g_qBLD, &n, VLC_OP_MOVE); canonPutPt(g_qBLD, &n, 500); canonPutPt(g_qBLD, &n, 0);
    canonPutOp(g_qBLD, &n, VLC_OP_LINE); canonPutPt(g_qBLD, &n, 0); canonPutPt(g_qBLD, &n, 0);
    canonPutOp(g_qBLD, &n, VLC_OP_CUBIC); canonPutPt(g_qBLD, &n, 0); canonPutPt(g_qBLD, &n, 276); canonPutPt(g_qBLD, &n, 224); canonPutPt(g_qBLD, &n, 500); canonPutPt(g_qBLD, &n, 500); canonPutPt(g_qBLD, &n, 500);
    canonPutOp(g_qBLD, &n, VLC_OP_LINE); canonPutPt(g_qBLD, &n, 500); canonPutPt(g_qBLD, &n, 0);
    canonPutOp(g_qBLD, &n, VLC_OP_CLOSE); canonPutOp(g_qBLD, &n, VLC_OP_END);
    g_qBLL = n;

    n = 0;
    canonPutOp(g_lineD, &n, VLC_OP_MOVE); canonPutPt(g_lineD, &n, 0); canonPutPt(g_lineD, &n, 0);
    canonPutOp(g_lineD, &n, VLC_OP_LINE); canonPutPt(g_lineD, &n, 100); canonPutPt(g_lineD, &n, 0);
    canonPutOp(g_lineD, &n, VLC_OP_LINE); canonPutPt(g_lineD, &n, 100); canonPutPt(g_lineD, &n, 1);
    canonPutOp(g_lineD, &n, VLC_OP_LINE); canonPutPt(g_lineD, &n, 0); canonPutPt(g_lineD, &n, 1);
    canonPutOp(g_lineD, &n, VLC_OP_CLOSE); canonPutOp(g_lineD, &n, VLC_OP_END);
    g_lineL = n;

    memset(&g_rectP, 0, sizeof(g_rectP));
    memset(&g_circleP, 0, sizeof(g_circleP));
    memset(&g_qTLP, 0, sizeof(g_qTLP));
    memset(&g_qTRP, 0, sizeof(g_qTRP));
    memset(&g_qBRP, 0, sizeof(g_qBRP));
    memset(&g_qBLP, 0, sizeof(g_qBLP));
    memset(&g_lineP, 0, sizeof(g_lineP));
    vg_lite_init_path(&g_rectP, VG_LITE_S16, VG_LITE_HIGH, g_rectL, g_rectD, 0, 0, 100, 100);
    vg_lite_init_path(&g_circleP, VG_LITE_S16, VG_LITE_HIGH, g_circleL, g_circleD, 0, 0, 1000, 1000);
    vg_lite_init_path(&g_qTLP, VG_LITE_S16, VG_LITE_HIGH, g_qTLL, g_qTLD, 0, 0, 500, 500);
    vg_lite_init_path(&g_qTRP, VG_LITE_S16, VG_LITE_HIGH, g_qTRL, g_qTRD, 0, 0, 500, 500);
    vg_lite_init_path(&g_qBRP, VG_LITE_S16, VG_LITE_HIGH, g_qBRL, g_qBRD, 0, 0, 500, 500);
    vg_lite_init_path(&g_qBLP, VG_LITE_S16, VG_LITE_HIGH, g_qBLL, g_qBLD, 0, 0, 500, 500);
    vg_lite_init_path(&g_lineP, VG_LITE_S16, VG_LITE_HIGH, g_lineL, g_lineD, 0, 0, 100, 1);
}

static void matRect(vg_lite_matrix_t *m, float x, float y, float w, float h) {
    vg_lite_identity(m);
    vg_lite_translate(x, y, m);
    vg_lite_scale(w / 100.0f, h / 100.0f, m);
}

static void matEllipse(vg_lite_matrix_t *m, float x, float y, float w, float h) {
    vg_lite_identity(m);
    vg_lite_translate(x, y, m);
    vg_lite_scale(w / 1000.0f, h / 1000.0f, m);
}

static void matTS(vg_lite_matrix_t *m, float x, float y, float s) {
    vg_lite_identity(m);
    vg_lite_translate(x, y, m);
    vg_lite_scale(s, s, m);
}

static void matLine(vg_lite_matrix_t *m, float x1, float y1, float x2, float y2) {
    const float dx = x2 - x1, dy = y2 - y1;
    const float len = sqrtf(dx * dx + dy * dy);
    const float angle = atan2f(dy, dx) * 180.0f / 3.14159265358979f;
    vg_lite_identity(m);
    vg_lite_translate(x1, y1, m);
    vg_lite_rotate(angle, m);
    vg_lite_scale((len < 0.01f ? 0.01f : len) / 100.0f, 1.0f, m);
}

static bool drawCanon(VgSurface *s, vg_lite_path_t *p, vg_lite_matrix_t *m,
                      vg_lite_blend_t blend, uint32_t color) {
    if (vg_lite_draw(&s->mem.buf, p, VG_LITE_FILL_NON_ZERO, m, blend,
                     argbToVgColor(color)) != VG_LITE_SUCCESS)
        return false;
    return vg_lite_finish() == VG_LITE_SUCCESS;
}

static bool vgDrawRectClears(VgSurface *s, JGraphics g, uint32_t color,
                             int32_t x, int32_t y, int32_t w, int32_t h) {
    if ((color >> 24) != 0xFF) return false;
    if (w <= 0 || h <= 0) return true;
    x += g->getX();
    y += g->getY();

    const uint32_t vgColor = argbToVgColor(color);
    vg_lite_rectangle_t rects[4];
    int n = 0;
    rects[n++] = { x, y, w, 1 };
    if (h > 1) rects[n++] = { x, y + h - 1, w, 1 };
    if (h > 2) {
        rects[n++] = { x, y + 1, 1, h - 2 };
        if (w > 1) rects[n++] = { x + w - 1, y + 1, 1, h - 2 };
    }
    vgScissorClip(g);
    bool ok = true;
    for (int i = 0; ok && i < n; i++)
        ok = (vg_lite_clear(&s->mem.buf, &rects[i], vgColor) == VG_LITE_SUCCESS);
    if (ok) ok = (vg_lite_finish() == VG_LITE_SUCCESS);
    vg_lite_disable_scissor();
    return ok;
}

static bool vgGeometry(void *flint, void *graphics, int32_t op, uint32_t color,
                       int32_t x, int32_t y, int32_t w, int32_t h,
                       int32_t r1, int32_t r2, int32_t r3, int32_t r4,
                       float startAngle, float sweepAngle,
                       const void *points, int32_t pointCount) {
    (void)flint; (void)startAngle; (void)sweepAngle; (void)points; (void)pointCount;
    if (g_state != VG_READY) return false;

    /* Outlines, arcs and polygons keep the software path: the GC265 driver in
     * this firmware hangs on EVEN_ODD ring paths and alpha path fills. */
    if (op != FLINT_GFX_OP_DRAW_RECT && op != FLINT_GFX_OP_DRAW_LINE &&
        op != FLINT_GFX_OP_FILL_ROUND_RECT && op != FLINT_GFX_OP_FILL_ELLIPSE)
        return false;

    JGraphics g = (JGraphics)graphics;
    const uint32_t alpha = color >> 24;
    if (op != FLINT_GFX_OP_DRAW_RECT && alpha == 0) return true;
    if (op != FLINT_GFX_OP_DRAW_LINE && op != FLINT_GFX_OP_DRAW_RECT && (w <= 0 || h <= 0)) return true;
    if (op == FLINT_GFX_OP_DRAW_LINE && x == w && y == h) return true;

    int32_t r = 0;
    if (op == FLINT_GFX_OP_FILL_ROUND_RECT) {
        if (r1 != r2 || r1 != r3 || r1 != r4) return false; /* per-corner radii -> software */
        const int32_t maxR = (w < h ? w : h) / 2;
        r = r1 > maxR ? maxR : (r1 < 0 ? 0 : r1);
    }

    pthread_mutex_lock(&g_vgLock);
    VgSurface *s = vgFindGraphicsLocked(g);
    if (s == NULL) {
        pthread_mutex_unlock(&g_vgLock);
        return false;
    }
    if (op == FLINT_GFX_OP_DRAW_RECT) {
        bool ok = vgDrawRectClears(s, g, color, x, y, w, h);
        pthread_mutex_unlock(&g_vgLock);
        return ok;
    }

    const int32_t ox = g->getX(), oy = g->getY();
    const int32_t fx = x + ox, fy = y + oy;
    const int32_t cx1 = g->getClipX1(), cy1 = g->getClipY1();
    const int32_t cx2 = g->getClipX2(), cy2 = g->getClipY2();

    /* Clip cull. */
    int32_t bx1, by1, bx2, by2;
    if (op == FLINT_GFX_OP_DRAW_LINE) {
        bx1 = (x < w ? x : w) + ox; bx2 = (x > w ? x : w) + ox;
        by1 = (y < h ? y : h) + oy; by2 = (y > h ? y : h) + oy;
    }
    else {
        bx1 = fx; by1 = fy; bx2 = fx + w; by2 = fy + h;
    }
    if (bx2 < cx1 || bx1 > cx2 || by2 < cy1 || by1 > cy2) {
        pthread_mutex_unlock(&g_vgLock);
        return true;
    }

    const vg_lite_blend_t blend = (alpha == 0xFF) ? VG_LITE_BLEND_NONE : VG_LITE_BLEND_NORMAL_LVGL;
    vgScissor(cx1, cy1, cx2 + 1, cy2 + 1);
    vgCanonInit();
    vg_lite_matrix_t m;
    bool ok;
    if (op == FLINT_GFX_OP_FILL_ELLIPSE) {
        matEllipse(&m, (float)fx, (float)fy, (float)w, (float)h);
        ok = drawCanon(s, &g_circleP, &m, blend, color);
    }
    else if (op == FLINT_GFX_OP_DRAW_LINE) {
        matLine(&m, (float)fx, (float)fy, (float)(w + ox), (float)(h + oy));
        ok = drawCanon(s, &g_lineP, &m, blend, color);
    }
    else if (r == 0) {
        matRect(&m, (float)fx, (float)fy, (float)w, (float)h);
        ok = drawCanon(s, &g_rectP, &m, blend, color);
    }
    else {
        const float fw = (float)w, fh = (float)h, fr = (float)r;
        /* Non-overlapping body pieces followed by the four corners. */
        matRect(&m, (float)fx + fr, (float)fy, fw - 2 * fr, fh);
        ok = drawCanon(s, &g_rectP, &m, blend, color);
        matRect(&m, (float)fx, (float)fy + fr, fr, fh - 2 * fr);
        if (ok) ok = drawCanon(s, &g_rectP, &m, blend, color);
        matRect(&m, (float)fx + fw - fr, (float)fy + fr, fr, fh - 2 * fr);
        if (ok) ok = drawCanon(s, &g_rectP, &m, blend, color);
        const float qs = fr / 500.0f;
        matTS(&m, (float)fx, (float)fy, qs);
        if (ok) ok = drawCanon(s, &g_qTLP, &m, blend, color);
        matTS(&m, (float)fx + fw - fr, (float)fy, qs);
        if (ok) ok = drawCanon(s, &g_qTRP, &m, blend, color);
        matTS(&m, (float)fx + fw - fr, (float)fy + fh - fr, qs);
        if (ok) ok = drawCanon(s, &g_qBRP, &m, blend, color);
        matTS(&m, (float)fx, (float)fy + fh - fr, qs);
        if (ok) ok = drawCanon(s, &g_qBLP, &m, blend, color);
    }
    vg_lite_disable_scissor();
    pthread_mutex_unlock(&g_vgLock);
    return ok;
}

/* ---- scanout ------------------------------------------------------------ */

static bool vgBlit(vg_lite_buffer_t *dst, vg_lite_buffer_t *src,
                   int32_t x1, int32_t y1, int32_t x2, int32_t y2) {
    /* rect.x/y is the source offset; the destination is the translated
     * matrix origin. */
    vg_lite_rectangle_t rect = { x1, y1, x2 - x1, y2 - y1 };
    vg_lite_matrix_t matrix;
    vg_lite_identity(&matrix);
    vg_lite_translate((vg_lite_float_t)x1, (vg_lite_float_t)y1, &matrix);
    vgScissor(x1, y1, x2, y2);
    return vg_lite_blit_rect(dst, src, &rect, &matrix, VG_LITE_BLEND_NONE,
                             0xFFFFFFFFu, VG_LITE_FILTER_POINT) == VG_LITE_SUCCESS;
}

/* Caller holds g_seqLock. */
static bool vgSlotFreeLocked(int i) {
    const uint32_t seq = g_slots[i].seq;
    return seq == 0 || (seq < g_shownSeq && seq != g_prevShownSeq);
}

static int vgFindFreeSlotLocked(void) {
    int slot = -1;
    pthread_mutex_lock(&g_seqLock);
    for (int k = 1; k <= VG_SLOTS && slot < 0; k++) {
        int i = (g_cur + k + VG_SLOTS) % VG_SLOTS;
        if (vgSlotFreeLocked(i)) slot = i;
    }
    pthread_mutex_unlock(&g_seqLock);
    return slot;
}

static bool vgPresent(void *flint, const void *javaData, int32_t width, int32_t height,
                      int32_t x, int32_t y, int32_t w, int32_t h,
                      FlintGfxSurfaceInfo *info) {
    if (javaData == NULL || width != DISPLAY_WIDTH || height != DISPLAY_HEIGHT) return false;
    /* Java buffers are only ARGB8888 when the display runs in that format. */
    const HAL::Display *disp = HAL::Devices::display();
    if (disp == NULL || disp->bytesPerPixel() != 4) return false;

    int32_t x1 = x < 0 ? 0 : x;
    int32_t y1 = y < 0 ? 0 : y;
    int32_t x2 = x + w > DISPLAY_WIDTH ? DISPLAY_WIDTH : x + w;
    int32_t y2 = y + h > DISPLAY_HEIGHT ? DISPLAY_HEIGHT : y + h;
    if (x1 >= x2 || y1 >= y2) return false;

    pthread_mutex_lock(&g_vgLock);
    if (!vgEnsureReadyLocked()) {
        pthread_mutex_unlock(&g_vgLock);
        return false;
    }

    VgSurface *s = vgFindLocked(javaData);
    if (s == NULL)
        s = vgCreateShadowLocked(flint, javaData);

    /* The first frame takes the whole surface so it is never partly black. */
    if (!g_masterValid) {
        x1 = 0; y1 = 0; x2 = DISPLAY_WIDTH; y2 = DISPLAY_HEIGHT;
    }

    /* Composite the dirty rectangle into the master canvas. */
    bool ok;
    if (s != NULL)
        ok = vgBlit(&g_master.buf, &s->mem.buf, x1, y1, x2, y2);
    else {
        /* No shadow (pool exhausted): copy the Java pixels on the CPU so the
         * display stays in ARGB scanout instead of toggling modes. */
        const size_t row = (size_t)(x2 - x1) * 4u;
        for (int32_t yy = y1; yy < y2; yy++) {
            size_t off = ((size_t)yy * DISPLAY_WIDTH + (size_t)x1) * 4u;
            memcpy(g_master.pixels + off, (const uint8_t *)javaData + off, row);
        }
        ok = true;
    }

    /* Wait (briefly, without the lock) for a slot the VO cannot be reading. */
    int slot = vgFindFreeSlotLocked();
    for (int waited = 0; ok && slot < 0 && waited < VG_SLOT_WAIT_MS; waited++) {
        pthread_mutex_unlock(&g_vgLock);
        usleep(1000);
        pthread_mutex_lock(&g_vgLock);
        slot = vgFindFreeSlotLocked();
    }
    if (slot < 0) /* display thread stalled: fall back to plain ring order */
        slot = (g_cur + 1) % VG_SLOTS;

    if (ok) ok = vgBlit(&g_slots[slot].mem.buf, &g_master.buf, 0, 0, DISPLAY_WIDTH, DISPLAY_HEIGHT);
    if (ok) ok = (vg_lite_finish() == VG_LITE_SUCCESS);
    vg_lite_disable_scissor();

    if (ok) {
        g_masterValid = true;
        g_cur = slot;
        pthread_mutex_lock(&g_seqLock);
        g_slots[slot].seq = ++g_seq;
        pthread_mutex_unlock(&g_seqLock);
        info->virt = g_slots[slot].mem.pixels;
        info->phys = g_slots[slot].mem.phys;
        info->width = DISPLAY_WIDTH;
        info->height = DISPLAY_HEIGHT;
        info->stride = DISPLAY_WIDTH * 4;
        info->bpp = 4;
    }
    else if (s == NULL) {
        /* Nothing points at GPU memory for this surface: the Java buffer is
         * coherent and the caller can show it directly. */
    }
    else {
        /* The shadow is authoritative; show the last complete frame rather
         * than the stale Java buffer. */
        if (g_cur >= 0) {
            info->virt = g_slots[g_cur].mem.pixels;
            info->phys = g_slots[g_cur].mem.phys;
            info->width = DISPLAY_WIDTH;
            info->height = DISPLAY_HEIGHT;
            info->stride = DISPLAY_WIDTH * 4;
            info->bpp = 4;
            ok = true;
        }
        k230_logf("[VGLite] present blit failed\r\n");
    }
    pthread_mutex_unlock(&g_vgLock);
    return ok;
}

uint32_t k230GfxPoolId(void) {
    return g_poolId;
}

void k230GfxFrameConsumed(uint64_t phys) {
    /* Slot addresses are fixed once the backend is ready. */
    pthread_mutex_lock(&g_seqLock);
    for (int i = 0; i < VG_SLOTS; i++) {
        if (g_slots[i].mem.phys == phys && g_slots[i].seq > g_shownSeq) {
            g_prevShownSeq = g_shownSeq;
            g_shownSeq = g_slots[i].seq;
            break;
        }
    }
    pthread_mutex_unlock(&g_seqLock);
}

static FlintGfxHooks g_hooks = {
    vgMapSurface,
    vgClear,
    vgFillRect,
    vgGeometry,
    vgPresent,
};

extern "C" FlintGfxHooks *FlintGfxGetHooks(void) {
    return &g_hooks;
}

extern "C" void FlintGfxReleaseProcess(void *flint) {
    pthread_mutex_lock(&g_vgLock);
    VgSurface **link = &g_surfaces;
    bool finished = false;
    while (*link != NULL) {
        VgSurface *s = *link;
        if (s->owner == flint) {
            if (!finished) {
                vg_lite_finish();
                finished = true;
            }
            *link = s->next;
            vgFreeBlock(&s->mem);
            free(s);
        }
        else
            link = &s->next;
    }
    pthread_mutex_unlock(&g_vgLock);
}
