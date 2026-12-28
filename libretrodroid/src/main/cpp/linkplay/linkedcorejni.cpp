#include <jni.h>

#include <vector>

#include "../utils/jnistring.h"
#include "linkedcore.h"

using libretrodroid::LinkedCore;
using libretrodroid::LinkedGames;

namespace {

jbyteArray toJava(JNIEnv* env, const std::vector<uint8_t>& bytes) {
    if (bytes.empty()) return nullptr;
    const auto size = static_cast<jsize>(bytes.size());
    jbyteArray result = env->NewByteArray(size);
    if (result) env->SetByteArrayRegion(result, 0, size, reinterpret_cast<const jbyte*>(bytes.data()));
    return result;
}

std::vector<uint8_t> fromJava(JNIEnv* env, jbyteArray array) {
    std::vector<uint8_t> bytes(static_cast<size_t>(env->GetArrayLength(array)));
    env->GetByteArrayRegion(array, 0, static_cast<jsize>(bytes.size()), reinterpret_cast<jbyte*>(bytes.data()));
    return bytes;
}

}

extern "C" {

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_prepare(
    JNIEnv* env, jobject, jstring corePath, jstring firstGame, jstring secondGame, jint localConsole, jlongArray clocks
) {
    LinkedGames games;
    if (clocks) {
        jlong numbers[libretrodroid::LINKED_CONSOLES * 2] = {};
        env->GetLongArrayRegion(clocks, 0, libretrodroid::LINKED_CONSOLES * 2, numbers);
        for (unsigned i = 0; i < libretrodroid::LINKED_CONSOLES; i++) {
            games.clocks[i] = libretrodroid::PlayerClock {numbers[i * 2], static_cast<int32_t>(numbers[i * 2 + 1])};
        }
    }
    games.corePath = JniString(env, corePath).stdString();
    games.gamePaths = {JniString(env, firstGame).stdString(), JniString(env, secondGame).stdString()};
    games.localConsole = static_cast<unsigned>(localConsole);
    LinkedCore::prepare(std::move(games));
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_isConnected(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return core && core->isConnected();
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_hasStopped(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return !core || core->hasStopped();
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_interpretsSome(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return core && core->interpretsSome();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_changeOption(
    JNIEnv* env, jobject, jstring key, jstring value
) {
    if (auto* core = LinkedCore::current()) core->changeOption(JniString(env, key).stdString(), JniString(env, value).stdString());
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_show(JNIEnv*, jobject, jint console) {
    if (auto* core = LinkedCore::current()) core->show(static_cast<unsigned>(console));
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_exportState(JNIEnv* env, jobject) {
    auto* core = LinkedCore::current();
    return core ? toJava(env, core->exportState()) : nullptr;
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_importState(
    JNIEnv* env, jobject, jbyteArray state
) {
    auto* core = LinkedCore::current();
    if (!core) return false;
    const auto bytes = fromJava(env, state);
    return core->importState(bytes.data(), bytes.size());
}

JNIEXPORT jlong JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_checksum(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return core ? static_cast<jlong>(core->checksum()) : 0;
}

JNIEXPORT jlong JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_frameCount(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return core ? core->frameCount() : 0;
}

JNIEXPORT jlong JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_lastSaveChange(JNIEnv*, jobject) {
    auto* core = LinkedCore::current();
    return core ? core->lastSaveChange() : -1;
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_saveMemory(
    JNIEnv* env, jobject, jint console
) {
    auto* core = LinkedCore::current();
    return core ? toJava(env, core->saveMemory(static_cast<unsigned>(console))) : nullptr;
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_setSaveMemory(
    JNIEnv* env, jobject, jint console, jbyteArray save
) {
    auto* core = LinkedCore::current();
    if (!core) return false;
    const auto bytes = fromJava(env, save);
    return core->setSaveMemory(static_cast<unsigned>(console), bytes.data(), bytes.size());
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_hasClock(JNIEnv*, jobject, jint console) {
    auto* core = LinkedCore::current();
    return core && core->hasClock(static_cast<unsigned>(console));
}

JNIEXPORT jlong JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_clockStart(JNIEnv*, jobject, jint console) {
    auto* core = LinkedCore::current();
    return core ? static_cast<jlong>(core->clockStart(static_cast<unsigned>(console))) : 0;
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LinkedCoreNative_setClockStart(
    JNIEnv*, jobject, jint console, jlong start
) {
    auto* core = LinkedCore::current();
    return core && core->setClockStart(static_cast<unsigned>(console), static_cast<uint64_t>(start));
}

}
