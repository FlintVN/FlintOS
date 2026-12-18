#ifndef K230_INPUT_DEFS_H
#define K230_INPUT_DEFS_H

#include <stdint.h>
#include <sys/time.h>

#ifdef __has_include
  #if __has_include(<linux/input.h>)
    #include <linux/input.h>
    #define HAVE_LINUX_INPUT_H 1
  #endif
#endif

#ifndef HAVE_LINUX_INPUT_H
struct input_event {
    struct timeval time;
    uint16_t type;
    uint16_t code;
    int32_t value;
};

#define EV_SYN                  0x00
#define EV_KEY                  0x01
#define EV_REL                  0x02
#define EV_ABS                  0x03

#define SYN_REPORT              0

#define KEY_RESERVED            0
#define KEY_ESC                 1
#define KEY_1                   2
#define KEY_2                   3
#define KEY_BACKSPACE           14
#define KEY_ENTER               28
#define KEY_POWER               116
#define KEY_VOLUMEUP            115
#define KEY_VOLUMEDOWN          114
#define KEY_HOME                102
#define KEY_UP                  103
#define KEY_DOWN                108
#define KEY_LEFT                105
#define KEY_RIGHT               106
#define KEY_BACK                158

#define BTN_MISC                0x100
#define BTN_TOUCH               0x14a

#define ABS_X                   0x00
#define ABS_Y                   0x01
#define ABS_MT_SLOT             0x2f
#define ABS_MT_TOUCH_MAJOR      0x30
#define ABS_MT_POSITION_X       0x35
#define ABS_MT_POSITION_Y       0x36
#define ABS_MT_TRACKING_ID      0x39

#ifndef EVIOCGNAME
#define EVIOCGNAME(len)         _IOC(_IOC_READ, 'E', 0x06, len)
#endif
#ifndef _IOC
#define _IOC(dir,type,nr,size)  (((dir)  << 30) | ((type) << 8) | ((nr)   << 0) | ((size) << 16))
#define _IOC_READ               2U
#endif

#endif /* !HAVE_LINUX_INPUT_H */

#endif /* K230_INPUT_DEFS_H */
