set(FLINT_TLS_CORE_DIR "${CMAKE_CURRENT_LIST_DIR}/..")

function(flint_link_mbedtls target)
    set(root "${FLINT_TLS_CORE_DIR}/../..")
    set(vendor "${root}/comp/mbedtls")
    if(NOT EXISTS "${vendor}/library/ssl_tls.c")
        message(FATAL_ERROR "Initialize the comp/mbedtls submodule before building FlintOS.")
    endif()
    if(NOT CMAKE_NM OR NOT CMAKE_OBJCOPY)
        message(FATAL_ERROR "FlintOS needs the toolchain's nm and objcopy to isolate its mbedTLS symbols.")
    endif()

    file(GLOB sources CONFIGURE_DEPENDS "${vendor}/library/*.c")
    add_library(flint_mbedtls_unprefixed STATIC ${sources})
    target_include_directories(flint_mbedtls_unprefixed BEFORE PRIVATE "${vendor}/include")

    set(archive "${CMAKE_CURRENT_BINARY_DIR}/libflint_mbedtls.a")
    set(header "${CMAKE_CURRENT_BINARY_DIR}/flintos_mbedtls_symbols.h")
    set(rename "${FLINT_TLS_CORE_DIR}/cmake/flint_mbedtls_rename.cmake")
    add_custom_command(OUTPUT "${archive}" "${header}"
        COMMAND "${CMAKE_COMMAND}"
            "-DNM=${CMAKE_NM}" "-DOBJCOPY=${CMAKE_OBJCOPY}"
            "-DINPUT=$<TARGET_FILE:flint_mbedtls_unprefixed>"
            "-DOUTPUT=${archive}" "-DHEADER=${header}" -P "${rename}"
        DEPENDS flint_mbedtls_unprefixed "${rename}"
        COMMENT "Isolating FlintOS mbedTLS and PSA symbols"
        VERBATIM)
    add_custom_target(flint_mbedtls DEPENDS "${archive}" "${header}")

    add_library(flint_tls_service OBJECT "${FLINT_TLS_CORE_DIR}/src/flintos_tls_service.cpp")
    add_dependencies(flint_tls_service flint_mbedtls)
    target_include_directories(flint_tls_service BEFORE PRIVATE
        "${CMAKE_CURRENT_BINARY_DIR}" "${vendor}/include"
        "$<TARGET_PROPERTY:${target},INCLUDE_DIRECTORIES>")
    target_compile_options(flint_tls_service PRIVATE "$<TARGET_PROPERTY:${target},COMPILE_OPTIONS>")
    foreach(private_target flint_mbedtls_unprefixed flint_tls_service)
        target_compile_definitions(${private_target} PRIVATE
            MBEDTLS_CONFIG_FILE="${FLINT_TLS_CORE_DIR}/inc/flintos_mbedtls_config.h"
            FLINTOS_TLS_HAVE_TIME=1)
    endforeach()

    target_sources(${target} PRIVATE $<TARGET_OBJECTS:flint_tls_service>)
    target_link_libraries(${target} PRIVATE "${archive}")
endfunction()
