
#include <string.h>
#include "flint.h"
#include "flint_system_api.h"
#include "flint_file_reader.h"
#include "flint_zip_file_reader.h"

const char *FlintAPI::System::getClassPath(uint32_t index) {
    static const char *jars[] = {
        "/lib/flintos.jar",
        "/lib/flint.drawing.jar",
        "/lib/flint.net.jar",
        "/lib/java.base.jar",
        "/lib/midp.jar",
    };
    if (index < LENGTH(jars))
        return jars[index];
    return NULL;
}
