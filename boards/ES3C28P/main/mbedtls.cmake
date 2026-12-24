
set(MBEDTLS_SRCS
    "../../../comp/mbedtls/library/platform.c"
    "../../../comp/mbedtls/library/platform_util.c"
    "../../../comp/mbedtls/library/constant_time.c"
    "../../../comp/mbedtls/library/error.c"

    "../../../comp/mbedtls/library/aes.c"
    "../../../comp/mbedtls/library/block_cipher.c"
    "../../../comp/mbedtls/library/gcm.c"
    "../../../comp/mbedtls/library/cipher.c"
    "../../../comp/mbedtls/library/cipher_wrap.c"
    "../../../comp/mbedtls/library/md.c"
    "../../../comp/mbedtls/library/sha256.c"
    "../../../comp/mbedtls/library/sha512.c"

    "../../../comp/mbedtls/library/bignum.c"
    "../../../comp/mbedtls/library/bignum_core.c"
    "../../../comp/mbedtls/library/bignum_mod.c"
    "../../../comp/mbedtls/library/bignum_mod_raw.c"
    "../../../comp/mbedtls/library/ecp.c"
    "../../../comp/mbedtls/library/ecp_curves.c"
    "../../../comp/mbedtls/library/ecdh.c"
    "../../../comp/mbedtls/library/ecdsa.c"
    "../../../comp/mbedtls/library/rsa.c"
    "../../../comp/mbedtls/library/rsa_alt_helpers.c"

    "../../../comp/mbedtls/library/entropy.c"
    "../../../comp/mbedtls/library/entropy_poll.c"
    "../../../comp/mbedtls/library/ctr_drbg.c"

    "../../../comp/mbedtls/library/hkdf.c"
    "../../../comp/mbedtls/library/psa_crypto.c"
    "../../../comp/mbedtls/library/psa_crypto_aead.c"
    "../../../comp/mbedtls/library/psa_crypto_cipher.c"
    "../../../comp/mbedtls/library/psa_crypto_client.c"
    "../../../comp/mbedtls/library/psa_crypto_driver_wrappers_no_static.c"
    "../../../comp/mbedtls/library/psa_crypto_ecp.c"
    "../../../comp/mbedtls/library/psa_crypto_ffdh.c"
    "../../../comp/mbedtls/library/psa_crypto_hash.c"
    "../../../comp/mbedtls/library/psa_crypto_mac.c"
    "../../../comp/mbedtls/library/psa_crypto_pake.c"
    "../../../comp/mbedtls/library/psa_crypto_random.c"
    "../../../comp/mbedtls/library/psa_crypto_rsa.c"
    "../../../comp/mbedtls/library/psa_crypto_slot_management.c"
    "../../../comp/mbedtls/library/psa_util.c"

    "../../../comp/mbedtls/library/asn1parse.c"
    "../../../comp/mbedtls/library/asn1write.c"
    "../../../comp/mbedtls/library/oid.c"
    "../../../comp/mbedtls/library/base64.c"
    "../../../comp/mbedtls/library/pem.c"
    "../../../comp/mbedtls/library/pk.c"
    "../../../comp/mbedtls/library/pk_ecc.c"
    "../../../comp/mbedtls/library/pk_wrap.c"
    "../../../comp/mbedtls/library/pkparse.c"
    "../../../comp/mbedtls/library/x509.c"
    "../../../comp/mbedtls/library/x509_crt.c"

    "../../../comp/mbedtls/library/mps_reader.c"
    "../../../comp/mbedtls/library/ssl_ciphersuites.c"
    "../../../comp/mbedtls/library/ssl_client.c"
    "../../../comp/mbedtls/library/ssl_msg.c"
    "../../../comp/mbedtls/library/ssl_tls.c"
    "../../../comp/mbedtls/library/ssl_tls12_client.c"
    "../../../comp/mbedtls/library/ssl_tls13_client.c"
    "../../../comp/mbedtls/library/ssl_tls13_generic.c"
    "../../../comp/mbedtls/library/ssl_tls13_keys.c"
)

set(MBEDTLS_INCS
    "../../../comp/mbedtls/include"
)

get_filename_component(FLINT_MBEDTLS_CONFIG_FILE
    "${CMAKE_CURRENT_LIST_DIR}/../../../flintos/core/inc/flintos_mbedtls_config.h"
    ABSOLUTE
)

set(FLINT_MBEDTLS_RENAME_SCRIPT
    "${CMAKE_CURRENT_LIST_DIR}/mbedtls_rename.cmake"
)

function(flint_link_mbedtls target)
    if(NOT CMAKE_NM OR NOT CMAKE_OBJCOPY)
        message(FATAL_ERROR "FlintOS needs the toolchain's nm and objcopy to isolate its mbedTLS symbols.")
    endif()

    add_library(flint_mbedtls_unprefixed STATIC ${MBEDTLS_SRCS})
    target_include_directories(flint_mbedtls_unprefixed BEFORE PRIVATE ${MBEDTLS_INCS})
    target_compile_definitions(flint_mbedtls_unprefixed PRIVATE
        MBEDTLS_CONFIG_FILE="${FLINT_MBEDTLS_CONFIG_FILE}"
        FLINTOS_TLS_HAVE_TIME=1
    )

    set(archive "${CMAKE_CURRENT_BINARY_DIR}/libflint_mbedtls.a")
    set(header "${CMAKE_CURRENT_BINARY_DIR}/flintos_mbedtls_symbols.h")
    add_custom_command(OUTPUT "${archive}" "${header}"
        COMMAND "${CMAKE_COMMAND}"
            "-DNM=${CMAKE_NM}"
            "-DOBJCOPY=${CMAKE_OBJCOPY}"
            "-DINPUT=$<TARGET_FILE:flint_mbedtls_unprefixed>"
            "-DOUTPUT=${archive}"
            "-DHEADER=${header}"
            -P "${FLINT_MBEDTLS_RENAME_SCRIPT}"
        DEPENDS flint_mbedtls_unprefixed "${FLINT_MBEDTLS_RENAME_SCRIPT}"
        COMMENT "Isolating FlintOS mbedTLS and PSA symbols"
        VERBATIM
    )
    add_custom_target(flint_mbedtls DEPENDS "${archive}" "${header}")

    add_dependencies(${target} flint_mbedtls)
    target_include_directories(${target} BEFORE PRIVATE
        "${CMAKE_CURRENT_BINARY_DIR}"
        ${MBEDTLS_INCS}
    )
    target_compile_definitions(${target} PRIVATE
        MBEDTLS_CONFIG_FILE="${FLINT_MBEDTLS_CONFIG_FILE}"
        FLINTOS_TLS_HAVE_TIME=1
    )
    target_link_libraries(${target} PRIVATE "${archive}")
endfunction()
