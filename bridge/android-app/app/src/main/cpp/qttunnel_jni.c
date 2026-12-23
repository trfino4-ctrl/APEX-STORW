#include <jni.h>
#include <stdint.h>

extern void* quick_tunnel_start(uint16_t port);
extern const char* quick_tunnel_url(void* ctx);
extern void quick_tunnel_stop(void* ctx);

JNIEXPORT jlong JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1start(JNIEnv* env, jobject self, jint port) {
    (void)env; (void)self;
    return (jlong)(uintptr_t)quick_tunnel_start((uint16_t)port);
}

JNIEXPORT jstring JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1url(JNIEnv* env, jobject self, jlong context) {
    (void)self;
    if (!context) return NULL;
    const char* url = quick_tunnel_url((void*)(uintptr_t)context);
    return url ? (*env)->NewStringUTF(env, url) : NULL;
}

JNIEXPORT void JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1stop(JNIEnv* env, jobject self, jlong context) {
    (void)env; (void)self;
    if (context) quick_tunnel_stop((void*)(uintptr_t)context);
}
