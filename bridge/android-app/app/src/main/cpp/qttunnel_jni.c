#include <jni.h>
#include <stdint.h>
#include <dlfcn.h>
#include <pthread.h>

typedef void* (*start_fn)(uint16_t);
typedef const char* (*url_fn)(void*);
typedef void (*stop_fn)(void*);

static void* tunnel_handle = NULL;
static start_fn tunnel_start = NULL;
static url_fn tunnel_url = NULL;
static stop_fn tunnel_stop = NULL;
static pthread_mutex_t load_mutex = PTHREAD_MUTEX_INITIALIZER;

static int ensure_tunnel_symbols(void) {
    pthread_mutex_lock(&load_mutex);
    if (!tunnel_handle) {
        tunnel_handle = dlopen("libqttunnel.so", RTLD_NOW | RTLD_LOCAL);
        if (tunnel_handle) {
            tunnel_start = (start_fn)dlsym(tunnel_handle, "quick_tunnel_start");
            tunnel_url = (url_fn)dlsym(tunnel_handle, "quick_tunnel_url");
            tunnel_stop = (stop_fn)dlsym(tunnel_handle, "quick_tunnel_stop");
            if (!tunnel_start || !tunnel_url || !tunnel_stop) {
                dlclose(tunnel_handle);
                tunnel_handle = NULL;
                tunnel_start = NULL;
                tunnel_url = NULL;
                tunnel_stop = NULL;
            }
        }
    }
    int ok = tunnel_handle && tunnel_start && tunnel_url && tunnel_stop;
    pthread_mutex_unlock(&load_mutex);
    return ok;
}

JNIEXPORT jlong JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1start(JNIEnv* env, jobject self, jint port) {
    (void)env; (void)self;
    if (!ensure_tunnel_symbols()) return 0;
    return (jlong)(uintptr_t)tunnel_start((uint16_t)port);
}

JNIEXPORT jstring JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1url(JNIEnv* env, jobject self, jlong context) {
    (void)self;
    if (!context || !ensure_tunnel_symbols()) return NULL;
    const char* url = tunnel_url((void*)(uintptr_t)context);
    return url ? (*env)->NewStringUTF(env, url) : NULL;
}

JNIEXPORT void JNICALL
Java_com_apex_bridge_FileServerService_quick_1tunnel_1stop(JNIEnv* env, jobject self, jlong context) {
    (void)env; (void)self;
    if (context && ensure_tunnel_symbols()) tunnel_stop((void*)(uintptr_t)context);
}
