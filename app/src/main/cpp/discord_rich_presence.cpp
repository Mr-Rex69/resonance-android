#include <jni.h>
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <memory>
#include <mutex>
#include <string>

namespace {
std::shared_ptr<discordpp::Client> client;
std::mutex clientMutex;
constexpr uint64_t kApplicationId = 1342720574794764409ULL;

std::string fromJava(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeInitialize(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) client = std::make_shared<discordpp::Client>();
    client->SetApplicationId(kApplicationId);
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeUpdate(
    JNIEnv* env, jobject, jstring titleValue, jstring artistValue, jstring albumValue, jboolean playing) {
    const std::string title = fromJava(env, titleValue);
    const std::string artist = fromJava(env, artistValue);
    const std::string album = fromJava(env, albumValue);
    if (title.empty() || artist.empty()) return;

    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) return;

    discordpp::Activity activity;
    activity.SetDetails(title);
    std::string state = artist;
    if (!album.empty()) state += " • " + album;
    if (playing == JNI_FALSE) state = "Paused • " + state;
    activity.SetState(state);

    client->UpdateRichPresence(activity, [](const discordpp::ClientResult&) {});
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeClear(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (client) client->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeRunCallbacks(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (client) discordpp::RunCallbacks();
}
