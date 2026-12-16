
#ifndef __FLINT_CONF_H
#define __FLINT_CONF_H

#include "sdkconfig.h"
#include <sys/socket.h> /* Workaround for IPV6_UNICAST_HOPS */
#include "flint_common.h"

#define FLINT_VARIANT_NAME                      "FlintOS on ES3C28P"

#define FILE_NAME_BUFF_SIZE                     256

#define DEFAULT_STACK_SIZE                      KILO_BYTE(8)
#define OBJECT_COUNT_TO_GC                      10000

#define MAX_OF_BREAK_POINT                      20
#define DBG_TX_BUFFER_SIZE                      512
#define DBG_CONSOLE_BUFFER_SIZE                 KILO_BYTE(1)

#define FLINT_API_NET_ENABLED                   1

#define FLINT_ZIP_CLASS_ENTRY_CACHE_ENABLED     1

#endif /* __FLINT_CONF_H */
