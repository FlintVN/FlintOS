
#ifndef __FLINTOS_CONF_H
#define __FLINTOS_CONF_H

#include "flint_conf.h"

#define STANDARD_STACK_SIZE         DEFAULT_STACK_SIZE
#define J2ME_STACK_SIZE             KILO_BYTE(64)

#define DISPLAY_WIDTH               800
#define DISPLAY_HEIGHT              480
#define DISPLAY_FREQ                60

/* 1 = also append console output (System.out) to /sdcard/flintos.log.
 * Off by default: every write is a FAT write under the VM lock. */
#define K230_LOG_TO_SD              0

#define AUDIO_FRAME_BUF_SIZE        2048
#define AUDIO_FRAME_NUM             10
#define AUDIO_SAMPLE_RATE           44100

#endif /* __FLINTOS_CONF_H */
