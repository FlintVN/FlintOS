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

jint NativeTlsSocket_Open(FNIEnv *env, jstring host, jint port, jint timeout);
jint NativeTlsSocket_Read(FNIEnv *env, jint handle, jbyteArray b, jint off, jint len);
jvoid NativeTlsSocket_Write(FNIEnv *env, jint handle, jbyteArray b, jint off, jint len);
jobjectArray NativeTlsSocket_SessionInfo(FNIEnv *env, jint handle);
jvoid NativeTlsSocket_Close(FNIEnv *env, jint handle);

inline constexpr NativeMethod tlsSocketMethods[] = {
    NATIVE_METHOD("open",        "(Ljava/lang/String;II)I", NativeTlsSocket_Open),
    NATIVE_METHOD("read",        "(I[BII)I",                NativeTlsSocket_Read),
    NATIVE_METHOD("write",       "(I[BII)V",                NativeTlsSocket_Write),
    NATIVE_METHOD("sessionInfo", "(I)[Ljava/lang/String;",  NativeTlsSocket_SessionInfo),
    NATIVE_METHOD("close",       "(I)V",                    NativeTlsSocket_Close),
};

#endif
