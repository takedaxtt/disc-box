#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <jni.h>
#include <android/log.h>
#include <memory>
#include <string>
#include <optional>
#include <cctype>

#define LOG_TAG "Xbox360Presence"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static std::unique_ptr<discordpp::Client> client;

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_MainActivity_stringFromJNI(
    JNIEnv* env, jobject
) {
    return env->NewStringUTF("SDK Discord carregado!");
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_MainActivity_getSdkVersion(
    JNIEnv* env, jobject
) {
    std::string version =
        "Discord SDK: " +
        std::to_string(discordpp::Client::GetVersionMajor()) + "." +
        std::to_string(discordpp::Client::GetVersionMinor()) + "." +
        std::to_string(discordpp::Client::GetVersionPatch()) +
        "\nHash: " + discordpp::Client::GetVersionHash();

    return env->NewStringUTF(version.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_MainActivity_startPresence(
    JNIEnv* env, jobject, jstring gameName, jstring titleId
) {
    const char* title = env->GetStringUTFChars(gameName, nullptr);
    const char* rawId = env->GetStringUTFChars(titleId, nullptr);

    std::string game(title ? title : "Jogo desconhecido");
    std::string id(rawId ? rawId : "");

    if (title) {
        env->ReleaseStringUTFChars(gameName, title);
    }
    if (rawId) {
        env->ReleaseStringUTFChars(titleId, rawId);
    }

    if (id.rfind("0x", 0) == 0 || id.rfind("0X", 0) == 0) {
        id = id.substr(2);
    }

    for (char& c : id) {
        c = static_cast<char>(std::toupper(static_cast<unsigned char>(c)));
    }

    if (!client) {
        client = std::make_unique<discordpp::Client>();
        client->SetApplicationId(1583555029363728489ULL);
    }

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetName(game);
    activity.SetDetails("Jogando no Xbox 360");

    bool validId = id.size() == 8;

    for (char c : id) {
        if (!std::isxdigit(static_cast<unsigned char>(c))) {
            validId = false;
            break;
        }
    }

    if (validId) {
        std::string imageUrl =
            "https://xenia-manager.github.io/x360db/titles/" +
            id + "/artwork/boxart.jpg";

        discordpp::ActivityAssets assets;
        assets.SetLargeImage(std::optional<std::string>{imageUrl});
        assets.SetLargeText(std::optional<std::string>{game});
        activity.SetAssets(std::optional<discordpp::ActivityAssets>{assets});

        LOGI("Capa selecionada pelo Title ID %s: %s",
             id.c_str(), imageUrl.c_str());
    } else {
        LOGI("Title ID invalido; atividade sem capa.");
    }

    client->UpdateRichPresence(
        activity,
        [](discordpp::ClientResult result) {
            if (result.Successful()) {
                LOGI("Rich Presence publicada com sucesso!");
            } else {
                LOGE("Falha na Rich Presence: %s", result.Error().c_str());
            }
        }
    );

    return env->NewStringUTF("Solicitação de Rich Presence enviada.");
}
extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_MainActivity_runDiscordCallbacks(
    JNIEnv*, jobject
) {
    discordpp::RunCallbacks();
}

// Ponte compartilhada para uso pelo serviço em segundo plano.
extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_startPresence(
    JNIEnv* env, jclass, jstring gameName, jstring titleId
) {
    return Java_com_takeda_xbox360presence_MainActivity_startPresence(
        env, nullptr, gameName, titleId
    );
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_runDiscordCallbacks(
    JNIEnv* env, jclass
) {
    Java_com_takeda_xbox360presence_MainActivity_runDiscordCallbacks(
        env, nullptr
    );
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_clearRichPresence(
    JNIEnv*, jclass
) {
    if (client) {
        client->ClearRichPresence();
        LOGI("Rich Presence limpa pelo Disc Box.");
    }
}
