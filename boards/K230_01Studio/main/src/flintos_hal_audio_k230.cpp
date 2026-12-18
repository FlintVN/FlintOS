#include <fcntl.h>
#include <unistd.h>
#include "flintos_hal_audio_k230.h"
#include "k230_log.h"

/*
 * K230 audio output.
 *
 * Not implemented on the 01Studio board yet: RT-Smart has no /dev/dsp, and
 * the MPP Audio Output (kd_mpi_ao_*) path is still to be written.  The PCM
 * device is used when one exists (host builds); otherwise the samples are
 * discarded at real-time pace (~20 ms per frame) so AudioSrv does not spin.
 */

static int audio_fd = -1;

void K230Audio::init(void) const {
    audio_fd = open("/dev/dsp", O_WRONLY | O_NONBLOCK);
    if (audio_fd < 0)
        audio_fd = open("/dev/snd/pcmC0D0p", O_WRONLY | O_NONBLOCK);
    k230_logf("[K230Audio] init: %s\r\n", audio_fd >= 0 ? "PCM device" : "no output (samples discarded)");
}

uint32_t K230Audio::write(uint8_t *data, uint32_t length) const {
    if (audio_fd >= 0) {
        ssize_t written = ::write(audio_fd, data, length);
        return written > 0 ? (uint32_t)written : 0;
    }
    usleep(20000);
    return length;
}

void K230Audio::setVolume(uint8_t value) const {
    (void)value; /* no mixer without an output device */
}
