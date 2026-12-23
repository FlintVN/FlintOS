include(${CMAKE_CURRENT_LIST_DIR}/FlintOS.cmake)

set(priv_requires
    fatfs
    console
    esp_adc
    driver
    esp_driver_gpio
    esp_driver_ledc
    esp_driver_i2s
    esp_driver_i2c
    esp_timer
    nvs_flash
    esp_wifi
)

if(CONFIG_EXAMPLE_STORAGE_MEDIA_SPIFLASH)
    list(APPEND priv_requires wear_levelling esp_partition)
endif()

idf_component_register(
    SRCS "src/main.cpp"
    SRCS "src/esp_usb_device.cpp"
    SRCS "src/esp_board_esp32_s3.cpp"
    SRCS "src/esp_usb_cdc_debugger.cpp"
    SRCS "src/esp_system_api.cpp"
    SRCS "src/fatfs_system_io_api.cpp"

    SRCS "src/flintos_hal_devices.cpp"
    SRCS "src/flintos_hal_wifi_esp.cpp"
    SRCS "src/flintos_hal_audio_es8311.cpp"
    SRCS "src/flintos_hal_touch_ft6336.cpp"
    SRCS "src/flintos_hal_key_board_esp.cpp"
    SRCS "src/flintos_hal_display_ili9341.cpp"
    SRCS "src/flintos_hal_random_esp.cpp"
    SRCS "src/freertos_psram_system_thread_api.cpp"

    SRCS ${FLINTOS_SRCS}

    INCLUDE_DIRS "inc"

    INCLUDE_DIRS ${FLINTJVM_INCS}

    PRIV_REQUIRES "${priv_requires}"
)

include(${CMAKE_CURRENT_LIST_DIR}/../../../flintos/core/cmake/flint_mbedtls.cmake)
flint_link_mbedtls(${COMPONENT_LIB})

add_compile_definitions(ESP32_S3N16RX)
add_compile_definitions(MULTI_HEAP_FREERTOS)

target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-address)
target_compile_options(${COMPONENT_LIB} PRIVATE $<$<COMPILE_LANGUAGE:CXX>:-Wno-volatile>)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-uninitialized)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-strict-aliasing)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-implicit-fallthrough)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-cast-function-type)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-ignored-qualifiers)
target_compile_options(${COMPONENT_LIB} PRIVATE -Wno-type-limits)

# The interpreter reads the volatile opcode table on every dispatch. By default Xtensa GCC emits a memw
# barrier before each volatile access, which stalls until all pending stores complete. Disable it here.
set_source_files_properties("../../../flintjvm/vm/src/flint_execution.cpp"
    PROPERTIES COMPILE_OPTIONS "-mno-serialize-volatile"
)

target_compile_definitions(${COMPONENT_LIB} PUBLIC
    tinfl_decompress=flint_tinfl_decompress
    tinfl_decompress_mem_to_callback=flint_tinfl_decompress_mem_to_callback
    tinfl_decompress_mem_to_heap=flint_tinfl_decompress_mem_to_heap
    tinfl_decompress_mem_to_mem=flint_tinfl_decompress_mem_to_mem
)
