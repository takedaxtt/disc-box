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
#include <chrono>
#include <cstdint>

#define LOG_TAG "Xbox360Presence"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Infraestrutura JNI para acesso ao armazenamento seguro de tokens.
static JavaVM* gJavaVm = nullptr;
static jclass gDiscordBridgeClass = nullptr;


extern "C"
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    gJavaVm = vm;

    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }

    jclass localClass = env->FindClass(
        "com/takeda/xbox360presence/DiscordBridge"
    );

    if (!localClass) {
        return JNI_ERR;
    }

    gDiscordBridgeClass = static_cast<jclass>(
        env->NewGlobalRef(localClass)
    );
    env->DeleteLocalRef(localClass);

    if (!gDiscordBridgeClass) {
        return JNI_ERR;
    }

    return JNI_VERSION_1_6;
}


static JNIEnv* acquireJniEnv(bool& attached) {
    attached = false;

    if (!gJavaVm) return nullptr;

    JNIEnv* env = nullptr;
    jint result = gJavaVm->GetEnv(
        reinterpret_cast<void**>(&env),
        JNI_VERSION_1_6
    );

    if (result == JNI_OK) return env;
    if (result != JNI_EDETACHED) return nullptr;

    if (gJavaVm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
        return nullptr;
    }

    attached = true;
    return env;
}

static void releaseJniEnv(bool attached) {
    if (attached && gJavaVm) {
        gJavaVm->DetachCurrentThread();
    }
}


static bool saveTokensToJava(
    const std::string& accessToken,
    const std::string& refreshToken,
    const std::string& tokenType,
    jlong expiresAt
) {
    bool attached = false;
    JNIEnv* env = acquireJniEnv(attached);
    if (!env || !gDiscordBridgeClass) {
        releaseJniEnv(attached);
        return false;
    }

    jmethodID method = env->GetStaticMethodID(
        gDiscordBridgeClass,
        "saveDiscordTokens",
        "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;J)Z"
    );

    if (!method) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        releaseJniEnv(attached);
        return false;
    }

    jstring access = env->NewStringUTF(accessToken.c_str());
    jstring refresh = env->NewStringUTF(refreshToken.c_str());
    jstring type = env->NewStringUTF(tokenType.c_str());

    if (!access || !refresh || !type) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (access) env->DeleteLocalRef(access);
        if (refresh) env->DeleteLocalRef(refresh);
        if (type) env->DeleteLocalRef(type);
        releaseJniEnv(attached);
        return false;
    }

    jboolean saved = env->CallStaticBooleanMethod(
        gDiscordBridgeClass,
        method,
        access,
        refresh,
        type,
        expiresAt
    );

    bool failed = env->ExceptionCheck();
    if (failed) env->ExceptionClear();

    env->DeleteLocalRef(access);
    env->DeleteLocalRef(refresh);
    env->DeleteLocalRef(type);

    releaseJniEnv(attached);
    return !failed && saved == JNI_TRUE;
}



static bool clearTokensFromJava() {
    bool attached = false;
    JNIEnv* env = acquireJniEnv(attached);

    if (!env || !gDiscordBridgeClass) {
        releaseJniEnv(attached);
        return false;
    }

    jmethodID method = env->GetStaticMethodID(
        gDiscordBridgeClass,
        "clearSavedDiscordTokens",
        "()V"
    );

    if (!method) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        releaseJniEnv(attached);
        return false;
    }

    env->CallStaticVoidMethod(gDiscordBridgeClass, method);

    bool failed = env->ExceptionCheck();
    if (failed) env->ExceptionClear();

    releaseJniEnv(attached);
    return !failed;
}


static bool loadTokensFromJava(
    std::string& accessToken,
    std::string& refreshToken,
    std::string& tokenType,
    jlong& expiresAt
) {
    bool attached = false;
    JNIEnv* env = acquireJniEnv(attached);

    if (!env || !gDiscordBridgeClass) {
        releaseJniEnv(attached);
        return false;
    }

    jmethodID method = env->GetStaticMethodID(
        gDiscordBridgeClass,
        "loadDiscordTokensArray",
        "()[Ljava/lang/String;"
    );

    if (!method) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        releaseJniEnv(attached);
        return false;
    }

    jobjectArray values = static_cast<jobjectArray>(
        env->CallStaticObjectMethod(gDiscordBridgeClass, method)
    );

    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        releaseJniEnv(attached);
        return false;
    }

    if (!values || env->GetArrayLength(values) != 4) {
        if (values) env->DeleteLocalRef(values);
        releaseJniEnv(attached);
        return false;
    }

    std::string fields[4];
    bool valid = true;

    for (jsize i = 0; i < 4; ++i) {
        jstring value = static_cast<jstring>(
            env->GetObjectArrayElement(values, i)
        );

        if (!value) {
            valid = false;
            break;
        }

        const char* chars = env->GetStringUTFChars(value, nullptr);
        if (!chars) {
            env->DeleteLocalRef(value);
            valid = false;
            break;
        }

        fields[i] = chars;
        env->ReleaseStringUTFChars(value, chars);
        env->DeleteLocalRef(value);
    }

    env->DeleteLocalRef(values);

    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        valid = false;
    }

    if (valid) {
        try {
            accessToken = fields[0];
            refreshToken = fields[1];
            tokenType = fields[2];
            expiresAt = static_cast<jlong>(std::stoll(fields[3]));

            valid = !accessToken.empty()
                && !refreshToken.empty()
                && !tokenType.empty()
                && expiresAt > 0;
        } catch (...) {
            valid = false;
        }
    }

    releaseJniEnv(attached);
    return valid;
}

static std::unique_ptr<discordpp::Client> client;

static std::mutex presenceMutex;
static std::unique_ptr<discordpp::Activity> currentPresenceActivity;
static std::string currentPresenceTitleId;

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

static void refreshDiscordSession();

static std::mutex clientInitMutex;
static void handleDiscordStatusChanged(
    discordpp::Client::Status status
);

static void ensureDiscordClient() {
    std::lock_guard<std::mutex> lock(clientInitMutex);

    if (client) return;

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
            handleDiscordStatusChanged(status);
        }
    );

    client->SetApplicationId(1583555029363728489ULL);

    client->SetTokenExpirationCallback([]() {
        writeNativeDiagnostic("discord_token_expiration_callback");
        refreshDiscordSession();
    });
}


// Estado da autenticação OAuth2. Tokens não são gravados em disco ou logs.
static std::mutex authMutex;
static std::mutex tokenStoreMutex;
static std::string authStatus = "not_connected";
static std::string discordAccountName;
static std::string pendingCodeVerifier;
static bool refreshInFlight = false;
static uint64_t authGeneration = 0;

static void handleDiscordStatusChanged(
    discordpp::Client::Status status
) {
    if (status != discordpp::Client::Status::Disconnected) {
        return;
    }

    std::lock_guard<std::mutex> lock(authMutex);

    if (authStatus == "disconnecting") {
        authStatus = "not_connected";
        writeNativeDiagnostic("discord_disconnect_completed");
    }
}

static bool clearTokensFromJavaSynchronized() {
    std::lock_guard<std::mutex> lock(tokenStoreMutex);
    return clearTokensFromJava();
}

static uint64_t beginAuthGeneration() {
    std::lock_guard<std::mutex> lock(authMutex);
    return ++authGeneration;
}

static bool isAuthGenerationCurrent(uint64_t generation) {
    std::lock_guard<std::mutex> lock(authMutex);
    return authGeneration == generation;
}

static bool setAuthStatusIfCurrent(
    uint64_t generation,
    const std::string& status
) {
    std::lock_guard<std::mutex> lock(authMutex);

    if (authGeneration != generation) {
        return false;
    }

    authStatus = status;
    return true;
}



static bool saveTokensToJavaIfCurrent(
    uint64_t generation,
    const std::string& accessToken,
    const std::string& refreshToken,
    const std::string& tokenType,
    jlong expiresAt
) {
    std::lock_guard<std::mutex> lock(tokenStoreMutex);

    if (!isAuthGenerationCurrent(generation)) {
        return false;
    }

    return saveTokensToJava(
        accessToken,
        refreshToken,
        tokenType,
        expiresAt
    );
}

static void setAuthStatus(const std::string& status) {
    std::lock_guard<std::mutex> lock(authMutex);
    authStatus = status;
}


static void connectWithAccessToken(
    const std::string& accessToken,
    uint64_t generation
) {
    if (!isAuthGenerationCurrent(generation)) return;

    client->UpdateToken(
        discordpp::AuthorizationTokenType::Bearer,
        accessToken,
        [accessToken, generation](discordpp::ClientResult updateResult) {
            if (!isAuthGenerationCurrent(generation)) return;

            if (!updateResult.Successful()) {
                setAuthStatusIfCurrent(generation, "error");
                writeNativeDiagnostic("discord_token_update_failed");
                return;
            }

            if (!isAuthGenerationCurrent(generation)) return;

            client->Connect();
            setAuthStatusIfCurrent(generation, "connected");
            writeNativeDiagnostic("discord_session_restored");

            client->FetchCurrentUser(
                discordpp::AuthorizationTokenType::Bearer,
                accessToken,
                [generation](discordpp::ClientResult userResult,
                             uint64_t userId,
                             std::string userName) {
                    if (!userResult.Successful()
                        || !isAuthGenerationCurrent(generation)) {
                        return;
                    }

                    std::lock_guard<std::mutex> lock(authMutex);
                    if (authGeneration == generation) {
                        discordAccountName = userName;
                    }
                }
            );
        }
    );
}

static void refreshDiscordSession() {
    uint64_t generation;

    {
        std::lock_guard<std::mutex> lock(authMutex);

        if (authStatus == "disconnecting"
            || authStatus == "not_connected") {
            writeNativeDiagnostic("discord_refresh_ignored_without_session");
            return;
        }

        if (refreshInFlight) {
            writeNativeDiagnostic("discord_refresh_already_in_flight");
            return;
        }

        generation = ++authGeneration;
        refreshInFlight = true;
        authStatus = "exchanging";
    }

    std::string oldAccessToken;
    std::string oldRefreshToken;
    std::string tokenType;
    jlong oldExpiresAt = 0;

    if (!loadTokensFromJava(
            oldAccessToken,
            oldRefreshToken,
            tokenType,
            oldExpiresAt)
        || tokenType != "Bearer") {

        {
            std::lock_guard<std::mutex> lock(authMutex);
            if (authGeneration == generation) {
                refreshInFlight = false;
                authStatus = "error";
            }
        }

        writeNativeDiagnostic("discord_refresh_tokens_unavailable");
        return;
    }

    client->RefreshToken(
        1583555029363728489ULL,
        oldRefreshToken,
        [generation](discordpp::ClientResult result,
                     std::string newAccessToken,
                     std::string newRefreshToken,
                     discordpp::AuthorizationTokenType newTokenType,
                     int32_t expiresIn,
                     std::string scopes) {

            if (!isAuthGenerationCurrent(generation)) return;

            if (!result.Successful()
                || newAccessToken.empty()
                || newRefreshToken.empty()
                || newTokenType != discordpp::AuthorizationTokenType::Bearer
                || expiresIn <= 0) {

                {
                    std::lock_guard<std::mutex> lock(authMutex);
                    if (authGeneration == generation) {
                        refreshInFlight = false;
                        authStatus = "error";
                    }
                }

                writeNativeDiagnostic("discord_refresh_failed");
                return;
            }

            writeNativeDiagnostic("discord_refreshed_scopes:" + scopes);

            const auto now = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::system_clock::now().time_since_epoch()
            ).count();

            const jlong expiresAt = static_cast<jlong>(
                now + static_cast<int64_t>(expiresIn) * 1000
            );

            if (!isAuthGenerationCurrent(generation)) return;

            if (!saveTokensToJavaIfCurrent(generation,
                    newAccessToken,
                    newRefreshToken,
                    "Bearer",
                    expiresAt)) {

                {
                    std::lock_guard<std::mutex> lock(authMutex);
                    if (authGeneration == generation) {
                        refreshInFlight = false;
                        authStatus = "error";
                    }
                }

                writeNativeDiagnostic("discord_refresh_persistence_failed");
                return;
            }

            {
                std::lock_guard<std::mutex> lock(authMutex);
                if (authGeneration != generation) return;
                refreshInFlight = false;
            }

            writeNativeDiagnostic("discord_refresh_tokens_saved");
            connectWithAccessToken(newAccessToken, generation);
        }
    );
}

static void beginDiscordAuthorization(uint64_t generation) {
    if (!isAuthGenerationCurrent(generation)) return;

    auto verifier = client->CreateAuthorizationCodeVerifier();

    {
        std::lock_guard<std::mutex> lock(authMutex);
        if (authGeneration != generation) return;

        pendingCodeVerifier = verifier.Verifier();
        discordAccountName.clear();
        authStatus = "authorizing";
    }

    discordpp::AuthorizationArgs args;
    args.SetClientId(1583555029363728489ULL);
    args.SetScopes(discordpp::Client::GetDefaultPresenceScopes());
    args.SetCodeChallenge(verifier.Challenge());

    client->Authorize(
        args,
        [generation](discordpp::ClientResult result,
                     std::string code,
                     std::string redirectUri) {

            if (!isAuthGenerationCurrent(generation)) return;

            if (!result.Successful()) {
                setAuthStatusIfCurrent(generation, "cancelled");
                writeNativeDiagnostic("discord_authorization_failed");
                return;
            }

            std::string codeVerifier;
            {
                std::lock_guard<std::mutex> lock(authMutex);
                if (authGeneration != generation) return;

                codeVerifier = pendingCodeVerifier;
                pendingCodeVerifier.clear();
                authStatus = "exchanging";
            }

            if (codeVerifier.empty()) {
                setAuthStatusIfCurrent(generation, "error");
                writeNativeDiagnostic("discord_pkce_verifier_missing");
                return;
            }

            client->GetToken(
                1583555029363728489ULL,
                code,
                codeVerifier,
                redirectUri,
                [generation](discordpp::ClientResult tokenResult,
                             std::string accessToken,
                             std::string refreshToken,
                             discordpp::AuthorizationTokenType tokenType,
                             int32_t expiresIn,
                             std::string scopes) {

                    if (!isAuthGenerationCurrent(generation)) return;

                    if (!tokenResult.Successful()
                        || accessToken.empty()
                        || refreshToken.empty()
                        || tokenType != discordpp::AuthorizationTokenType::Bearer
                        || expiresIn <= 0) {
                        setAuthStatusIfCurrent(generation, "error");
                        writeNativeDiagnostic("discord_token_exchange_failed");
                        return;
                    }

                    writeNativeDiagnostic("discord_granted_scopes:" + scopes);

                    const auto now = std::chrono::duration_cast<std::chrono::milliseconds>(
                        std::chrono::system_clock::now().time_since_epoch()
                    ).count();

                    const jlong expiresAt = static_cast<jlong>(
                        now + static_cast<int64_t>(expiresIn) * 1000
                    );

                    if (!isAuthGenerationCurrent(generation)) return;

                    if (!saveTokensToJavaIfCurrent(generation,
                            accessToken,
                            refreshToken,
                            "Bearer",
                            expiresAt)) {
                        setAuthStatusIfCurrent(generation, "error");
                        writeNativeDiagnostic("discord_token_persistence_failed");
                        return;
                    }

                    if (!isAuthGenerationCurrent(generation)) return;

                    client->UpdateToken(
                        tokenType,
                        accessToken,
                        [accessToken, generation](
                            discordpp::ClientResult updateResult) {

                            if (!isAuthGenerationCurrent(generation)) return;

                            if (!updateResult.Successful()) {
                                setAuthStatusIfCurrent(generation, "error");
                                writeNativeDiagnostic("discord_token_update_failed");
                                return;
                            }

                            if (!isAuthGenerationCurrent(generation)) return;

                            client->Connect();
                            setAuthStatusIfCurrent(generation, "connected");
                            writeNativeDiagnostic("discord_account_authenticated");

                            client->FetchCurrentUser(
                                discordpp::AuthorizationTokenType::Bearer,
                                accessToken,
                                [generation](discordpp::ClientResult userResult,
                                             uint64_t userId,
                                             std::string userName) {

                                    if (!userResult.Successful()
                                        || !isAuthGenerationCurrent(generation)) {
                                        return;
                                    }

                                    std::lock_guard<std::mutex> lock(authMutex);
                                    if (authGeneration == generation) {
                                        discordAccountName = userName;
                                    }
                                }
                            );
                        }
                    );
                }
            );
        }
    );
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

    ensureDiscordClient();

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetSupportedPlatforms(discordpp::ActivityGamePlatforms::Xbox);
    activity.SetName(game);

    std::string details = "Xbox 360";
    if (!motherboard.empty()) {
        details += " (" + motherboard + ")";
    }
    activity.SetDetails(details);

    std::string state;
    if (!gamertag.empty()) state = "Profile: " + gamertag;

    if (gamerscore > 0) {
        if (!state.empty()) state += " | ";
        state += "GS: " + std::to_string(gamerscore);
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

    {
        std::lock_guard<std::mutex> lock(presenceMutex);

        currentPresenceTitleId = validId ? id : "";
        currentPresenceActivity =
            std::make_unique<discordpp::Activity>(activity);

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
    }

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
Java_com_takeda_xbox360presence_DiscordBridge_updatePresenceLargeImage(
    JNIEnv* env, jclass, jstring titleIdValue, jstring imageUrlValue
) {
    if (!titleIdValue || !imageUrlValue) return;

    const char* rawId = env->GetStringUTFChars(titleIdValue, nullptr);
    const char* rawUrl = env->GetStringUTFChars(imageUrlValue, nullptr);

    if (!rawId || !rawUrl) {
        if (rawId) env->ReleaseStringUTFChars(titleIdValue, rawId);
        if (rawUrl) env->ReleaseStringUTFChars(imageUrlValue, rawUrl);
        return;
    }

    std::string id(rawId);
    std::string imageUrl(rawUrl);

    env->ReleaseStringUTFChars(titleIdValue, rawId);
    env->ReleaseStringUTFChars(imageUrlValue, rawUrl);

    if (id.size() >= 2 && id.substr(0, 2) == "0x") {
        id = id.substr(2);
    } else if (id.size() >= 2 && id.substr(0, 2) == "0X") {
        id = id.substr(2);
    }

    for (char& c : id) {
        c = static_cast<char>(
            std::toupper(static_cast<unsigned char>(c))
        );
    }

    bool validId = id.size() == 8;
    for (char c : id) {
        if (!std::isxdigit(static_cast<unsigned char>(c))) {
            validId = false;
            break;
        }
    }

    bool validUrl =
        imageUrl.size() >= 8 &&
        imageUrl.size() <= 300 &&
        (imageUrl.rfind("https://", 0) == 0 ||
         imageUrl.rfind("http://", 0) == 0);

    if (!validId || !validUrl) {
        LOGE("Atualizacao de capa rejeitada: dados invalidos.");
        return;
    }

    std::lock_guard<std::mutex> lock(presenceMutex);

    if (!client ||
        !currentPresenceActivity ||
        currentPresenceTitleId != id) {
        LOGI("Capa ignorada: Title ID nao corresponde ao jogo atual.");
        return;
    }

    discordpp::Activity updated(*currentPresenceActivity);
    auto assets = updated.Assets();

    if (!assets) {
        LOGE("Atividade atual nao possui assets.");
        return;
    }

    assets->SetLargeImage(std::optional<std::string>{imageUrl});
    updated.SetAssets(assets);

    currentPresenceActivity =
        std::make_unique<discordpp::Activity>(updated);

    client->UpdateRichPresence(
        updated,
        [](discordpp::ClientResult result) {
            if (result.Successful()) {
                writeNativeDiagnostic("presence_cover_update_success");
                LOGI("Capa real atualizada na Rich Presence!");
            } else {
                writeNativeDiagnostic(
                    "presence_cover_update_failed: " + result.Error()
                );
                LOGE("Falha ao atualizar capa: %s", result.Error().c_str());
            }
        }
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
Java_com_takeda_xbox360presence_DiscordBridge_disconnectDiscordAccount(
    JNIEnv*, jclass
) {
    ensureDiscordClient();

    {
        std::lock_guard<std::mutex> lock(authMutex);

        ++authGeneration;
        authStatus = "disconnecting";
        pendingCodeVerifier.clear();
        refreshInFlight = false;
        discordAccountName.clear();
    }

    writeNativeDiagnostic("discord_logout_started");

    const bool tokensCleared = clearTokensFromJavaSynchronized();

    if (!tokensCleared) {
        {
            std::lock_guard<std::mutex> lock(authMutex);
            authStatus = "error";
        }

        writeNativeDiagnostic("discord_logout_token_clear_failed");
    }

    const auto status = client->GetStatus();

    if (status != discordpp::Client::Status::Disconnected) {
        client->Disconnect();
        writeNativeDiagnostic("discord_disconnect_requested");
    } else {
        std::lock_guard<std::mutex> lock(authMutex);

        authStatus = tokensCleared
            ? "not_connected"
            : "error";

        writeNativeDiagnostic("discord_already_disconnected");
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_restoreDiscordSession(
    JNIEnv*, jclass
) {
    ensureDiscordClient();

    {
        std::lock_guard<std::mutex> lock(authMutex);

        if (authStatus == "connected"
            || authStatus == "authorizing"
            || authStatus == "exchanging"
            || authStatus == "disconnecting") {
            return;
        }
    }

    std::string accessToken;
    std::string refreshToken;
    std::string tokenType;
    jlong expiresAt = 0;

    if (!loadTokensFromJava(
            accessToken,
            refreshToken,
            tokenType,
            expiresAt)
        || tokenType != "Bearer") {
        writeNativeDiagnostic("discord_restore_no_valid_saved_tokens");
        return;
    }

    const auto now = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::system_clock::now().time_since_epoch()
    ).count();

    writeNativeDiagnostic("discord_session_restore_started");

    if (expiresAt <= static_cast<jlong>(now + 5 * 60 * 1000)) {
        refreshDiscordSession();
        return;
    }

    const uint64_t generation = beginAuthGeneration();

    {
        std::lock_guard<std::mutex> lock(authMutex);
        if (authGeneration != generation) return;

        authStatus = "exchanging";
        discordAccountName.clear();
    }

    connectWithAccessToken(accessToken, generation);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_startDiscordAuth(
    JNIEnv*, jclass
) {
    ensureDiscordClient();

    {
        std::lock_guard<std::mutex> lock(authMutex);
        if (authStatus == "authorizing"
            || authStatus == "exchanging"
            || authStatus == "disconnecting") {
            return;
        }
    }

    const uint64_t generation = beginAuthGeneration();

    {
        std::lock_guard<std::mutex> lock(authMutex);
        if (authGeneration != generation) return;
        authStatus = "authorizing";
    }

    beginDiscordAuthorization(generation);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_getDiscordAuthStatus(
    JNIEnv* env, jclass
) {
    std::lock_guard<std::mutex> lock(authMutex);
    return env->NewStringUTF(authStatus.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_getDiscordAccountName(
    JNIEnv* env, jclass
) {
    std::lock_guard<std::mutex> lock(authMutex);
    return env->NewStringUTF(discordAccountName.c_str());
}

extern "C"
JNIEXPORT void JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_clearRichPresence(
    JNIEnv*, jclass
) {
    {
        std::lock_guard<std::mutex> lock(presenceMutex);
        currentPresenceActivity.reset();
        currentPresenceTitleId.clear();
    }

    if (client) {
        client->ClearRichPresence();
        writeNativeDiagnostic("clear_rich_presence_requested");
        LOGI("Rich Presence limpa pelo Disc Box.");
    }
}

// Retorna: nome de exibição, username, ID e URL do avatar.
extern "C"
JNIEXPORT jobjectArray JNICALL
Java_com_takeda_xbox360presence_DiscordBridge_getDiscordProfile(
    JNIEnv* env, jclass
) {
    {
        std::lock_guard<std::mutex> lock(authMutex);
        if (authStatus != "connected") return nullptr;
    }

    if (!client) return nullptr;

    auto currentUser = client->GetCurrentUserV2();
    if (!currentUser || !static_cast<bool>(*currentUser)) {
        return nullptr;
    }

    const auto& user = *currentUser;

    std::string displayName = user.DisplayName();
    std::string username = user.Username();
    std::string userId = std::to_string(user.Id());
    std::string avatarUrl = user.AvatarUrl(
        discordpp::UserHandle::AvatarType::Png,
        discordpp::UserHandle::AvatarType::Png
    );

    if (displayName.empty()) displayName = username;

    jclass stringClass = env->FindClass("java/lang/String");
    if (!stringClass) return nullptr;

    jobjectArray result = env->NewObjectArray(4, stringClass, nullptr);
    env->DeleteLocalRef(stringClass);

    if (!result) return nullptr;

    const std::string values[] = {
        displayName, username, userId, avatarUrl
    };

    for (jsize i = 0; i < 4; ++i) {
        jstring value = env->NewStringUTF(values[i].c_str());
        if (!value) {
            env->DeleteLocalRef(result);
            return nullptr;
        }

        env->SetObjectArrayElement(result, i, value);
        env->DeleteLocalRef(value);

        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            env->DeleteLocalRef(result);
            return nullptr;
        }
    }

    return result;
}
