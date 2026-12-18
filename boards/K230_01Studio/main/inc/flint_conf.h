
#ifndef __FLINT_CONF_H
#define __FLINT_CONF_H

#include "flint_common.h"

#define FLINT_VARIANT_NAME          "FlintOS on K230 01Studio"

#define FILE_NAME_BUFF_SIZE         256

#define DEFAULT_STACK_SIZE          KILO_BYTE(128)
#define OBJECT_COUNT_TO_GC          50000

#define MAX_OF_BREAK_POINT          20
#define DBG_TX_BUFFER_SIZE          512
#define DBG_CONSOLE_BUFFER_SIZE     KILO_BYTE(4)

#define FLINT_API_NET_ENABLED       1

#define FLINT_ZIP_CLASS_ENTRY_CACHE_ENABLED 1

#endif /* __FLINT_CONF_H */
