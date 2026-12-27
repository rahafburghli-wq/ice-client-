#include <android/log.h>
#include <android/native_activity.h>
#include <dlfcn.h>
#include <jni.h>

#include <mutex>
#include <string>
#include <utility>
#include <unistd.h>

namespace {
constexpr const char* kTag = "IceMinecraftHost";
std::mutex g_path_mutex;
std::string g_real_library_path;
void* g_real_library_handle = nullptr;

using NativeActivityEntry = void (*)(ANativeActivity*, void*, size_t);

void finishWithError(ANativeActivity* activity, const char* message) {
    __android_log_print(ANDROID_LOG_ERROR, kTag, "%s", message);
    if (activity != nullptr) {
        ANativeActivity_finish(activity);
    }
}
}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_app_IceMinecraftNative_setRealLibraryPath(
    JNIEnv* env,
    jclass,
    jstring java_path) {
    if (java_path == nullptr) return JNI_FALSE;

    const char* utf_path = env->GetStringUTFChars(java_path, nullptr);
    if (utf_path == nullptr) return JNI_FALSE;

    std::string path(utf_path);
    env->ReleaseStringUTFChars(java_path, utf_path);

    if (path.empty() || path.front() != '/' ||
        path.find("/com.iceclient.app") != std::string::npos ||
        access(path.c_str(), R_OK) != 0) {
        __android_log_print(
            ANDROID_LOG_ERROR, kTag,
            "Rejected unavailable or non-game native library path: %s",
            path.c_str());
        return JNI_FALSE;
    }

    std::lock_guard<std::mutex> guard(g_path_mutex);
    g_real_library_path = std::move(path);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_app_IceMinecraftNative_bindActivityContext(
    JNIEnv* env,
    jclass,
    jobject activity,
    jobject replacement_context) {
    if (activity == nullptr || replacement_context == nullptr) return JNI_FALSE;

    jclass wrapper_class = env->FindClass("android/content/ContextWrapper");
    if (wrapper_class == nullptr) {
        env->ExceptionClear();
        __android_log_print(ANDROID_LOG_ERROR, kTag, "ContextWrapper class unavailable");
        return JNI_FALSE;
    }

    jfieldID base_field = env->GetFieldID(
        wrapper_class, "mBase", "Landroid/content/Context;");
    if (base_field == nullptr) {
        env->ExceptionClear();
        env->DeleteLocalRef(wrapper_class);
        __android_log_print(ANDROID_LOG_ERROR, kTag, "ContextWrapper base field unavailable");
        return JNI_FALSE;
    }

    env->SetObjectField(activity, base_field, replacement_context);
    const bool failed = env->ExceptionCheck();
    if (failed) env->ExceptionClear();
    env->DeleteLocalRef(wrapper_class);
    if (failed) {
        __android_log_print(ANDROID_LOG_ERROR, kTag, "Could not attach Ice's game context");
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

/**
 * Android NativeActivity loads this Ice-owned library using the lib_name declared
 * in the Ice manifest. We then forward the standard native entry call to the
 * library in the user's installed Minecraft package.
 */
extern "C" __attribute__((visibility("default")))
void ANativeActivity_onCreate(
    ANativeActivity* activity,
    void* saved_state,
    size_t saved_state_size) {
    std::string real_path;
    {
        std::lock_guard<std::mutex> guard(g_path_mutex);
        real_path = g_real_library_path;
    }

    if (real_path.empty()) {
        finishWithError(activity, "Minecraft native library path was not configured.");
        return;
    }

    if (g_real_library_handle == nullptr) {
        dlerror();
        g_real_library_handle = dlopen(real_path.c_str(), RTLD_NOW | RTLD_LOCAL);
    }
    if (g_real_library_handle == nullptr) {
        const char* error = dlerror();
        __android_log_print(
            ANDROID_LOG_ERROR, kTag,
            "Could not load the installed Minecraft native library (%s): %s",
            real_path.c_str(), error == nullptr ? "unknown linker error" : error);
        ANativeActivity_finish(activity);
        return;
    }

    dlerror();
    auto real_entry = reinterpret_cast<NativeActivityEntry>(
        dlsym(g_real_library_handle, "ANativeActivity_onCreate"));
    const char* symbol_error = dlerror();
    if (real_entry == nullptr || symbol_error != nullptr ||
        reinterpret_cast<void*>(real_entry) == reinterpret_cast<void*>(&ANativeActivity_onCreate)) {
        finishWithError(activity, "Installed Minecraft library does not expose ANativeActivity_onCreate.");
        return;
    }

    __android_log_print(ANDROID_LOG_INFO, kTag, "Forwarding native startup to installed Minecraft.");
    real_entry(activity, saved_state, saved_state_size);
}
