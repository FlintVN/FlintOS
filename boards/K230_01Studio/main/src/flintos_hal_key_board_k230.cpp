
#include <stdio.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/ioctl.h>
#include "k230_input_defs.h"
#include "flintos_hal_key_board_k230.h"

/*
 * K230 key input.
 *
 * Keys are read from the first evdev device whose name looks like a key or
 * button device.  RT-Smart on the 01Studio board exposes no such device, so
 * on the target init() finds nothing and read() returns ACTION_NONE without
 * touching the file system (InputSrv polls this every 2 ms).
 */

static int key_fd = -1;

void K230KeyBoard::init(void) const {
    for (int i = 0; i < 10; i++) {
        char path[32];
        snprintf(path, sizeof(path), "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY | O_NONBLOCK);
        if (fd < 0) continue;
        char name[64] = "";
        if (ioctl(fd, EVIOCGNAME(sizeof(name)), name) >= 0 &&
            (strcasestr(name, "key") || strcasestr(name, "button") || strcasestr(name, "gpio"))) {
            key_fd = fd;
            printf("[K230KeyBoard] using %s (%s)\n", path, name);
            return;
        }
        close(fd);
    }
    printf("[K230KeyBoard] no key device\n");
}

static uint32_t mapKey(uint16_t code) {
    switch (code) {
        case KEY_HOME:
        case KEY_ENTER:
        case KEY_POWER:
            return HAL::KEYCODE_HOME;
        case KEY_VOLUMEUP:
        case KEY_UP:
            return HAL::KEYCODE_VOLUME_UP;
        case KEY_VOLUMEDOWN:
        case KEY_DOWN:
            return HAL::KEYCODE_VOLUME_DOWN;
        case KEY_BACK:
        case KEY_ESC:
            return HAL::KEYCODE_BACK;
        default:
            return HAL::KEYCODE_UNKNOWN;
    }
}

HAL::KeyAction K230KeyBoard::read(uint32_t *keyCode) const {
    if (key_fd < 0) return HAL::ACTION_NONE;

    struct input_event ev;
    while (::read(key_fd, &ev, sizeof(ev)) == sizeof(ev)) {
        if (ev.type != EV_KEY) continue;
        uint32_t code = mapKey(ev.code);
        if (code == HAL::KEYCODE_UNKNOWN) continue;
        *keyCode = code;
        /* value: 0 = release, 1 = press, 2 = autorepeat */
        return ev.value ? HAL::ACTION_DOWN : HAL::ACTION_UP;
    }
    return HAL::ACTION_NONE;
}
