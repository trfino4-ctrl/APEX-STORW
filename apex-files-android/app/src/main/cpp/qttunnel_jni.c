#include <jni.h>
#include <stdint.h>
extern void* quick_tunnel_start(uint16_t port);
extern const char* quick_tunnel_url(void* ctx);
extern void quick_tunnel_stop(void* ctx);
JNIEXPORT jlong JNICALL Java_com_aitechdb_ghostchat_MainActivity_quick_1tunnel_1start(JNIEnv* e,jobject o,jint p){return (jlong)(uintptr_t)quick_tunnel_start((uint16_t)p);}
JNIEXPORT jstring JNICALL Java_com_aitechdb_ghostchat_MainActivity_quick_1tunnel_1url(JNIEnv* e,jobject o,jlong c){if(!c)return NULL;const char*u=quick_tunnel_url((void*)(uintptr_t)c);return u?(*e)->NewStringUTF(e,u):NULL;}
JNIEXPORT void JNICALL Java_com_aitechdb_ghostchat_MainActivity_quick_1tunnel_1stop(JNIEnv* e,jobject o,jlong c){if(c)quick_tunnel_stop((void*)(uintptr_t)c);}
