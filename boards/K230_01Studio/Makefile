# Makefile for FlintOS on Kendryte K230 (01Studio CanMV K230)
#
# Usage:
#   make              - Build ELF for K230 RT-Smart (requires riscv64-unknown-linux-musl-g++)
#   make HOST=1       - Build for host Linux (64-bit compile check & simulation)
#   make clean        - Remove build artifacts
#
# The target build needs the Kendryte SDK trees.  Set these on the command
# line or in an untracked local.mk next to this Makefile:
#   K230_SDK_MPP      - k230_sdk/src/big/mpp (MPP headers)
#   K230_MPP_LIB      - MPP user libraries matching the board runtime
#                       (k230_canmv/k230_sdk_overlay/src/big/mpp/userapps/lib)
#   K230_VG_LITE_INC  - rtsmart_hal/components/vg_lite of k230_rtos_sdk
#   K230_VG_LITE_LIB  - the rtsmart_hal lib directory of a k230_rtos_sdk build
#   TOOLCHAIN_DIR     - optional, defaults to ~/.kendryte/k230_toolchains/...

ROOT_DIR := $(abspath ../..)

.DEFAULT_GOAL := all

-include local.mk

ifeq ($(HOST),1)
    CC      := gcc
    CXX     := g++
    STRIP   := strip
    ARCH_FLAGS := -O2 -g
    LDFLAGS    := -lpthread -lm
    TARGET     := build/flintos_host
    BUILD_DIR  := build/obj_host
else
    TOOLCHAIN_DIR ?= $(HOME)/.kendryte/k230_toolchains/riscv64-linux-musleabi_for_x86_64-pc-linux-gnu/bin
    CROSS_COMPILE ?= $(TOOLCHAIN_DIR)/riscv64-unknown-linux-musl-
    CC      := $(CROSS_COMPILE)gcc
    CXX     := $(CROSS_COMPILE)g++
    STRIP   := $(CROSS_COMPILE)strip
    ifneq ($(MAKECMDGOALS),clean)
        $(foreach v,K230_SDK_MPP K230_MPP_LIB K230_VG_LITE_INC K230_VG_LITE_LIB,\
            $(if $($(v)),,$(error $(v) is not set; see the top of this Makefile)))
    endif
    ARCH_FLAGS := -march=rv64imafdcv -mabi=lp64d -mcmodel=medany -Os -DK230_USE_MPP=1 -DFLINT_GFX_VG_LITE=1 \
                  -I$(K230_SDK_MPP)/include \
                  -I$(K230_SDK_MPP)/include/comm \
                  -I$(K230_SDK_MPP)/include/ioctl \
                  -I$(K230_SDK_MPP)/userapps/api \
                  -I$(K230_VG_LITE_INC)
    LDFLAGS    := -T link.lds -n --static \
                  -L$(K230_MPP_LIB) -L$(K230_VG_LITE_LIB) \
                  -Wl,--start-group -lvo -lconnector -lvb -lsys -lhal -lbinder -loslayer -lcommon -lcmd_buffer -lbuffer_management -ldma -lswitch -lpm -lvg_lite -Wl,--end-group \
                  -lpthread -latomic -lm -Wl,--gc-sections
    TARGET     := build/flintos_k230.elf
    BUILD_DIR  := build/obj_k230
endif

INC_DIRS := \
	main/inc \
	$(ROOT_DIR)/flintjvm/vm/inc \
	$(ROOT_DIR)/flintjvm/impl/inc \
	$(ROOT_DIR)/flintjvm/native/net/inc \
	$(ROOT_DIR)/flintjvm/native/base/inc \
	$(ROOT_DIR)/flintjvm/native/common/inc \
	$(ROOT_DIR)/flintjvm/native/draw/inc \
	$(ROOT_DIR)/flintjvm/comp/miniz \
	$(ROOT_DIR)/flintos/hal \
	$(ROOT_DIR)/flintos/core/inc \
	$(ROOT_DIR)/flintos/native/inc \
	$(ROOT_DIR)/comp/minimp3

INC_FLAGS := $(addprefix -I,$(INC_DIRS))

COMMON_FLAGS := $(ARCH_FLAGS) $(INC_FLAGS) -ffunction-sections -fdata-sections -fno-strict-aliasing -Wall -Wno-unused-parameter
CFLAGS       := $(COMMON_FLAGS) -std=gnu99
CXXFLAGS     := $(COMMON_FLAGS) -std=c++20 -fno-exceptions -fno-rtti

C_SRCS := \
	$(ROOT_DIR)/flintjvm/comp/miniz/miniz.c

CXX_SRCS := \
	main/src/main.cpp \
	main/src/posix_system_api.cpp \
	main/src/posix_system_io_api.cpp \
	main/src/posix_system_net_api.cpp \
	main/src/pthread_system_thread_api.cpp \
	main/src/flintos_hal_devices.cpp \
	main/src/flintos_hal_display_k230.cpp \
	main/src/flintos_hal_audio_k230.cpp \
	main/src/flintos_hal_touch_k230.cpp \
	main/src/flintos_hal_key_board_k230.cpp \
	main/src/flintos_hal_wifi_k230.cpp \
	main/src/k230_debugger.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_utf8.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_hook.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_mutex.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_common.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_const_pool.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_fields_data.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_field_info.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_method_info.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_class.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_object.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_string.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_thread.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_throwable.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_array_object.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_class_loader.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_execution.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_debugger.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_utf8_dict_node.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_file_reader.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_zip_file_reader.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_zip_class_entry_cache.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_class_dict_node.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_java_string_dict_node.cpp \
	$(ROOT_DIR)/flintjvm/vm/src/flint_native_interface.cpp \
	$(ROOT_DIR)/flintjvm/native/common/src/flint_native.cpp \
	$(ROOT_DIR)/flintjvm/native/common/src/flint_native_common.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_math.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_class.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_array.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_float.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_double.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_object.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_string.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_system.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_thread.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_method.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_runtime.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_character.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_reflection.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_constructor.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_file.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_file_descriptor.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_file_input_stream.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_file_output_stream.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_random_access_file.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_crc32.cpp \
	$(ROOT_DIR)/flintjvm/native/base/src/flint_native_inflater.cpp \
	$(ROOT_DIR)/flintjvm/native/net/src/flint_native_flint_socket_impl.cpp \
	$(ROOT_DIR)/flintjvm/native/net/src/flint_native_flint_inet_address_impl.cpp \
	$(ROOT_DIR)/flintjvm/native/net/src/flint_native_flint_socket_input_stream.cpp \
	$(ROOT_DIR)/flintjvm/native/net/src/flint_native_flint_socket_output_stream.cpp \
	$(ROOT_DIR)/flintjvm/native/net/src/flint_native_flint_datagram_socket_impl.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_fixed_point.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_gfx_common.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_rgb565_sw_gfx.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_png_decoder.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_font.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_graphics.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_rgb565_image.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_image_decoder.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_rgb565_graphics.cpp \
	$(ROOT_DIR)/flintjvm/native/draw/src/flint_native_rgb565_graphics_factory.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_logo.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_process.cpp \
	$(ROOT_DIR)/flintos/core/src/flint_system_api.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_debugger.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_event_queue.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_default_apps.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_audio_service.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_input_service.cpp \
	$(ROOT_DIR)/flintos/core/src/flintos_display_service.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_wifi.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_process.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_display.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_audio_track.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_mp3_decoder.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_midi_synth.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_audio_manager.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_midp_key_converter.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_native_event_receiver.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_flint_os.cpp \
	$(ROOT_DIR)/flintos/native/src/flintos_native_native_event.cpp

ifneq ($(HOST),1)
CXX_SRCS += main/src/k230_vg_lite_graphics.cpp
endif

C_OBJS   := $(patsubst $(ROOT_DIR)/%.c,$(BUILD_DIR)/root/%.o,$(C_SRCS))
CXX_OBJS := $(patsubst main/%.cpp,$(BUILD_DIR)/board/%.o,$(filter main/%.cpp,$(CXX_SRCS))) \
            $(patsubst $(ROOT_DIR)/%.cpp,$(BUILD_DIR)/root/%.o,$(filter $(ROOT_DIR)/%.cpp,$(CXX_SRCS)))

OBJS := $(C_OBJS) $(CXX_OBJS)
DEPS := $(OBJS:.o=.d)

# Compiler flags live here, so a Makefile change rebuilds everything.
$(OBJS): Makefile $(wildcard local.mk)

.PHONY: all clean

all: $(TARGET)

$(TARGET): $(OBJS)
	@mkdir -p $(dir $@)
	@echo "[LD] $@"
	@$(CC) $(ARCH_FLAGS) $(OBJS) $(LDFLAGS) -o $@
	@echo "Build succeeded: $@"

$(BUILD_DIR)/board/%.o: main/%.cpp
	@mkdir -p $(dir $@)
	@echo "[CXX] $<"
	@$(CXX) $(CXXFLAGS) -MMD -MP -c $< -o $@

$(BUILD_DIR)/root/%.o: $(ROOT_DIR)/%.cpp
	@mkdir -p $(dir $@)
	@echo "[CXX] $<"
	@$(CXX) $(CXXFLAGS) -MMD -MP -c $< -o $@

$(BUILD_DIR)/root/%.o: $(ROOT_DIR)/%.c
	@mkdir -p $(dir $@)
	@echo "[CC] $<"
	@$(CC) $(CFLAGS) -MMD -MP -c $< -o $@

clean:
	rm -rf build

-include $(DEPS)
