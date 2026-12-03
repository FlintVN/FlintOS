
#ifndef __FLINTOS_NATIVE_MIDI_SYNTH_H
#define __FLINTOS_NATIVE_MIDI_SYNTH_H

#include "flint_native.h"

jlong NativeMidiSynth_Init(FNIEnv *env, jint sampleRate);
jvoid NativeMidiSynth_Send(FNIEnv *env, jobject obj, jint msg);
jint NativeMidiSynth_Render(FNIEnv *env, jobject obj, jbyteArray b, jint off, jint len);
jvoid NativeMidiSynth_Reset(FNIEnv *env, jobject obj);
jvoid NativeMidiSynth_SetPitch(FNIEnv *env, jobject obj, jint milliSemitones);
jvoid NativeMidiSynth_Close0(FNIEnv *env, jobject obj);

inline constexpr NativeMethod midiSynthMethods[] = {
    NATIVE_METHOD("init",     "(I)J",    NativeMidiSynth_Init),
    NATIVE_METHOD("send",     "(I)V",    NativeMidiSynth_Send),
    NATIVE_METHOD("render",   "([BII)I", NativeMidiSynth_Render),
    NATIVE_METHOD("reset",    "()V",     NativeMidiSynth_Reset),
    NATIVE_METHOD("setPitch", "(I)V",    NativeMidiSynth_SetPitch),
    NATIVE_METHOD("close0",   "()V",     NativeMidiSynth_Close0),
};

#endif /* __FLINTOS_NATIVE_MIDI_SYNTH_H */
