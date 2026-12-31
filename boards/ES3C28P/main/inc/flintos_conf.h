
#ifndef __FLINTOS_CONF_H
#define __FLINTOS_CONF_H

#include "flint_conf.h"

#define STANDARD_STACK_SIZE         DEFAULT_STACK_SIZE
#define J2ME_STACK_SIZE             KILO_BYTE(64)

#define DISPLAY_WIDTH               240
#define DISPLAY_HEIGHT              320
#define DISPLAY_BYTES_PER_PIXEL     sizeof(uint16_t)
#define DISPLAY_FREQ                40

#define AUDIO_FRAME_BUF_SIZE        1024
#define AUDIO_FRAME_NUM             10
#define AUDIO_SAMPLE_RATE           44100

#endif /* __FLINTOS_CONF_H */
