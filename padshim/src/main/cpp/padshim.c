#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <poll.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define JNI_FN(name) Java_com_nendo_argosy_padshim_PadShim_##name
#define MAX_TRACKED_FD 1024
#define FF_SLOTS 16
#define READ_BATCH 64
#define ABS_FIELDS 5

static int ff_map[MAX_TRACKED_FD][FF_SLOTS];
static int ff_map_ready = 0;

static void ff_map_init(void) {
    if (ff_map_ready) return;
    for (int fd = 0; fd < MAX_TRACKED_FD; fd++) {
        for (int slot = 0; slot < FF_SLOTS; slot++) ff_map[fd][slot] = -1;
    }
    ff_map_ready = 1;
}

static int *ff_slot(int uinput_fd, int virtual_id) {
    if (uinput_fd < 0 || uinput_fd >= MAX_TRACKED_FD) return NULL;
    if (virtual_id < 0 || virtual_id >= FF_SLOTS) return NULL;
    ff_map_init();
    return &ff_map[uinput_fd][virtual_id];
}

static jstring string_ioctl(JNIEnv *env, int fd, unsigned long request_base) {
    char buffer[256];
    memset(buffer, 0, sizeof buffer);
    unsigned long request;
    if (request_base == 'N') request = EVIOCGNAME(sizeof buffer - 1);
    else if (request_base == 'U') request = EVIOCGUNIQ(sizeof buffer - 1);
    else request = EVIOCGPHYS(sizeof buffer - 1);
    if (ioctl(fd, request, buffer) < 0) return NULL;
    return (*env)->NewStringUTF(env, buffer);
}

JNIEXPORT jint JNICALL JNI_FN(openNode)(JNIEnv *env, jclass clazz, jstring path, jboolean writable) {
    (void)clazz;
    const char *chars = (*env)->GetStringUTFChars(env, path, NULL);
    if (chars == NULL) return -ENOMEM;
    int flags = (writable ? O_RDWR : O_RDONLY) | O_NONBLOCK | O_CLOEXEC;
    int fd = open(chars, flags);
    int error = errno;
    (*env)->ReleaseStringUTFChars(env, path, chars);
    return fd < 0 ? -error : fd;
}

JNIEXPORT void JNICALL JNI_FN(closeFd)(JNIEnv *env, jclass clazz, jint fd) {
    (void)env;
    (void)clazz;
    if (fd >= 0) close(fd);
}

JNIEXPORT jint JNICALL JNI_FN(grab)(JNIEnv *env, jclass clazz, jint fd, jboolean on) {
    (void)env;
    (void)clazz;
    return ioctl(fd, EVIOCGRAB, on ? 1 : 0) < 0 ? -errno : 0;
}

JNIEXPORT jintArray JNICALL JNI_FN(identity)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    struct input_id id;
    if (ioctl(fd, EVIOCGID, &id) < 0) return NULL;
    jint values[4] = { id.bustype, id.vendor, id.product, id.version };
    jintArray result = (*env)->NewIntArray(env, 4);
    if (result != NULL) (*env)->SetIntArrayRegion(env, result, 0, 4, values);
    return result;
}

JNIEXPORT jstring JNICALL JNI_FN(name)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    return string_ioctl(env, fd, 'N');
}

JNIEXPORT jstring JNICALL JNI_FN(uniq)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    return string_ioctl(env, fd, 'U');
}

JNIEXPORT jstring JNICALL JNI_FN(phys)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    return string_ioctl(env, fd, 'P');
}

JNIEXPORT jbyteArray JNICALL JNI_FN(bits)(JNIEnv *env, jclass clazz, jint fd, jint type, jint maxCode) {
    (void)clazz;
    int size = maxCode / 8 + 1;
    unsigned char buffer[KEY_MAX / 8 + 1];
    if (size <= 0 || (size_t)size > sizeof buffer) return NULL;
    memset(buffer, 0, sizeof buffer);
    if (ioctl(fd, EVIOCGBIT(type, size), buffer) < 0) return NULL;
    jbyteArray result = (*env)->NewByteArray(env, size);
    if (result != NULL) (*env)->SetByteArrayRegion(env, result, 0, size, (const jbyte *)buffer);
    return result;
}

JNIEXPORT jbyteArray JNICALL JNI_FN(keyState)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    unsigned char buffer[KEY_MAX / 8 + 1];
    memset(buffer, 0, sizeof buffer);
    if (ioctl(fd, EVIOCGKEY(sizeof buffer), buffer) < 0) return NULL;
    jbyteArray result = (*env)->NewByteArray(env, sizeof buffer);
    if (result != NULL) (*env)->SetByteArrayRegion(env, result, 0, sizeof buffer, (const jbyte *)buffer);
    return result;
}

JNIEXPORT jintArray JNICALL JNI_FN(absInfo)(JNIEnv *env, jclass clazz, jint fd, jint code) {
    (void)clazz;
    struct input_absinfo info;
    if (ioctl(fd, EVIOCGABS(code), &info) < 0) return NULL;
    jint values[6] = { info.value, info.minimum, info.maximum, info.fuzz, info.flat, info.resolution };
    jintArray result = (*env)->NewIntArray(env, 6);
    if (result != NULL) (*env)->SetIntArrayRegion(env, result, 0, 6, values);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(readEvents)(JNIEnv *env, jclass clazz, jint fd, jintArray out) {
    (void)clazz;
    jsize capacity = (*env)->GetArrayLength(env, out) / 3;
    if (capacity <= 0) return -EINVAL;
    if (capacity > READ_BATCH) capacity = READ_BATCH;
    struct input_event events[READ_BATCH];
    ssize_t bytes = read(fd, events, sizeof(struct input_event) * (size_t)capacity);
    if (bytes < 0) return errno == EAGAIN ? 0 : -errno;
    int count = (int)(bytes / (ssize_t)sizeof(struct input_event));
    jint flat[READ_BATCH * 3];
    for (int i = 0; i < count; i++) {
        flat[i * 3] = events[i].type;
        flat[i * 3 + 1] = events[i].code;
        flat[i * 3 + 2] = events[i].value;
    }
    (*env)->SetIntArrayRegion(env, out, 0, count * 3, flat);
    return count;
}

JNIEXPORT jint JNICALL JNI_FN(pollFds)(JNIEnv *env, jclass clazz, jintArray fds, jint timeoutMs, jintArray revents) {
    (void)clazz;
    jsize count = (*env)->GetArrayLength(env, fds);
    if (count > MAX_TRACKED_FD) return -EINVAL;
    struct pollfd polls[MAX_TRACKED_FD];
    jint values[MAX_TRACKED_FD];
    (*env)->GetIntArrayRegion(env, fds, 0, count, values);
    for (jsize i = 0; i < count; i++) {
        polls[i].fd = values[i];
        polls[i].events = POLLIN;
        polls[i].revents = 0;
    }
    int ready = poll(polls, (nfds_t)count, timeoutMs);
    if (ready < 0) return errno == EINTR ? 0 : -errno;
    for (jsize i = 0; i < count; i++) values[i] = polls[i].revents;
    (*env)->SetIntArrayRegion(env, revents, 0, count, values);
    return ready;
}

JNIEXPORT jint JNICALL JNI_FN(createUinput)(JNIEnv *env, jclass clazz, jstring name, jint bus, jint vendor,
                                            jint product, jint version, jstring phys, jintArray keys,
                                            jintArray absAxes, jint ffMax) {
    (void)clazz;
    int fd = open("/dev/uinput", O_RDWR | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) return -errno;
    int failed = 0;
    jsize key_count = (*env)->GetArrayLength(env, keys);
    if (key_count > 0) {
        failed |= ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0;
        jint *key_values = (*env)->GetIntArrayElements(env, keys, NULL);
        for (jsize i = 0; i < key_count && !failed; i++) failed |= ioctl(fd, UI_SET_KEYBIT, key_values[i]) < 0;
        (*env)->ReleaseIntArrayElements(env, keys, key_values, JNI_ABORT);
    }
    jsize abs_values_count = (*env)->GetArrayLength(env, absAxes);
    if (abs_values_count >= ABS_FIELDS && !failed) {
        failed |= ioctl(fd, UI_SET_EVBIT, EV_ABS) < 0;
        jint *abs_values = (*env)->GetIntArrayElements(env, absAxes, NULL);
        for (jsize i = 0; i + ABS_FIELDS <= abs_values_count && !failed; i += ABS_FIELDS) {
            struct uinput_abs_setup setup;
            memset(&setup, 0, sizeof setup);
            setup.code = (unsigned short)abs_values[i];
            setup.absinfo.minimum = abs_values[i + 1];
            setup.absinfo.maximum = abs_values[i + 2];
            setup.absinfo.fuzz = abs_values[i + 3];
            setup.absinfo.flat = abs_values[i + 4];
            failed |= ioctl(fd, UI_SET_ABSBIT, setup.code) < 0;
            failed |= ioctl(fd, UI_ABS_SETUP, &setup) < 0;
        }
        (*env)->ReleaseIntArrayElements(env, absAxes, abs_values, JNI_ABORT);
    }
    if (ffMax > 0 && !failed) {
        failed |= ioctl(fd, UI_SET_EVBIT, EV_FF) < 0;
        failed |= ioctl(fd, UI_SET_FFBIT, FF_RUMBLE) < 0;
    }
    if (phys != NULL && !failed) {
        const char *phys_chars = (*env)->GetStringUTFChars(env, phys, NULL);
        if (phys_chars != NULL) {
            failed |= ioctl(fd, UI_SET_PHYS, phys_chars) < 0;
            (*env)->ReleaseStringUTFChars(env, phys, phys_chars);
        }
    }
    if (!failed) {
        struct uinput_setup setup;
        memset(&setup, 0, sizeof setup);
        setup.id.bustype = (unsigned short)bus;
        setup.id.vendor = (unsigned short)vendor;
        setup.id.product = (unsigned short)product;
        setup.id.version = (unsigned short)version;
        setup.ff_effects_max = ffMax > 0 ? (unsigned int)ffMax : 0;
        const char *name_chars = (*env)->GetStringUTFChars(env, name, NULL);
        if (name_chars != NULL) {
            strncpy(setup.name, name_chars, UINPUT_MAX_NAME_SIZE - 1);
            (*env)->ReleaseStringUTFChars(env, name, name_chars);
        }
        failed |= ioctl(fd, UI_DEV_SETUP, &setup) < 0;
        failed |= !failed && ioctl(fd, UI_DEV_CREATE) < 0;
    }
    if (failed) {
        int error = errno;
        close(fd);
        return -(error != 0 ? error : EIO);
    }
    if (fd < MAX_TRACKED_FD) {
        ff_map_init();
        for (int slot = 0; slot < FF_SLOTS; slot++) ff_map[fd][slot] = -1;
    }
    return fd;
}

JNIEXPORT jstring JNICALL JNI_FN(uinputSysname)(JNIEnv *env, jclass clazz, jint fd) {
    (void)clazz;
    char buffer[64];
    memset(buffer, 0, sizeof buffer);
    if (ioctl(fd, UI_GET_SYSNAME(sizeof buffer - 1), buffer) < 0) return NULL;
    return (*env)->NewStringUTF(env, buffer);
}

JNIEXPORT void JNICALL JNI_FN(destroyUinput)(JNIEnv *env, jclass clazz, jint fd) {
    (void)env;
    (void)clazz;
    if (fd < 0) return;
    ioctl(fd, UI_DEV_DESTROY);
    close(fd);
}

JNIEXPORT jint JNICALL JNI_FN(emit)(JNIEnv *env, jclass clazz, jint fd, jintArray events, jint count) {
    (void)clazz;
    if (count <= 0) return 0;
    if (count > READ_BATCH) return -EINVAL;
    jint flat[READ_BATCH * 3];
    (*env)->GetIntArrayRegion(env, events, 0, count * 3, flat);
    struct input_event out[READ_BATCH];
    memset(out, 0, sizeof out);
    for (int i = 0; i < count; i++) {
        out[i].type = (unsigned short)flat[i * 3];
        out[i].code = (unsigned short)flat[i * 3 + 1];
        out[i].value = flat[i * 3 + 2];
    }
    ssize_t written = write(fd, out, sizeof(struct input_event) * (size_t)count);
    return written < 0 ? -errno : (jint)(written / (ssize_t)sizeof(struct input_event));
}

JNIEXPORT jint JNICALL JNI_FN(ffUpload)(JNIEnv *env, jclass clazz, jint uinputFd, jint requestId, jint physFd) {
    (void)env;
    (void)clazz;
    struct uinput_ff_upload upload;
    memset(&upload, 0, sizeof upload);
    upload.request_id = (unsigned int)requestId;
    if (ioctl(uinputFd, UI_BEGIN_FF_UPLOAD, &upload) < 0) return -errno;
    int *slot = ff_slot(uinputFd, upload.effect.id);
    int result = 0;
    if (slot != NULL && physFd >= 0) {
        struct ff_effect effect = upload.effect;
        effect.id = (short)*slot;
        if (ioctl(physFd, EVIOCSFF, &effect) < 0) {
            result = -errno;
        } else {
            *slot = effect.id;
            result = effect.id;
        }
    }
    upload.retval = 0;
    ioctl(uinputFd, UI_END_FF_UPLOAD, &upload);
    return result;
}

JNIEXPORT jint JNICALL JNI_FN(ffErase)(JNIEnv *env, jclass clazz, jint uinputFd, jint requestId, jint physFd) {
    (void)env;
    (void)clazz;
    struct uinput_ff_erase erase;
    memset(&erase, 0, sizeof erase);
    erase.request_id = (unsigned int)requestId;
    if (ioctl(uinputFd, UI_BEGIN_FF_ERASE, &erase) < 0) return -errno;
    int *slot = ff_slot(uinputFd, (int)erase.effect_id);
    if (slot != NULL && *slot >= 0) {
        if (physFd >= 0) ioctl(physFd, EVIOCRMFF, *slot);
        *slot = -1;
    }
    erase.retval = 0;
    ioctl(uinputFd, UI_END_FF_ERASE, &erase);
    return 0;
}

JNIEXPORT jint JNICALL JNI_FN(ffPlay)(JNIEnv *env, jclass clazz, jint uinputFd, jint physFd, jint virtualId,
                                      jint value) {
    (void)env;
    (void)clazz;
    int *slot = ff_slot(uinputFd, virtualId);
    if (slot == NULL || *slot < 0 || physFd < 0) return -ENOENT;
    struct input_event play;
    memset(&play, 0, sizeof play);
    play.type = EV_FF;
    play.code = (unsigned short)*slot;
    play.value = value;
    return write(physFd, &play, sizeof play) < 0 ? -errno : 0;
}

JNIEXPORT void JNICALL JNI_FN(ffForget)(JNIEnv *env, jclass clazz, jint uinputFd) {
    (void)env;
    (void)clazz;
    if (uinputFd < 0 || uinputFd >= MAX_TRACKED_FD) return;
    ff_map_init();
    for (int slot = 0; slot < FF_SLOTS; slot++) ff_map[uinputFd][slot] = -1;
}
