#include <jni.h>
#include <android/log.h>
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <memory>
#include <chrono>
#include <cstdint>
#include <mutex>
#include <string>
#include <atomic>

namespace {
std::shared_ptr<discordpp::Client> client;
std::mutex clientMutex;
discordpp::Activity latestActivity;
std::atomic_bool retryPending{false};
bool hasLatestActivity = false;
constexpr uint64_t kApplicationId = 1342720574794764409ULL;

std::string fromJava(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

void submitLatestActivity() {
    if (!client || !hasLatestActivity) return;
    client->UpdateRichPresence(latestActivity, [](discordpp::ClientResult result) {
        if (result.Successful()) {
            retryPending.store(false);
            __android_log_print(ANDROID_LOG_INFO, "ResonanceDiscord", "Rich Presence update accepted");
        } else {
            retryPending.store(true);
            const auto message = result.ToString();
            __android_log_print(ANDROID_LOG_ERROR, "ResonanceDiscord",
                "Rich Presence update failed; will retry (type=%d, code=%d): %s",
                static_cast<int>(result.Type()), result.ErrorCode(), message.c_str());
        }
    });
}
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeInitialize(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) client = std::make_shared<discordpp::Client>();
    client->SetApplicationId(kApplicationId);
    __android_log_print(ANDROID_LOG_INFO, "ResonanceDiscord", "Discord application ID configured");
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeUpdate(
    JNIEnv* env, jobject, jstring titleValue, jstring artistValue, jstring albumValue, jstring artworkValue, jboolean playing, jlong positionMs, jlong durationMs) {
    const std::string title = fromJava(env, titleValue);
    const std::string artist = fromJava(env, artistValue);
    const std::string album = fromJava(env, albumValue);
    const std::string artworkUrl = fromJava(env, artworkValue);
    if (title.empty() || artist.empty()) return;
    __android_log_print(ANDROID_LOG_INFO, "ResonanceDiscord",
        "Publishing track update: %s — %s", title.c_str(), artist.c_str());

    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) return;

    discordpp::Activity activity;
    activity.SetName(title);
    activity.SetType(discordpp::ActivityTypes::Listening);
    activity.SetDetails(title);
    std::string state = artist;
    if (playing == JNI_FALSE) state = "Paused • " + state;
    activity.SetState(state);
    if (!artworkUrl.empty() && artworkUrl.size() <= 300 &&
        (artworkUrl.rfind("https://", 0) == 0 || artworkUrl.rfind("http://", 0) == 0)) {
        discordpp::ActivityAssets assets;
        assets.SetLargeImage(artworkUrl);
        assets.SetLargeText(album.empty() ? title : album);
        activity.SetAssets(assets);
    }
    if (playing == JNI_TRUE && durationMs > 0) {
        // Discord Rich Presence timestamps are Unix seconds, not milliseconds.
        const uint64_t now = static_cast<uint64_t>(
            std::chrono::duration_cast<std::chrono::seconds>(
                std::chrono::system_clock::now().time_since_epoch()).count());
        const uint64_t positionSeconds = static_cast<uint64_t>(positionMs / 1000);
        const uint64_t durationSeconds = static_cast<uint64_t>(durationMs / 1000);
        const uint64_t start = now > positionSeconds ? now - positionSeconds : 0;
        discordpp::ActivityTimestamps timestamps;
        timestamps.SetStart(start);
        timestamps.SetEnd(start + durationSeconds);
        activity.SetTimestamps(timestamps);
    }

    latestActivity = activity;
    hasLatestActivity = true;
    retryPending.store(false);
    submitLatestActivity();
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeClear(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    retryPending.store(false);
    hasLatestActivity = false;
    if (client) client->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_app_resonance_scrobble_DiscordRichPresence_nativeRunCallbacks(
    JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (client) {
        discordpp::RunCallbacks();
        if (retryPending.exchange(false) && hasLatestActivity) {
            __android_log_print(ANDROID_LOG_WARN, "ResonanceDiscord", "Retrying the latest Rich Presence activity");
            submitLatestActivity();
        }
    }
}
