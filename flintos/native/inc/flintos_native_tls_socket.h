#ifndef __FLINTOS_NATIVE_TLS_SOCKET_H
#define __FLINTOS_NATIVE_TLS_SOCKET_H

#include "flint_native.h"

#if __has_include("flintos_conf.h")
#include "flintos_conf.h"
#endif

#ifndef FLINTOS_TLS_MAX_SOCKETS
#define FLINTOS_TLS_MAX_SOCKETS             4
#endif

#ifndef FLINTOS_TLS_DEFAULT_OPEN_TIMEOUT_MS
#define FLINTOS_TLS_DEFAULT_OPEN_TIMEOUT_MS 30000u
#endif

jlong NativeTlsSocket_Open(FNIEnv *env, jstring host, jint port, jbyteArray caBundle, jint timeout);
jint NativeTlsSocket_Read(FNIEnv *env, jlong handle, jbyteArray b, jint off, jint len);
jvoid NativeTlsSocket_Write(FNIEnv *env, jlong handle, jbyteArray b, jint off, jint len);
jobjectArray NativeTlsSocket_SessionInfo(FNIEnv *env, jlong handle);
jvoid NativeTlsSocket_Close(FNIEnv *env, jlong handle);

inline constexpr NativeMethod tlsSocketMethods[] = {
    NATIVE_METHOD("open",        "(Ljava/lang/String;I[BI)J", NativeTlsSocket_Open),
    NATIVE_METHOD("read",        "(J[BII)I",                  NativeTlsSocket_Read),
    NATIVE_METHOD("write",       "(J[BII)V",                  NativeTlsSocket_Write),
    NATIVE_METHOD("sessionInfo", "(J)[Ljava/lang/String;",    NativeTlsSocket_SessionInfo),
    NATIVE_METHOD("close",       "(J)V",                      NativeTlsSocket_Close),
};

#endif
