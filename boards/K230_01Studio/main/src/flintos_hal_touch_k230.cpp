
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <errno.h>
#include <sys/ioctl.h>
#include "k230_input_defs.h"
#include "flintos_conf.h"
#include "flint_system_api.h"
#include "flintos_hal_touch_k230.h"
#include "k230_log.h"

/*
 * K230 Touch Driver for 01Studio 3.5" MIPI LCD (480x800 portrait panel rotated
 * to 800x480 landscape in flintos_hal_display_k230.cpp).
 *
 * RT-Smart exposes the capacitive touch controller at /dev/touch0 using the
 * CanMV K230 v1.8 ABI (12-byte rt_touch_data packets, 0x1501 GET_INFO,
 * 0x150b RESET, 0x150c GET_DEFAULT_ROTATE). Falls back to /dev/input/eventX
 * when running on a Linux host.
 */

#define K230_TOUCH_EVENT_NONE               0
#define K230_TOUCH_EVENT_UP                 1
#define K230_TOUCH_EVENT_DOWN               2
#define K230_TOUCH_EVENT_MOVE               3

#define K230_TOUCH_CTRL_GET_INFO            (21 * 0x100 + 1)
#define K230_TOUCH_CTRL_RESET               (21 * 0x100 + 11)
#define K230_TOUCH_CTRL_GET_DEFAULT_ROTATE  (21 * 0x100 + 12)

#define K230_TOUCH_MAX_POINTS               5

struct k230_touch_data {
    uint8_t  event;
    uint8_t  track_id;
    uint8_t  width;
    uint8_t  reserved;
    uint16_t x_coordinate;
    uint16_t y_coordinate;
    uint32_t timestamp;
};

struct k230_touch_info {
    uint8_t  type;
    uint8_t  vendor;
    uint8_t  point_num;
    uint8_t  reserved;
    int32_t  range_x;
    int32_t  range_y;
};

static_assert(sizeof(struct k230_touch_data) == 12, "k230_touch_data must be 12 bytes");
static_assert(sizeof(struct k230_touch_info) == 12, "k230_touch_info must be 12 bytes");

static int touch_fd = -1;
static bool is_rt_touch = false;
static int32_t touch_range_x = DISPLAY_HEIGHT; /* 480 on portrait ST7701 panel */
static int32_t touch_range_y = DISPLAY_WIDTH;  /* 800 on portrait ST7701 panel */
static uint16_t lastX = 0, lastY = 0;
static bool touched = false;

static void touchLog(const char *msg) {
    printf("%s", msg);
    k230_log_usb(msg, strlen(msg));
}

void K230Touch::init(void) const {
    char buf[160];
    const char *rt_nodes[] = {"/dev/touch0", "/dev/touch"};

    for (size_t i = 0; i < sizeof(rt_nodes) / sizeof(rt_nodes[0]); i++) {
        int fd = open(rt_nodes[i], O_RDWR | O_NONBLOCK);
        if (fd < 0) {
            fd = open(rt_nodes[i], O_RDONLY | O_NONBLOCK);
        }
        if (fd >= 0) {
            touch_fd = fd;
            is_rt_touch = true;

            int reset_ret = ioctl(touch_fd, K230_TOUCH_CTRL_RESET, NULL);

            struct k230_touch_info info;
            memset(&info, 0, sizeof(info));
            int info_ret = ioctl(touch_fd, K230_TOUCH_CTRL_GET_INFO, &info);
            if (info_ret == 0 && info.range_x > 0 && info.range_y > 0) {
                touch_range_x = info.range_x;
                touch_range_y = info.range_y;
            }

            int def_rot = -1;
            int rot_ret = ioctl(touch_fd, K230_TOUCH_CTRL_GET_DEFAULT_ROTATE, &def_rot);

            snprintf(buf, sizeof(buf),
                     "[K230Touch] opened %s (reset=%d info=%d range=%dx%d pts=%u def_rot=%d(%d))\r\n",
                     rt_nodes[i], reset_ret, info_ret,
                     (int)touch_range_x, (int)touch_range_y, (unsigned)info.point_num,
                     def_rot, rot_ret);
            touchLog(buf);
            return;
        }
    }

    /* Fallback: Linux evdev input device (for host builds/testing) */
    for (int i = 0; i < 10; i++) {
        char path[32];
        snprintf(path, sizeof(path), "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY | O_NONBLOCK);
        if (fd >= 0) {
            char name[64] = "";
            if (ioctl(fd, EVIOCGNAME(sizeof(name)), name) >= 0) {
                if (strstr(name, "touch") || strstr(name, "ft5") || strstr(name, "ft6") ||
                    strstr(name, "Touch") || strstr(name, "FT5") || strstr(name, "FT6")) {
                    touch_fd = fd;
                    is_rt_touch = false;
                    snprintf(buf, sizeof(buf), "[K230Touch] init: evdev %s (%s)\r\n", path, name);
                    touchLog(buf);
                    return;
                }
            }
            close(fd);
        }
    }

    touchLog("[K230Touch] init: no touch device found\r\n");
}

static void mapRtTouchCoord(uint16_t rawX, uint16_t rawY, uint16_t *outX, uint16_t *outY) {
    uint32_t tx, ty;

    if (touch_range_x == DISPLAY_WIDTH && touch_range_y == DISPLAY_HEIGHT) {
        /* Kernel already reports in 800x480 landscape coordinates */
        tx = rawX;
        ty = rawY;
    } else if (touch_range_x == DISPLAY_HEIGHT && touch_range_y == DISPLAY_WIDTH) {
        /* Raw portrait (480x800) matching ST7701 display rotation:
           display maps (sx, sy) -> (dx = 479 - sy, dy = sx) */
        tx = rawY;
        ty = (rawX < (uint32_t)touch_range_x) ? ((uint32_t)(touch_range_x - 1) - rawX) : 0;
    } else {
        /* Generic 270-degree rotation + scale to 800x480 */
        uint32_t rotX = rawY;
        uint32_t rotY = (rawX < (uint32_t)touch_range_x) ? ((uint32_t)(touch_range_x - 1) - rawX) : 0;
        tx = (touch_range_y > 1) ? (rotX * (DISPLAY_WIDTH - 1) / (uint32_t)(touch_range_y - 1)) : rotX;
        ty = (touch_range_x > 1) ? (rotY * (DISPLAY_HEIGHT - 1) / (uint32_t)(touch_range_x - 1)) : rotY;
    }

    *outX = (uint16_t)(tx < DISPLAY_WIDTH ? tx : DISPLAY_WIDTH - 1);
    *outY = (uint16_t)(ty < DISPLAY_HEIGHT ? ty : DISPLAY_HEIGHT - 1);
}

bool K230Touch::read(uint16_t *x, uint16_t *y) const {
    if (touch_fd < 0) return false;

    if (is_rt_touch) {
        struct k230_touch_data pts[K230_TOUCH_MAX_POINTS];
        ssize_t n = ::read(touch_fd, pts, sizeof(pts));
        if (n < (ssize_t)sizeof(struct k230_touch_data)) {
            return false;
        }

        int count = (int)(n / (ssize_t)sizeof(struct k230_touch_data));
        const struct k230_touch_data *active = NULL;
        for (int i = 0; i < count; i++) {
            if (pts[i].event == K230_TOUCH_EVENT_DOWN || pts[i].event == K230_TOUCH_EVENT_MOVE) {
                active = &pts[i];
                if (pts[i].track_id == 0) break;
            }
        }
        if (!active) {
            return false;
        }

        mapRtTouchCoord(active->x_coordinate, active->y_coordinate, x, y);
        return true;
    }

    struct input_event ev;
    bool hasData = false;

    while (::read(touch_fd, &ev, sizeof(ev)) == sizeof(ev)) {
        if (ev.type == EV_ABS) {
            if (ev.code == ABS_X || ev.code == ABS_MT_POSITION_X) {
                lastX = (uint16_t)ev.value;
                hasData = true;
            } else if (ev.code == ABS_Y || ev.code == ABS_MT_POSITION_Y) {
                lastY = (uint16_t)ev.value;
                hasData = true;
            }
        } else if (ev.type == EV_KEY && ev.code == BTN_TOUCH) {
            touched = (ev.value != 0);
            if (!touched) return false;
        } else if (ev.type == EV_SYN) {
            if (hasData && touched) {
                *x = lastX < DISPLAY_WIDTH ? lastX : DISPLAY_WIDTH - 1;
                *y = lastY < DISPLAY_HEIGHT ? lastY : DISPLAY_HEIGHT - 1;
                return true;
            }
        }
    }

    return false;
}
