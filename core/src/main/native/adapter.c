#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <stdbool.h>
#include "adapter_shared.h"

// --- grug Structs ---
struct grug_source_span { size_t offset; size_t line; };
struct grug_error_kind { uint8_t tag[4]; };
struct grug_error {
    struct grug_error_kind kind;
    char* function_name; char* file_path;
    struct { char* line; size_t len; } source;
    struct grug_source_span span;
    char* error_message; char* error_string;
};

struct grug_file_info {
    char* path; char* file_name; char* mod_name;
    char* entity_type; char* entity_name;
    uint64_t file_id;
    struct grug_error error;
};
struct grug_files_slice { struct grug_file_info* ptr; size_t len; };

// Mirrors grug_entity in grug.h. The id is the entity's own, which is what the script's `me` holds,
// and it is unique per entity for the life of the state, whereas the handle's storage may be reused
// after a destroy (#604).
struct grug_entity {
    uint64_t id;
    uint64_t file_id;
    void* data;
};

struct grug_stack_frame;

// Mirrors grug_runtime_error in grug.h. Every string field there is a null terminated pointer, so
// these can be used with %s directly.
enum grug_runtime_error_kind {
    GRUG_RUNTIME_ERROR_STACK_OVERFLOW,
    GRUG_RUNTIME_ERROR_TIME_LIMIT_EXCEEDED,
    GRUG_RUNTIME_ERROR_HOST_FN,
};
struct grug_runtime_error {
    uint32_t error_kind;
    struct { struct grug_stack_frame* frames; size_t len; } call_stack;
    char* export_fn_name;
    char* script_path;
    struct grug_source_span err_span;
    struct { char* ptr; size_t len; } source_line;
    char* error_message;
    char* error_string;
};

struct grug_runtime_error_handler {
    void* user_data;
    void (*drop_fn)(void* user_data);
    void (*handler_fn)(
        void* data,
        struct grug_runtime_error* error
    );
};

struct grug_backend {
    void* obj;
    void* vtable;
};

struct grug_init_settings {
    const char* mod_api_path;
    size_t mod_api_path_len;
    const char* mods_dir_path;
    size_t mods_dir_path_len;
    struct grug_runtime_error_handler runtime_error_handler;
    // Mirrors poll_interval in the pinned grug-rs's grug.h, between the handler and the backend.
    // A mirror without it is eight bytes shorter than the struct grug_default_settings returns, so
    // grug-rs reads the backend field as the interval and the backend itself from past this struct.
    uint64_t poll_interval;
    struct grug_backend backend;
};

// How often grug-rs rescans the mods directory for changes on platforms without a native change
// notification API (Linux and macOS; Windows uses ReadDirectoryChangesW). grug-rs defaults to one
// second, which is the floor under every hot-reload test's wait: a test waits for the engine to
// report its write, and the report only comes after the watcher's next scan. A tenth of a second
// keeps that wait short, and the scan it repeats is a walk of the mods tree, a few hundred metadata
// reads. See #190.
#define GRUG_POLL_INTERVAL_MS 100

// Mirrors grug_compile_settings in the pinned grug-rs's grug.h. grug's mode is per file and fixed
// when the file compiles, so the call that compiles the files takes the whole decision, and it
// takes it per mod: grug-rs asks is_unsafe_mod for the first directory component of each file it
// compiles, on the thread that made the call.
struct grug_compile_settings {
    bool (*is_unsafe_mod)(void* user_data, const char* mod_name, size_t mod_name_len);
    void* user_data;
};

// Every file compiles in safe mode, because no mod's mode reaches the compiler yet: which mods a
// player granted unsafe mode is what the next phase of #334 passes here, from GrugModModes, and a
// mode a user never granted must not be given. A NULL is_unsafe_mod is grug-rs' safe mode for
// every file, which is the one mode this repository had before grug-rs could take another.
static const struct grug_compile_settings GRUG_COMPILE_SAFE = {0};

extern void* grug_init(struct grug_init_settings settings, struct grug_error* out_error);
extern struct grug_init_settings grug_default_settings(void);
extern struct grug_error* grug_all_host_fns_registered(void* state);
extern struct grug_files_slice grug_compile_all_files(void* state, struct grug_compile_settings settings);

// --- JNI Caching (declared extern in adapter_shared.h) ---
jint jni_version;
JavaVM* jvm;
jclass host_functions_class;
static jclass grug_errors_class;
static jmethodID jm_on_runtime_error;
static jmethodID jm_on_host_function_threw;

// --- Runtime Error Handler Callback ---
// The signature here has to match grug_runtime_error_handler.handler_fn in grug.h, which passes a
// single grug_runtime_error*. Every string field in that struct is a null terminated pointer (see
// gruggers-core's runtime_error.rs), so they can be used with %s directly.
static void runtime_error_callback(void* data, struct grug_runtime_error* error) {
    (void)data;
    if (error == NULL) return;

    const char* kind;
    switch (error->error_kind) {
        case GRUG_RUNTIME_ERROR_STACK_OVERFLOW: kind = "Stack overflow"; break;
        case GRUG_RUNTIME_ERROR_TIME_LIMIT_EXCEEDED: kind = "Time limit exceeded"; break;
        case GRUG_RUNTIME_ERROR_HOST_FN: kind = "Host function error"; break;
        default: kind = "Runtime error"; break;
    }

    // error_string is the message grug-rs formats for display: it carries the kind, the call stack
    // and the offending source line. Truncate it so a pathological error can't overflow message[].
    char message[2048];
    snprintf(message, sizeof(message), "%s: %s", kind,
        error->error_string ? error->error_string : "(no message)");

    JNIEnv* env; FILL_ENV(env);
    jstring str = (*env)->NewStringUTF(env, message);
    (*env)->CallStaticVoidMethod(env, grug_errors_class, jm_on_runtime_error, str);
    CHECK(env);
    (*env)->DeleteLocalRef(env, str);
}

// --- JNI Implementation ---
JNIEXPORT void JNICALL
Java_net_grug_minecraft_grug_GrugNative_initGrugAdapter(JNIEnv *env, jclass clazz) {
    (void)clazz;
    jni_version = (*env)->GetVersion(env);
    (*env)->GetJavaVM(env, &jvm);

    jclass local_errors = (*env)->FindClass(env, "net/grug/minecraft/grug/GrugErrors");
    if (!local_errors) return;
    grug_errors_class = (*env)->NewGlobalRef(env, local_errors);
    jm_on_runtime_error = (*env)->GetStaticMethodID(env, grug_errors_class, "onRuntimeError", "(Ljava/lang/String;)V");
    jm_on_host_function_threw = (*env)->GetStaticMethodID(env, grug_errors_class, "onHostFunctionThrew", "(Ljava/lang/Throwable;Ljava/lang/String;Z)V");

    jclass local_gf = (*env)->FindClass(env, "net/grug/minecraft/grug/HostFunctions");
    if (!local_gf) return;
    host_functions_class = (*env)->NewGlobalRef(env, local_gf);

    resolve_generated_method_ids(env, host_functions_class);
}

JNIEXPORT jlong JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeInit(JNIEnv *env, jclass clazz, jstring modApiPath, jstring modsDirPath) {
    (void)clazz;
    const char *c_modApiPath = (*env)->GetStringUTFChars(env, modApiPath, NULL);
    const char *c_modsDirPath = (*env)->GetStringUTFChars(env, modsDirPath, NULL);

    struct grug_init_settings settings = grug_default_settings();
    settings.mod_api_path = c_modApiPath;
    settings.mod_api_path_len = strlen(c_modApiPath);
    settings.mods_dir_path = c_modsDirPath;
    settings.mods_dir_path_len = strlen(c_modsDirPath);
    settings.poll_interval = GRUG_POLL_INTERVAL_MS;
    // grug's init settings declare this handler as an Option, and Rust encodes None using the null
    // niche of the first pointer field. So a NULL user_data here doesn't mean "no user data", it
    // makes Rust read the whole handler as None and silently drop handler_fn, after which no runtime
    // error is ever reported to Java. Any non-null sentinel works, since the callback ignores it.
    settings.runtime_error_handler.user_data = (void*)1;
    settings.runtime_error_handler.drop_fn = NULL;
    settings.runtime_error_handler.handler_fn = runtime_error_callback;

    struct grug_error error;
    memset(&error, 0, sizeof(error));
    
    void *state = grug_init(settings, &error);

    (*env)->ReleaseStringUTFChars(env, modApiPath, c_modApiPath);
    (*env)->ReleaseStringUTFChars(env, modsDirPath, c_modsDirPath);

    if (!state) {
        jclass exceptionClass = (*env)->FindClass(env, "java/lang/RuntimeException");
        (*env)->ThrowNew(env, exceptionClass, error.error_string ? error.error_string : "Failed to initialize grug_state.");
        return 0;
    }

    register_generated_host_fns(state);
    struct grug_error* reg_err = grug_all_host_fns_registered(state);
    if (reg_err) {
        jclass exceptionClass = (*env)->FindClass(env, "java/lang/RuntimeException");
        (*env)->ThrowNew(env, exceptionClass, reg_err->error_string ? reg_err->error_string : "Not all host functions were registered.");
        return 0;
    }

    return (jlong)(intptr_t)state;
}

JNIEXPORT jobjectArray JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeCompileAllFiles(JNIEnv *env, jclass clazz, jlong statePtr) {
    (void)clazz;
    struct grug_files_slice files = grug_compile_all_files((void*)(intptr_t)statePtr, GRUG_COMPILE_SAFE);
    jclass fileInfoClass = (*env)->FindClass(env, "net/grug/minecraft/grug/FileInfo");
    jmethodID constructor = (*env)->GetMethodID(env, fileInfoClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;JLjava/lang/String;)V");
    jobjectArray array = (*env)->NewObjectArray(env, files.len, fileInfoClass, NULL);

    for (size_t i = 0; i < files.len; i++) {
        struct grug_file_info *info = &files.ptr[i];
        jstring path = (*env)->NewStringUTF(env, info->path);
        jstring file_name = (*env)->NewStringUTF(env, info->file_name);
        jstring mod_name = (*env)->NewStringUTF(env, info->mod_name);
        jstring entity_type = (*env)->NewStringUTF(env, info->entity_type);
        jstring entity_name = (*env)->NewStringUTF(env, info->entity_name);

        jstring error_str = NULL;
        if (info->file_id == UINT64_MAX && info->error.error_string) {
            error_str = (*env)->NewStringUTF(env, info->error.error_string);
        }

        jobject obj = (*env)->NewObject(env, fileInfoClass, constructor, path, file_name, mod_name, entity_type, entity_name, (jlong)info->file_id, error_str);
        (*env)->SetObjectArrayElement(env, array, i, obj);

        (*env)->DeleteLocalRef(env, path); (*env)->DeleteLocalRef(env, file_name);
        (*env)->DeleteLocalRef(env, mod_name); (*env)->DeleteLocalRef(env, entity_type);
        (*env)->DeleteLocalRef(env, entity_name); (*env)->DeleteLocalRef(env, obj);
        if (error_str) (*env)->DeleteLocalRef(env, error_str);
    }
    return array;
}

extern void* grug_create_entity(void* state, uint64_t file_id);
extern struct grug_entity* grug_entity_get_data(void* state, void* entity_handle);
extern uint64_t grug_get_on_fn_id(void* state, const char* entity_type, const char* on_fn_name);
extern bool grug_call_export_fn(void* state, void* entity_handle, uint64_t on_fn_id, const union grug_value* args, size_t args_len);
extern void grug_deinit_entity(void* state, void* entity_handle);

JNIEXPORT jlong JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeCreateEntity(JNIEnv *env, jclass clazz, jlong statePtr, jlong fileId) {
    (void)env;
    (void)clazz;
    return (jlong)(intptr_t)grug_create_entity((void*)(intptr_t)statePtr, (uint64_t)fileId);
}

JNIEXPORT jlong JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeGetEntityId(JNIEnv *env, jclass clazz, jlong statePtr, jlong entityHandle) {
    (void)env;
    (void)clazz;
    struct grug_entity* entity = grug_entity_get_data((void*)(intptr_t)statePtr, (void*)(intptr_t)entityHandle);
    return entity ? (jlong)entity->id : -1;
}

JNIEXPORT jlong JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeGetExportFnId(JNIEnv *env, jclass clazz, jlong statePtr, jstring entityType, jstring fnName) {
    (void)clazz;
    const char *c_entityType = (*env)->GetStringUTFChars(env, entityType, NULL);
    const char *c_fnName = (*env)->GetStringUTFChars(env, fnName, NULL);

    uint64_t id = grug_get_on_fn_id((void*)(intptr_t)statePtr, c_entityType, c_fnName);

    (*env)->ReleaseStringUTFChars(env, entityType, c_entityType);
    (*env)->ReleaseStringUTFChars(env, fnName, c_fnName);
    return (jlong)id;
}

JNIEXPORT jboolean JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeCallExportFn(JNIEnv *env, jclass clazz, jlong statePtr, jlong entityHandle, jlong exportFnId) {
    (void)env;
    (void)clazz;
    return grug_call_export_fn((void*)(intptr_t)statePtr, (void*)(intptr_t)entityHandle, (uint64_t)exportFnId, NULL, 0) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeCallExportFnWithId(JNIEnv *env, jclass clazz, jlong statePtr, jlong entityHandle, jlong exportFnId, jlong firstArgId) {
    (void)env;
    (void)clazz;
    union grug_value args[1];
    args[0]._id = (uint64_t)firstArgId;
    return grug_call_export_fn((void*)(intptr_t)statePtr, (void*)(intptr_t)entityHandle, (uint64_t)exportFnId, args, 1) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeCallExportFnWithIds(JNIEnv *env, jclass clazz, jlong statePtr, jlong entityHandle, jlong exportFnId, jlong firstArgId, jlong secondArgId) {
    (void)env;
    (void)clazz;
    union grug_value args[2];
    args[0]._id = (uint64_t)firstArgId;
    args[1]._id = (uint64_t)secondArgId;
    return grug_call_export_fn((void*)(intptr_t)statePtr, (void*)(intptr_t)entityHandle, (uint64_t)exportFnId, args, 2) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeDestroyEntity(JNIEnv *env, jclass clazz, jlong statePtr, jlong entityHandle) {
    (void)env;
    (void)clazz;
    grug_deinit_entity((void*)(intptr_t)statePtr, (void*)(intptr_t)entityHandle);
}

extern struct grug_files_slice grug_update(void* state, struct grug_compile_settings settings);

JNIEXPORT jobjectArray JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeUpdate(JNIEnv *env, jclass clazz, jlong statePtr) {
    (void)clazz;
    struct grug_files_slice files = grug_update((void*)(intptr_t)statePtr, GRUG_COMPILE_SAFE);
    jclass fileInfoClass = (*env)->FindClass(env, "net/grug/minecraft/grug/FileInfo");
    jmethodID constructor = (*env)->GetMethodID(env, fileInfoClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;JLjava/lang/String;)V");
    jobjectArray array = (*env)->NewObjectArray(env, files.len, fileInfoClass, NULL);

    for (size_t i = 0; i < files.len; i++) {
        struct grug_file_info *info = &files.ptr[i];
        jstring path = (*env)->NewStringUTF(env, info->path);
        jstring file_name = (*env)->NewStringUTF(env, info->file_name);
        jstring mod_name = (*env)->NewStringUTF(env, info->mod_name);
        jstring entity_type = (*env)->NewStringUTF(env, info->entity_type);
        jstring entity_name = (*env)->NewStringUTF(env, info->entity_name);

        jstring error_str = NULL;
        if (info->file_id == UINT64_MAX && info->error.error_string) {
            error_str = (*env)->NewStringUTF(env, info->error.error_string);
        }

        jobject obj = (*env)->NewObject(env, fileInfoClass, constructor, path, file_name, mod_name, entity_type, entity_name, (jlong)info->file_id, error_str);
        (*env)->SetObjectArrayElement(env, array, i, obj);

        (*env)->DeleteLocalRef(env, path); (*env)->DeleteLocalRef(env, file_name);
        (*env)->DeleteLocalRef(env, mod_name); (*env)->DeleteLocalRef(env, entity_type);
        (*env)->DeleteLocalRef(env, entity_name); (*env)->DeleteLocalRef(env, obj);
        if (error_str) (*env)->DeleteLocalRef(env, error_str);
    }
    return array;
}

struct grug_str_slice { char** ptr; size_t len; };

extern struct grug_str_slice grug_get_updated_resources(void* state);

JNIEXPORT jobjectArray JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeGetUpdatedResources(JNIEnv *env, jclass clazz, jlong statePtr) {
    (void)clazz;
    struct grug_str_slice resources = grug_get_updated_resources((void*)(intptr_t)statePtr);
    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    jobjectArray array = (*env)->NewObjectArray(env, resources.len, stringClass, NULL);

    for (size_t i = 0; i < resources.len; i++) {
        jstring str = (*env)->NewStringUTF(env, resources.ptr[i]);
        (*env)->SetObjectArrayElement(env, array, i, str);
        (*env)->DeleteLocalRef(env, str);
    }
    return array;
}

extern void grug_set_runtime_error(void* state, const char* message);

JNIEXPORT void JNICALL
Java_net_grug_minecraft_grug_GrugNative_nativeHostFunctionErrorHappened(JNIEnv *env, jclass clazz, jlong statePtr, jstring message) {
    (void)clazz;
    const char *c_message = (*env)->GetStringUTFChars(env, message, NULL);
    
    grug_set_runtime_error((void*)(intptr_t)statePtr, c_message);
    
    (*env)->ReleaseStringUTFChars(env, message, c_message);
}

// Called by a generated host function wrapper (see adapter_shared.h) when the Java function it
// called threw, or when this adapter failed to convert one of the call's arguments. grug-rs cannot
// unwind a Java exception through its Rust frames, so the wrapper has to clear it and say what it
// was; GrugErrors formats it, naming the host function and keeping the Java stack (or naming the
// function when the JVM dropped the stack), and the state is given a runtime error, which stops the
// script at the call that made it. The test runner then fails the test whose call it was, or the
// run itself when the throw had no test call to abort, instead of reporting PASS and leaving the
// stack in the log with no test named (#890).
static void report_threw(JNIEnv* env, void* state, const char* function, jboolean converting_arguments) {
    jthrowable thrown = (*env)->ExceptionOccurred(env);
    if (thrown == NULL) return;
    (*env)->ExceptionClear(env);

    jstring name = (*env)->NewStringUTF(env, function);
    if ((*env)->ExceptionCheck(env)) {
        // A name that cannot be made into a Java string is no reason to lose the report, which
        // names the function when it has no stack to read; only the fallback loses a name.
        (*env)->ExceptionClear(env);
        name = NULL;
    }
    (*env)->CallStaticVoidMethod(env, grug_errors_class, jm_on_host_function_threw, thrown, name, converting_arguments);
    if ((*env)->ExceptionCheck(env)) {
        // The report threw too, which only a bug in GrugErrors can cause. Write it plainly rather
        // than describing it: ExceptionDescribe's line names the game thread, and the harness reads
        // that line as a crash of the game instead of the lost report it is. The script still
        // stops, so the run fails rather than carrying on.
        (*env)->ExceptionClear(env);
        fprintf(stderr, "[grug] a host function threw a Java exception, and reporting it failed\n");
        grug_set_runtime_error(state, "A host function threw a Java exception, and reporting it failed.");
    }
    if (name != NULL) (*env)->DeleteLocalRef(env, name);
    (*env)->DeleteLocalRef(env, thrown);
}

void grug_report_host_function_threw(JNIEnv* env, void* state, const char* function) {
    report_threw(env, state, function, JNI_FALSE);
}

void grug_report_host_argument_threw(JNIEnv* env, void* state, const char* function) {
    report_threw(env, state, function, JNI_TRUE);
}
