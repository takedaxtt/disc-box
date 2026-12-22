#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <jni.h>
#include <android/log.h>
#include <memory>
#include <string>
#include <optional>
#include <cctype>
#include <fstream>
#include <mutex>

#define LOG_TAG "Xbox360Presence"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static std::unique_ptr<discordpp::Client> client;
static std::string diagnosticsDirectory;
static std::mutex diagnosticsMutex;

static void writeNativeDiagnostic(const std::string& message) {
    if (diagnosticsDirectory.empty()) return;

    std::lock_guard<std::mutex> lock(diagnosticsMutex);
    std::ofstream file(
        diagnosticsDirectory + "/native-events.log",
        std::ios::app
    );

    if (file.is_open()) {
        file << message << std::endl;
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_configureDiagnostics(
    JNIEnv* env, jclass, jstring directory
) {
    const char* path = env->GetStringUTFChars(directory, nullptr);

    if (path) {
        diagnosticsDirectory = path;
        env->ReleaseStringUTFChars(directory, path);
        writeNativeDiagnostic("diagnostics_configured");
    }
}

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

static jstring startPresenceInternal(
    JNIEnv* env, jstring gameName, jstring titleId, jlong startedAt,
    jstring gamertagName, jint gamerscore,
    jstring motherboardName, jstring dashboardVersionName
) {
    const char* title = env->GetStringUTFChars(gameName, nullptr);
    const char* rawId = env->GetStringUTFChars(titleId, nullptr);

    std::string game(title ? title : "Jogo desconhecido");
    std::string id(rawId ? rawId : "");

    const char* rawGamertag = gamertagName
        ? env->GetStringUTFChars(gamertagName, nullptr) : nullptr;
    const char* rawMotherboard = motherboardName
        ? env->GetStringUTFChars(motherboardName, nullptr) : nullptr;
    const char* rawDashboard = dashboardVersionName
        ? env->GetStringUTFChars(dashboardVersionName, nullptr) : nullptr;

    std::string gamertag(rawGamertag ? rawGamertag : "");
    std::string motherboard(rawMotherboard ? rawMotherboard : "");
    std::string dashboardVersion(rawDashboard ? rawDashboard : "");

    if (rawGamertag) env->ReleaseStringUTFChars(gamertagName, rawGamertag);
    if (rawMotherboard) env->ReleaseStringUTFChars(motherboardName, rawMotherboard);
    if (rawDashboard) env->ReleaseStringUTFChars(dashboardVersionName, rawDashboard);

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

        if (!diagnosticsDirectory.empty()) {
            bool logReady = client->SetLogDir(
                diagnosticsDirectory,
                discordpp::LoggingSeverity::Info
            );
            writeNativeDiagnostic(
                logReady ? "sdk_log_configured" : "sdk_log_configuration_failed"
            );
        }

        client->SetStatusChangedCallback(
            [](discordpp::Client::Status status,
               discordpp::Client::Error error,
               int32_t errorDetail) {
                writeNativeDiagnostic(
                    "sdk_status=" +
                    discordpp::Client::StatusToString(status) +
                    " error=" + std::to_string(static_cast<int>(error)) +
                    " detail=" + std::to_string(errorDetail)
                );
            }
        );

        client->SetApplicationId(1583555029363728489ULL);
    }

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetName(game);
    activity.SetDetails("🎮 Jogando no Xbox 360");

    std::string state;
    if (!gamertag.empty()) state = gamertag;

    if (gamerscore > 0) {
        if (!state.empty()) state += " | ";
        state += "GS: " + std::to_string(gamerscore);
    }

    if (!motherboard.empty()) {
        if (!state.empty()) state += " | ";
        state += motherboard;
    }

    if (!dashboardVersion.empty()) {
        if (!state.empty()) state += " | ";
        state += "Dash " + dashboardVersion;
    }

    if (!state.empty()) {
        activity.SetState(std::optional<std::string>{state});
    }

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
        assets.SetSmallImage(std::optional<std::string>{
            "https://raw.githubusercontent.com/takedaxtt/disc-box/release/v1.1/app/src/main/assets/xbox360-icon.png"
        });
        assets.SetSmallText(std::optional<std::string>{"Xbox 360"});
        activity.SetAssets(std::optional<discordpp::ActivityAssets>{assets});

        LOGI("Capa selecionada pelo Title ID %s: %s",
             id.c_str(), imageUrl.c_str());
    } else {
        LOGI("Title ID invalido; atividade sem capa.");
    }

    if (startedAt > 0) {
        discordpp::ActivityTimestamps timestamps;
        timestamps.SetStart(static_cast<uint64_t>(startedAt));
        activity.SetTimestamps(
            std::optional<discordpp::ActivityTimestamps>{timestamps}
        );
        LOGI("Cronometro configurado: %lld",
             static_cast<long long>(startedAt));
    }

    client->UpdateRichPresence(
        activity,
        [](discordpp::ClientResult result) {
            if (result.Successful()) {
                writeNativeDiagnostic("presence_update_success");
                LOGI("Rich Presence publicada com sucesso!");
            } else {
                writeNativeDiagnostic(
                    "presence_update_failed: " + result.Error()
                );
                LOGE("Falha na Rich Presence: %s", result.Error().c_str());
            }
        }
    );

    return env->NewStringUTF("Solicitação de Rich Presence enviada.");
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_MainActivity_startPresence(
    JNIEnv* env, jobject, jstring gameName, jstring titleId
) {
    return startPresenceInternal(env, gameName, titleId, 0, nullptr, 0, nullptr, nullptr);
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
    return startPresenceInternal(env, gameName, titleId, 0, nullptr, 0, nullptr, nullptr);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_startPresenceWithTimestamp(
    JNIEnv* env, jclass, jstring gameName, jstring titleId, jlong startedAt
) {
    return startPresenceInternal(env, gameName, titleId, startedAt, nullptr, 0, nullptr, nullptr);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_startPresenceWithMetadata(
    JNIEnv* env, jclass,
    jstring gameName, jstring titleId, jlong startedAt,
    jstring gamertag, jint gamerscore,
    jstring motherboard, jstring dashboardVersion
) {
    return startPresenceInternal(
        env, gameName, titleId, startedAt,
        gamertag, gamerscore, motherboard, dashboardVersion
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
        writeNativeDiagnostic("clear_rich_presence_requested");
        LOGI("Rich Presence limpa pelo Disc Box.");
    }
}
