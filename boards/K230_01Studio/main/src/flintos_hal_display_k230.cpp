#include <stdio.h>
#include <stddef.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <errno.h>
#include <sys/mman.h>
#include <sys/ioctl.h>
#include "flintos_conf.h"
#include "flint_system_api.h"
#include "flintos_hal_display_k230.h"
#include "k230_log.h"

#ifdef K230_USE_MPP
extern "C" {
#include "k_module.h"
#include "k_type.h"
#include "k_vb_comm.h"
#include "k_video_comm.h"
#include "k_sys_comm.h"
#include "k_vo_comm.h"
#include "k_connector_comm.h"
#include "mpi_vb_api.h"
#include "mpi_sys_api.h"
#include "mpi_vo_api.h"
#include "mpi_connector_api.h"
}
#endif

#ifdef FLINT_GFX_VG_LITE
#include "k230_vg_lite_graphics.h"
#endif

/*
 * K230 display for the 01Studio CanMV K230 board: ST7701 480x800 MIPI DSI
 * panel driven through the RT-Smart v1.8 VO/connector ioctl ABI, showing the
 * 800x480 landscape UI rotated by 90 degrees.
 *
 * Two output modes share OSD layer 3:
 *  - wire mode: the CPU rotates ARGB8888 Java pixels into an RGB888 (or, if
 *    the OSD rejects it, RGB565_LE) portrait framebuffer;
 *  - ARGB scanout: complete 800x480 ARGB8888 frames from the VG Lite backend
 *    are inserted as-is and the GDMA engine rotates them (no CPU copy).
 *
 * The host build (no MPP) draws RGB565 into /dev/fb0 when one exists.
 */

/* Source format of Java surfaces: 2 = RGB565, 4 = ARGB8888.  Decided in
 * init() before the VM starts, so the whole system agrees. */
static uint8_t g_sourceBpp = 2;

#ifdef K230_USE_MPP

#define LCD_PHYS_W 480
#define LCD_PHYS_H 800
static_assert(LCD_PHYS_W == DISPLAY_HEIGHT && LCD_PHYS_H == DISPLAY_WIDTH,
              "the panel shows the UI rotated by 90 degrees");

/* CanMV K230 v1.8: layers 0..3 are Video, layers 4..7 are OSD0..OSD3 */
static const uint32_t OSD_ID = 7;
/* CanMV K230 v1.8 ST7701 480x800 MIPI connector_type */
static const uint32_t CONNECTOR_ST7701_480X800 = 0x2413c190u;

/*
 * The board compiles against the big/mpp headers, but the v1.8 RT-Smart
 * runtime has a different ABI.  ioctl numbers and layouts were recovered from
 * the vendor runtime; _IOC_SIZE of each number is checked below.
 */
enum : uint32_t {
    VO_IOC_SET_DEV_ATTR    = 0xc0044f00u, /* uint32 GDMA rotation: 0 none, 2 = 90 deg */
    VO_IOC_SET_LAYER_ATTR  = 0xc0204f04u, /* k_vo_osd_attr_v18 */
    VO_IOC_ENABLE_LAYER    = 0xc0044f06u, /* uint32 layer id */
    VO_IOC_DISABLE_LAYER   = 0xc0044f07u, /* uint32 layer id */
    VO_IOC_INSERT_FRAME    = 0xc0e84f08u, /* k_vo_chn_frame_v18 */
    CONN_IOC_GET_INFO      = 0xc04c5300u, /* 76-byte connector info */
    CONN_IOC_INIT          = 0x40145301u, /* uint32[5] */
    CONN_IOC_POWER         = 0x40045303u, /* uint32 on/off */
};
#define IOC_SIZE(cmd) (((cmd) >> 16) & 0x3FFFu)

static const uint32_t GDMA_ROTATE_NONE = 0;
static const uint32_t GDMA_ROTATE_90 = 2;

/*
 * v1.8 reads the first 32 bytes as k_vo_layer_attr:
 *   layer_id(0) position(4) img_size(12) pixel_format(20)
 *   func(24) global_alpha(28) rot_buf_nr(29) rot_buf_bpp(30)
 * Full offset 24 is `func` (GDMA rotation), NOT a row stride; the real row
 * stride is carried by k_video_frame.stride[0] (bytes).
 */
struct k_vo_osd_attr_v18 {
    uint32_t osd_id;
    k_vo_video_osd_attr attr;
};

struct k_vo_chn_frame_v18 {
    uint32_t chn_id;
    uint32_t reserved;
    k_video_frame_info vf_info;
};

static_assert(sizeof(k_vo_video_osd_attr) == 28, "unexpected k_vo_video_osd_attr size");
static_assert(offsetof(k_vo_video_osd_attr, pixel_format) == 16, "unexpected pixel_format offset");
static_assert(offsetof(k_vo_video_osd_attr, stride) == 20, "unexpected stride offset");
static_assert(offsetof(k_vo_video_osd_attr, global_alptha) == 24, "unexpected global_alptha offset");
static_assert(sizeof(k_vo_osd_attr_v18) == IOC_SIZE(VO_IOC_SET_LAYER_ATTR), "unexpected v1.8 OSD attr size");
static_assert(offsetof(k_vo_osd_attr_v18, attr) == 4, "unexpected v1.8 attr offset");
static_assert(sizeof(k_vo_chn_frame_v18) == IOC_SIZE(VO_IOC_INSERT_FRAME), "unexpected v1.8 frame size");
static_assert(IOC_SIZE(CONN_IOC_GET_INFO) == 76 && IOC_SIZE(CONN_IOC_INIT) == 20, "unexpected connector ABI");
static_assert((int)PIXEL_FORMAT_RGB_888 == 3, "unexpected PIXEL_FORMAT_RGB_888 value");
static_assert((int)PIXEL_FORMAT_RGB_565_LE == 300, "unexpected PIXEL_FORMAT_RGB_565_LE value");

static int g_vo_fd = -1;
static bool mpp_ready = false;

/* Wire-mode framebuffer (portrait, one VB block). */
static k_u32 g_vb_pool_id = VB_INVALID_POOLID;
static k_vb_blk_handle g_vb_block = VB_INVALID_HANDLE;
static uint8_t *vo_fb_vaddr = NULL;
static uint32_t g_voFbSize = 0;
static k_video_frame_info g_vf_info;
static k_pixel_format g_wireFmt = PIXEL_FORMAT_RGB_888;
static uint32_t g_wireBpp = 3;

/* ARGB scanout state.  g_lastFrame is the last complete frame handed to
 * writePhysical(); it repaints the wire framebuffer when leaving ARGB mode. */
static bool g_argbActive = false;
static int g_argbFailures = 0;
static const uint32_t *g_lastFrame = NULL;
static uint16_t g_lastFrameStride = 0;

/*
 * Destination-major staging row.  The VO framebuffer is NOCACHE MMZ, so a
 * scattered 3-byte store per pixel would cost one 32-byte sector per pixel.
 * Building one contiguous destination row here keeps full-frame traffic at
 * ~1.15 MB instead of ~37 MB.  File-static because the DisplaySrv thread has
 * only a small stack.
 */
static uint8_t g_row888[LCD_PHYS_W * 3];

static void writeArgb8888ToRgb888Rotated(uint32_t x, uint32_t y, uint32_t w, uint32_t h,
                                         const uint32_t *src, uint32_t srcStride) {
    const uint32_t dstStride = LCD_PHYS_W * 3;
    uint32_t dx0 = (LCD_PHYS_W - 1) - (y + h - 1);
    uint8_t *dstBase = vo_fb_vaddr + x * dstStride + dx0 * 3;

    for (uint32_t i = 0; i < w; i++) {
        uint8_t *d = g_row888;
        for (uint32_t j = 0; j < h; j++) {
            uint32_t c = src[(h - 1 - j) * srcStride + i];
            d[0] = (uint8_t)(c >> 16);
            d[1] = (uint8_t)(c >> 8);
            d[2] = (uint8_t)c;
            d += 3;
        }
        memcpy(dstBase + i * dstStride, g_row888, h * 3);
    }
}

static void writeArgb8888To565Rotated(uint32_t x, uint32_t y, uint32_t w, uint32_t h,
                                      const uint32_t *src, uint32_t srcStride) {
    uint16_t *fb = (uint16_t *)vo_fb_vaddr;
    for (uint32_t row = 0; row < h; row++) {
        const uint32_t *srow = &src[row * srcStride];
        uint32_t dx = (LCD_PHYS_W - 1) - (y + row);
        for (uint32_t col = 0; col < w; col++) {
            uint32_t c = srow[col];
            fb[(x + col) * LCD_PHYS_W + dx] =
                (uint16_t)(((c >> 8) & 0xF800) | ((c >> 5) & 0x07E0) | ((c >> 3) & 0x1F));
        }
    }
}

static int insertFrame(const k_video_frame_info *vf) {
    k_vo_chn_frame_v18 arg;
    memset(&arg, 0, sizeof(arg));
    arg.chn_id = OSD_ID;
    memcpy(&arg.vf_info, vf, sizeof(k_video_frame_info));
    return ioctl(g_vo_fd, VO_IOC_INSERT_FRAME, &arg);
}

/* Converts an already clipped ARGB rectangle into the wire framebuffer and
 * shows it. */
static void showWireRect(uint32_t x, uint32_t y, uint32_t w, uint32_t h,
                         const uint32_t *src, uint32_t srcStride) {
    if (g_wireFmt == PIXEL_FORMAT_RGB_888)
        writeArgb8888ToRgb888Rotated(x, y, w, h, src, srcStride);
    else
        writeArgb8888To565Rotated(x, y, w, h, src, srcStride);
    insertFrame(&g_vf_info);
}

static int applyOsdAttr(k_pixel_format fmt, uint32_t width, uint32_t height) {
    k_vo_osd_attr_v18 osd;
    memset(&osd, 0, sizeof(osd));
    osd.osd_id = OSD_ID;
    osd.attr.global_alptha = 0xff;
    ((uint8_t *)&osd)[29] = 2; /* rot_buf_nr */
    ((uint8_t *)&osd)[30] = 4; /* rot_buf_bpp */
    osd.attr.pixel_format = fmt;
    osd.attr.stride = 0;       /* v1.8 offset 24 is func = 0: inherit device rotation */
    osd.attr.img_size.width = width;
    osd.attr.img_size.height = height;
    return ioctl(g_vo_fd, VO_IOC_SET_LAYER_ATTR, &osd);
}

/* Reconfigures the OSD layer; returns 0 on success.  Resetting the device
 * rotation is best effort (its result was never required at boot); asking
 * for GDMA rotation must succeed. */
static int setOsdMode(uint32_t rotation, k_pixel_format fmt, uint32_t width, uint32_t height) {
    uint32_t rot = rotation;
    uint32_t osd = OSD_ID;
    int r1 = ioctl(g_vo_fd, VO_IOC_SET_DEV_ATTR, &rot);
    ioctl(g_vo_fd, VO_IOC_DISABLE_LAYER, &osd);
    int r2 = applyOsdAttr(fmt, width, height);
    int r3 = ioctl(g_vo_fd, VO_IOC_ENABLE_LAYER, &osd);
    if ((r1 != 0 && rotation != GDMA_ROTATE_NONE) || r2 != 0 || r3 != 0) {
        k230_logf("[K230Display] OSD mode rot=%u fmt=%d: dev=%d attr=%d enable=%d\r\n",
                  (unsigned)rotation, (int)fmt, r1, r2, r3);
        return -1;
    }
    return 0;
}

/* Back to wire mode, repainting the whole panel from the last ARGB frame so
 * nothing outside the next dirty rectangle is left black. */
static void restoreWireMode(void) {
    k230_logf("[K230Display] leaving ARGB scanout\r\n");
    setOsdMode(GDMA_ROTATE_NONE, g_wireFmt, LCD_PHYS_W, LCD_PHYS_H);
    g_argbActive = false;
    if (g_lastFrame != NULL)
        showWireRect(0, 0, DISPLAY_WIDTH, DISPLAY_HEIGHT, g_lastFrame, g_lastFrameStride);
    else
        insertFrame(&g_vf_info);
}

/* Logical 800x480 ARGB8888 layer, rotated onto the portrait panel by GDMA. */
static bool enableArgbScanout(void) {
    if (setOsdMode(GDMA_ROTATE_90, PIXEL_FORMAT_ARGB_8888, DISPLAY_WIDTH, DISPLAY_HEIGHT) != 0) {
        restoreWireMode();
        return false;
    }
    memset(vo_fb_vaddr, 0, g_voFbSize);
    g_argbActive = true;
    k230_logf("[K230Display] ARGB scanout active\r\n");
    return true;
}

static void releaseMpp(void) {
    if (vo_fb_vaddr != NULL) kd_mpi_sys_munmap(vo_fb_vaddr, g_voFbSize);
    if (g_vb_block != VB_INVALID_HANDLE) kd_mpi_vb_release_block(g_vb_block);
    if (g_vb_pool_id != VB_INVALID_POOLID) kd_mpi_vb_destory_pool(g_vb_pool_id);
    if (g_vo_fd >= 0) close(g_vo_fd);
    vo_fb_vaddr = NULL;
    g_vb_block = VB_INVALID_HANDLE;
    g_vb_pool_id = VB_INVALID_POOLID;
    g_vo_fd = -1;
}

static bool initConnector(void) {
    kd_display_reset();
    kd_display_set_backlight();
    usleep(100000);

    int conn_fd = open("/dev/connector", O_RDWR);
    if (conn_fd < 0) {
        k230_logf("[K230Display] open(/dev/connector) failed errno=%d\r\n", errno);
        return false;
    }

    uint8_t info[IOC_SIZE(CONN_IOC_GET_INFO)];
    memset(info, 0, sizeof(info));
    memcpy(info + 32, &CONNECTOR_ST7701_480X800, 4);
    int r1 = ioctl(conn_fd, CONN_IOC_GET_INFO, info);

    uint32_t init_arg[5];
    memset(init_arg, 0, sizeof(init_arg));
    memcpy(&init_arg[0], info + 32, 4); /* connector type */
    memcpy(&init_arg[1], info + 72, 4); /* device id */
    int r2 = ioctl(conn_fd, CONN_IOC_INIT, init_arg);

    uint32_t pwr = 1;
    int r3 = ioctl(conn_fd, CONN_IOC_POWER, &pwr);
    close(conn_fd);

    /* Logged but not fatal: the panel has come up with non-zero returns
     * here, and a dead connector shows up as a failed frame insert. */
    if (r1 != 0 || r2 != 0 || r3 != 0)
        k230_logf("[K230Display] connector info=%d init=%d power=%d\r\n", r1, r2, r3);
    return true;
}

static bool initMppDisplay(void) {
    if (!initConnector()) return false;

    g_vo_fd = open("/dev/vo_device", O_RDWR);
    if (g_vo_fd < 0) {
        k230_logf("[K230Display] open(/dev/vo_device) failed errno=%d\r\n", errno);
        return false;
    }

    /* Sized for the largest layer format (ARGB8888 800x480), which the VO's
     * rotation buffers also use. */
    k_u32 blk_size = ((k_u32)DISPLAY_WIDTH * DISPLAY_HEIGHT * 4 + 4096) & ~0xFFFu;

    k_vb_config vb_cfg;
    memset(&vb_cfg, 0, sizeof(vb_cfg));
    vb_cfg.max_pool_cnt = 10;
    vb_cfg.comm_pool[0].blk_cnt = 4;
    vb_cfg.comm_pool[0].blk_size = blk_size;
    vb_cfg.comm_pool[0].mode = VB_REMAP_MODE_NOCACHE;
    kd_mpi_vb_set_config(&vb_cfg);
    int ret = kd_mpi_vb_init();
    if (ret != 0) /* already initialized by the runtime: keep going */
        k230_logf("[K230Display] kd_mpi_vb_init ret=0x%x\r\n", ret);

    k_vb_pool_config pool_cfg;
    memset(&pool_cfg, 0, sizeof(pool_cfg));
    pool_cfg.blk_cnt = 1;
    pool_cfg.blk_size = blk_size;
    pool_cfg.mode = VB_REMAP_MODE_NOCACHE;
    g_vb_pool_id = kd_mpi_vb_create_pool(&pool_cfg);
    if (g_vb_pool_id == VB_INVALID_POOLID) {
        k230_logf("[K230Display] kd_mpi_vb_create_pool failed\r\n");
        releaseMpp();
        return false;
    }

    g_vb_block = kd_mpi_vb_get_block(g_vb_pool_id, blk_size, NULL);
    k_u64 phys = (g_vb_block != VB_INVALID_HANDLE) ? kd_mpi_vb_handle_to_phyaddr(g_vb_block) : 0;
    vo_fb_vaddr = phys ? (uint8_t *)kd_mpi_sys_mmap(phys, blk_size) : NULL;
    if (vo_fb_vaddr == NULL) {
        k230_logf("[K230Display] framebuffer allocation failed\r\n");
        releaseMpp();
        return false;
    }
    g_voFbSize = blk_size;
    memset(vo_fb_vaddr, 0, blk_size);

    memset(&g_vf_info, 0, sizeof(g_vf_info));
    g_vf_info.mod_id = K_ID_VO;
    g_vf_info.pool_id = g_vb_pool_id;
    g_vf_info.v_frame.width = LCD_PHYS_W;
    g_vf_info.v_frame.height = LCD_PHYS_H;
    g_vf_info.v_frame.phys_addr[0] = phys;

    /* RGB888 wire format, falling back to RGB565_LE if the OSD rejects it. */
    static const k_pixel_format formats[] = { PIXEL_FORMAT_RGB_888, PIXEL_FORMAT_RGB_565_LE };
    for (k_pixel_format fmt : formats) {
        g_wireFmt = fmt;
        g_wireBpp = (fmt == PIXEL_FORMAT_RGB_888) ? 3 : 2;
        g_vf_info.v_frame.pixel_format = fmt;
        g_vf_info.v_frame.stride[0] = LCD_PHYS_W * g_wireBpp;
        if (setOsdMode(GDMA_ROTATE_NONE, fmt, LCD_PHYS_W, LCD_PHYS_H) == 0 && insertFrame(&g_vf_info) == 0) {
            k230_logf("[K230Display] ready: wire=%s, ARGB8888 source\r\n",
                      fmt == PIXEL_FORMAT_RGB_888 ? "RGB888" : "RGB565_LE");
            return true;
        }
    }

    uint32_t osd = OSD_ID;
    ioctl(g_vo_fd, VO_IOC_DISABLE_LAYER, &osd);
    k230_logf("[K230Display] OSD rejected every wire format, display disabled\r\n");
    releaseMpp();
    return false;
}

#else /* !K230_USE_MPP: host build */

static int fb_fd = -1;
static uint16_t *fb_mmap_ptr = NULL;

#endif /* K230_USE_MPP */

void K230Display::init(void) const {
#ifdef K230_USE_MPP
    mpp_ready = initMppDisplay();
    g_sourceBpp = mpp_ready ? 4 : 2;
#else
    g_sourceBpp = 2;
    size_t fb_size = (size_t)DISPLAY_WIDTH * DISPLAY_HEIGHT * 2;
    fb_fd = open("/dev/fb0", O_RDWR);
    if (fb_fd >= 0) {
        fb_mmap_ptr = (uint16_t *)mmap(NULL, fb_size, PROT_READ | PROT_WRITE, MAP_SHARED, fb_fd, 0);
        if (fb_mmap_ptr == MAP_FAILED) {
            fb_mmap_ptr = NULL;
            close(fb_fd);
            fb_fd = -1;
        }
    }
    k230_logf("[K230Display] host: %dx%d RGB565 (fb0=%s)\n",
              DISPLAY_WIDTH, DISPLAY_HEIGHT, fb_mmap_ptr ? "mapped" : "none");
#endif
}

void K230Display::brightness(uint8_t value) const {
    /* The runtime only exposes "backlight on"; there is no dimming control. */
#ifdef K230_USE_MPP
    if (value > 0) kd_display_set_backlight();
#else
    (void)value;
#endif
}

uint8_t K230Display::bytesPerPixel(void) const {
    return g_sourceBpp;
}

bool K230Display::writePhysical(uint16_t x, uint16_t y, uint16_t w, uint16_t h,
                                uint64_t physAddr, uint8_t *virt, uint16_t stride,
                                uint8_t bpp) const {
#if defined(K230_USE_MPP) && defined(FLINT_GFX_VG_LITE)
    if (!mpp_ready || bpp != 4 || physAddr == 0 || virt == NULL) return false;

    g_lastFrame = (const uint32_t *)virt;
    g_lastFrameStride = stride;

    if (g_argbFailures < 3) {
        if (g_argbActive || enableArgbScanout()) {
            k_video_frame_info vf;
            memset(&vf, 0, sizeof(vf));
            vf.mod_id = K_ID_VO;
            vf.pool_id = k230GfxPoolId();
            vf.v_frame.width = DISPLAY_WIDTH;
            vf.v_frame.height = DISPLAY_HEIGHT;
            vf.v_frame.stride[0] = (k_u32)stride * 4;
            vf.v_frame.pixel_format = PIXEL_FORMAT_ARGB_8888;
            vf.v_frame.phys_addr[0] = physAddr;
            int ret = insertFrame(&vf);
            if (ret == 0) {
                k230GfxFrameConsumed(physAddr);
                return true;
            }
            k230_logf("[K230Display] ARGB insert failed ret=0x%x\r\n", ret);
            restoreWireMode();
        }
        /* Either path above already repainted the whole frame. */
        if (++g_argbFailures == 3)
            k230_logf("[K230Display] ARGB scanout disabled, CPU rotation from now on\r\n");
        k230GfxFrameConsumed(physAddr);
        return true;
    }

    /* Wire mode for good: copy only the dirty rectangle of the frame. */
    if (x < DISPLAY_WIDTH && y < DISPLAY_HEIGHT) {
        uint32_t cw = (x + w <= DISPLAY_WIDTH) ? w : (uint32_t)(DISPLAY_WIDTH - x);
        uint32_t ch = (y + h <= DISPLAY_HEIGHT) ? h : (uint32_t)(DISPLAY_HEIGHT - y);
        showWireRect(x, y, cw, ch, (const uint32_t *)virt + (uint32_t)y * stride + x, stride);
    }
    k230GfxFrameConsumed(physAddr);
    return true;
#else
    (void)x; (void)y; (void)w; (void)h;
    (void)physAddr; (void)virt; (void)stride; (void)bpp;
    return false;
#endif
}

void K230Display::write(uint16_t x, uint16_t y, uint16_t w, uint16_t h, uint8_t *data, uint16_t stride) const {
    if (data == NULL || x >= DISPLAY_WIDTH || y >= DISPLAY_HEIGHT) return;

    /* stride is in pixels */
    uint32_t srcStride = stride ? stride : w;
    uint32_t cw = (x + w <= DISPLAY_WIDTH) ? w : (uint32_t)(DISPLAY_WIDTH - x);
    uint32_t ch = (y + h <= DISPLAY_HEIGHT) ? h : (uint32_t)(DISPLAY_HEIGHT - y);
    if (cw == 0 || ch == 0) return;

#ifdef K230_USE_MPP
    if (!mpp_ready) return;
    /* A Java-buffer frame cannot be shown while the OSD expects ARGB frames. */
    if (g_argbActive) restoreWireMode();
    showWireRect(x, y, cw, ch, (const uint32_t *)data, srcStride);
#else
    if (fb_mmap_ptr == NULL) return;
    const uint16_t *src = (const uint16_t *)data;
    for (uint32_t row = 0; row < ch; row++)
        memcpy(&fb_mmap_ptr[(y + row) * DISPLAY_WIDTH + x], &src[row * srcStride], cw * sizeof(uint16_t));
#endif
}
