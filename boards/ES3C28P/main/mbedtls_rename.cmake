cmake_minimum_required(VERSION 3.19)

execute_process(
    COMMAND "${NM}" --format=posix --extern-only --defined-only "${INPUT}"
    OUTPUT_VARIABLE symbols
    COMMAND_ERROR_IS_FATAL ANY
)

string(REGEX MATCHALL "[A-Za-z_][A-Za-z0-9_]* [A-Za-z] [0-9a-fA-F]+" definitions "${symbols}")
set(names mbedtls_platform_get_entropy mbedtls_ms_time)
foreach(definition IN LISTS definitions)
    string(REGEX MATCH "^[^ ]+" name "${definition}")
    list(APPEND names "${name}")
endforeach()
list(REMOVE_DUPLICATES names)
list(SORT names)

if(NOT "mbedtls_ssl_init" IN_LIST names OR NOT "psa_crypto_init" IN_LIST names)
    message(FATAL_ERROR "No mbedTLS/PSA entry points found in ${INPUT}")
endif()

set(map "")
set(header "#pragma once\n")
foreach(name IN LISTS names)
    string(APPEND map "${name} flint_${name}\n")
    if(name MATCHES "^(mbedtls|psa)_")
        string(APPEND header "#define ${name} flint_${name}\n")
    endif()
endforeach()

file(WRITE "${OUTPUT}.symbols" "${map}")
execute_process(
    COMMAND "${OBJCOPY}" "--redefine-syms=${OUTPUT}.symbols" "${INPUT}" "${OUTPUT}"
    COMMAND_ERROR_IS_FATAL ANY
)

file(WRITE "${HEADER}.tmp" "${header}")
configure_file("${HEADER}.tmp" "${HEADER}" COPYONLY)
file(REMOVE "${HEADER}.tmp")
