
#include <string.h>
#include "flint_method_info.h"
#include "flint_system_api.h"
#include "flint_class_loader.h"
#include "flint_native.h"
#include "flintos_native_wifi.h"
#include "flintos_native_process.h"
#include "flintos_native_display.h"
#include "flintos_native_flint_os.h"
#include "flintos_native_audio_track.h"
#include "flintos_native_mp3_decoder.h"
#include "flintos_native_midi_synth.h"
#include "flintos_native_native_event.h"
#include "flintos_native_audio_manager.h"
#include "flintos_native_display_graphics.h"
#include "flintos_native_midp_graphics.h"
#include "flintos_native_midp_key_converter.h"
#include "flintos_native_native_event_receiver.h"
#include "flintos_native_display_graphics_factory.h"

static constexpr NativeClass ESP_NATIVE_CLASS_LIST[] = {
    NATIVE_CLASS("flint/net/wifi/WiFi",                            wifiMethods),

    NATIVE_CLASS("flint/media/Display",                            displayMethods),
    NATIVE_CLASS("flint/media/AudioTrack",                         audioTrackMethods),
    NATIVE_CLASS("flint/media/AudioManager",                       audioManagerMethods),
    NATIVE_CLASS("flint/media/MidiSynth",                          midiSynthMethods),
    NATIVE_CLASS("flint/media/Mp3Decoder",                         mp3DecoderMethods),

    NATIVE_CLASS("flint/system/FlintOS",                           flintOsMethods),
    NATIVE_CLASS("flint/system/Process",                           processMethods),
    NATIVE_CLASS("flint/system/NativeEvent",                       nativeEventMethods),
    NATIVE_CLASS("flint/system/NativeEventReceiver",               nativeEventReceiverMethods),

    NATIVE_CLASS("flint/internal/drawing/DisplayGraphics",         displayGraphicsMethods),
    NATIVE_CLASS("flint/internal/drawing/DisplayGraphics$Factory", displayGraphicsFactoryMethods),

    NATIVE_CLASS("javax/microedition/lcdui/Graphics",              midpGraphicsMethods),
    NATIVE_CLASS("javax/microedition/lcdui/KeyConverter",          midpKeyConverterMethods),
};

void FlintAPI::System::reset(void) {

}

JNMPtr FlintAPI::System::findNativeMethod(MethodInfo *methodInfo) {
    uint32_t classNameHash = methodInfo->loader->getHashKey();
    for (uint32_t i = 0; i < LENGTH(ESP_NATIVE_CLASS_LIST); i++) {
        const NativeClass *nativeCls = &ESP_NATIVE_CLASS_LIST[i];
        if (
            classNameHash == nativeCls->hash &&
            strcmp(nativeCls->className, methodInfo->loader->getName()) == 0
        ) {
            for (uint32_t k = 0; k < nativeCls->methodCount; k++) {
                if (
                    nativeCls->methods[k].hash == methodInfo->hash &&
                    strcmp(nativeCls->methods[k].name, methodInfo->name) == 0 &&
                    strcmp(nativeCls->methods[k].desc, methodInfo->desc) == 0
                ) {
                    return (JNMPtr)nativeCls->methods[k].methodPtr;
                }
            }
            break;
        }
    }
    return NULL;
}
