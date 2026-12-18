
#ifndef __K230_LOG_H
#define __K230_LOG_H

/* Board status log: kept in a small ring (replayed for a host that attaches
 * late) and mirrored to the USB CDC port while no debug client owns it. */
void k230_log_usb(const char *msg, int len);
void k230_logf(const char *fmt, ...) __attribute__((format(printf, 1, 2)));

#endif /* __K230_LOG_H */
