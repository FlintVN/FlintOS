function(flint_link_mbedtls target)
    get_filename_component(root "${CMAKE_CURRENT_FUNCTION_LIST_DIR}/../../.." ABSOLUTE)
    set(tls "${root}/comp/mbedtls")
    set(psa "${tls}/tf-psa-crypto")
    set(config "${root}/flintos/core/inc/flintos_mbedtls_config.h")
    set(gen "${CMAKE_CURRENT_BINARY_DIR}/flint_tls")
    set(rename "${CMAKE_CURRENT_FUNCTION_LIST_DIR}/mbedtls_rename.cmake")
    if(NOT EXISTS "${psa}/core/psa_crypto.c" OR NOT EXISTS "${tls}/framework/scripts/mbedtls_framework"
       OR NOT EXISTS "${psa}/framework/scripts/mbedtls_framework")
        message(FATAL_ERROR "Initialize comp/mbedtls, tf-psa-crypto and the Mbed TLS framework submodules")
    endif()

    find_package(Python3 REQUIRED COMPONENTS Interpreter)
    set(generator "${Python3_EXECUTABLE}" -B)
    execute_process(COMMAND ${generator} -c "import jinja2, jsonschema" RESULT_VARIABLE missing_modules ERROR_QUIET)
    if(missing_modules)
        message(FATAL_ERROR "Mbed TLS requires jinja2 and jsonschema in ${Python3_EXECUTABLE}. Install them or set -DPython3_EXECUTABLE to a prepared interpreter.")
    endif()
    set(wrappers "${gen}/psa_crypto_driver_wrappers_no_static.c")
    foreach(stage before user final)
        list(APPEND checks "${gen}/mbedtls_config_check_${stage}.h" "${gen}/tf_psa_crypto_config_check_${stage}.h")
    endforeach()
    file(GLOB inputs CONFIGURE_DEPENDS "${psa}/scripts/data_files/driver_templates/*" "${psa}/scripts/data_files/driver_jsons/*")
    add_custom_command(
        OUTPUT "${wrappers}" "${gen}/psa_crypto_driver_wrappers.h" ${checks}
        COMMAND "${CMAKE_COMMAND}" -E make_directory "${gen}"
        COMMAND ${generator} "${tls}/scripts/generate_config_checks.py" "${gen}"
        COMMAND ${generator} "${psa}/scripts/generate_config_checks.py" "${gen}"
        COMMAND ${generator} "${psa}/scripts/generate_driver_wrappers.py" "${gen}"
        DEPENDS "${tls}/scripts/generate_config_checks.py" "${psa}/scripts/generate_config_checks.py"
                "${psa}/scripts/generate_driver_wrappers.py" ${inputs}
        WORKING_DIRECTORY "${tls}"
        VERBATIM
    )

    file(GLOB sources CONFIGURE_DEPENDS
        "${tls}/library/*.c" "${psa}/core/*.c" "${psa}/drivers/builtin/src/*.c"
        "${psa}/extras/*.c" "${psa}/platform/*.c" "${psa}/utilities/*.c"
    )
    list(FILTER sources EXCLUDE REGEX "/(psa_crypto_driver_wrappers_no_static|error|version_features|ssl_debug_helpers_generated)[.]c$")
    set(includes "${gen}" "${tls}/include" "${psa}/include" "${psa}/drivers/builtin/include")
    set(defines MBEDTLS_CONFIG_FILE="${config}" TF_PSA_CRYPTO_CONFIG_FILE="${config}")
    add_library(flint_mbedtls_unprefixed STATIC ${sources} "${wrappers}")
    target_include_directories(flint_mbedtls_unprefixed BEFORE PRIVATE ${includes}
        "${tls}/library" "${psa}/core" "${psa}/dispatch" "${psa}/drivers/builtin/src"
        "${psa}/drivers/pqcp/include" "${psa}/extras" "${psa}/platform" "${psa}/utilities"
    )
    target_compile_definitions(flint_mbedtls_unprefixed PRIVATE ${defines})

    set(archive "${gen}/libflint_mbedtls.a")
    set(header "${gen}/flintos_mbedtls_symbols.h")
    add_custom_command(
        OUTPUT "${archive}" "${header}"
        COMMAND "${CMAKE_COMMAND}" "-DNM=${CMAKE_NM}" "-DOBJCOPY=${CMAKE_OBJCOPY}"
            "-DINPUT=$<TARGET_FILE:flint_mbedtls_unprefixed>" "-DOUTPUT=${archive}"
            "-DHEADER=${header}" -P "${rename}"
        DEPENDS flint_mbedtls_unprefixed "${rename}"
        VERBATIM
    )
    add_custom_target(flint_mbedtls DEPENDS "${archive}" "${header}")
    add_dependencies(${target} flint_mbedtls)
    set_source_files_properties("${root}/flintos/core/src/flintos_tls_service.cpp" PROPERTIES
        INCLUDE_DIRECTORIES "${includes}" COMPILE_DEFINITIONS "${defines}"
    )
    target_link_libraries(${target} PRIVATE "${archive}")
endfunction()
