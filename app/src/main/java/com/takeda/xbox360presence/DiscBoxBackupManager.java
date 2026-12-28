package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipInputStream;

/**
 * Identidade e gerenciamento de backups do Disc Box.
 */
public final class DiscBoxBackupManager {

    private static final String IDENTITY_PREFS = "discbox_identity";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final int BACKUP_VERSION = 1;

    private DiscBoxBackupManager() {
    }

    public static synchronized String getOrCreateId(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context não pode ser nulo.");
        }

        Context app = context.getApplicationContext();

        SharedPreferences prefs = app.getSharedPreferences(
                IDENTITY_PREFS,
                Context.MODE_PRIVATE
        );

        String existingId = prefs.getString(KEY_DEVICE_ID, "");

        if (existingId != null && !existingId.trim().isEmpty()) {
            return existingId;
        }

        String newId = "DBX-" + UUID.randomUUID()
                .toString()
                .toUpperCase(Locale.US);

        boolean saved = prefs.edit()
                .putString(KEY_DEVICE_ID, newId)
                .commit();

        if (!saved) {
            throw new IllegalStateException(
                    "Não foi possível salvar o Disc Box ID."
            );
        }

        return newId;
    }

    /**
     * Cria um ZIP local contendo somente dados permitidos.
     * O arquivo será posteriormente copiado para o destino escolhido pelo usuário.
     */
    public static synchronized File createExportArchive(Context context)
            throws Exception {

        if (context == null) {
            throw new IllegalArgumentException("Context não pode ser nulo.");
        }

        Context app = context.getApplicationContext();

        // Atualiza as estatísticas até o instante do backup sem parar o monitor.
        PlayStatsStore.checkpoint(app, System.currentTimeMillis());

        String discBoxId = getOrCreateId(app);

        JSONObject manifest = new JSONObject();
        manifest.put("format", "DiscBoxBackup");
        manifest.put("version", BACKUP_VERSION);
        manifest.put("disc_box_id", discBoxId);
        manifest.put("created_at", new SimpleDateFormat(
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                Locale.US
        ).format(new Date()));

        JSONObject data = new JSONObject();

        addSelectedPreferences(
                app, data, "discbox_settings",
                new String[]{
                        "language",
                        "dark_theme",
                        "auto_monitor",
                        "game_notifications"
                }
        );

        addSelectedPreferences(
                app, data, "discbox_profile_state",
                new String[]{
                        "gamertag",
                        "gamerscore",
                        "available"
                }
        );

        // Nunca exporta a sessão de jogo que está em andamento.
        addAllPreferencesExcept(
                app, data, "discbox_play_stats",
                new String[]{
                        "current_title",
                        "current_name",
                        "current_since"
                }
        );

        // Histórico de conexão sem senhas ou credenciais criptografadas.
        addSelectedPreferences(
                app, data, "discbox_connections",
                new String[]{
                        "ips",
                        "ports",
                        "users",
                        "ftp_ports",
                        "ftp_users"
                }
        );

        File directory = new File(app.getCacheDir(), "discbox_backups");

        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException(
                    "Não foi possível criar a pasta temporária do backup."
            );
        }

        String timestamp = new SimpleDateFormat(
                "yyyyMMdd-HHmmss-SSS",
                Locale.US
        ).format(new Date());

        File archive = new File(
                directory,
                "DiscBox-Backup-" + timestamp + ".zip"
        );

        byte[] jsonBytes = data.toString(2)
                .getBytes(StandardCharsets.UTF_8);

        manifest.put("data_sha256", sha256(jsonBytes));

        byte[] manifestBytes = manifest.toString(2)
                .getBytes(StandardCharsets.UTF_8);

        try (ZipOutputStream zip = new ZipOutputStream(
                new FileOutputStream(archive))) {

            writeZipEntry(zip, "manifest.json", manifestBytes);

            writeZipEntry(zip, "data.json", jsonBytes);
        } catch (Exception e) {
            if (archive.exists()) {
                archive.delete();
            }
            throw e;
        }

        if (!archive.isFile() || archive.length() == 0L) {
            throw new IllegalStateException("O arquivo ZIP ficou vazio.");
        }

        return archive;
    }

    private static void addSelectedPreferences(
            Context context,
            JSONObject destination,
            String prefsName,
            String[] allowedKeys
    ) throws Exception {

        SharedPreferences prefs = context.getSharedPreferences(
                prefsName,
                Context.MODE_PRIVATE
        );

        Map<String, ?> values = prefs.getAll();
        JSONObject result = new JSONObject();

        for (String key : allowedKeys) {
            if (values.containsKey(key)) {
                putTypedValue(result, key, values.get(key));
            }
        }

        destination.put(prefsName, result);
    }

    private static void addAllPreferencesExcept(
            Context context,
            JSONObject destination,
            String prefsName,
            String[] excludedKeys
    ) throws Exception {

        SharedPreferences prefs = context.getSharedPreferences(
                prefsName,
                Context.MODE_PRIVATE
        );

        JSONObject result = new JSONObject();

        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            boolean excluded = false;

            for (String key : excludedKeys) {
                if (key.equals(entry.getKey())) {
                    excluded = true;
                    break;
                }
            }

            if (!excluded) {
                putTypedValue(result, entry.getKey(), entry.getValue());
            }
        }

        destination.put(prefsName, result);
    }

    private static void putTypedValue(
            JSONObject destination,
            String key,
            Object value
    ) throws Exception {

        if (value instanceof Boolean) {
            destination.put(key, typed("boolean", value));
        } else if (value instanceof Integer) {
            destination.put(key, typed("int", value));
        } else if (value instanceof Long) {
            destination.put(key, typed("long", value));
        } else if (value instanceof Float) {
            destination.put(key, typed("float", value));
        } else if (value instanceof String) {
            destination.put(key, typed("string", value));
        } else if (value instanceof Set) {
            JSONArray array = new JSONArray();

            for (Object item : (Set<?>) value) {
                if (item instanceof String) {
                    array.put(item);
                }
            }

            destination.put(key, typed("string_set", array));
        }
    }

    private static JSONObject typed(String type, Object value)
            throws Exception {
        JSONObject result = new JSONObject();
        result.put("type", type);
        result.put("value", value);
        return result;
    }


    private static final int MAX_ARCHIVE_BYTES = 10 * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 5 * 1024 * 1024;

    /**
     * Lê e valida o ZIP inteiro sem modificar nenhuma preferência.
     * Retorna um objeto contendo manifest e preferences.
     */
    public static synchronized JSONObject validateArchive(InputStream input)
            throws Exception {

        if (input == null) {
            throw new IllegalArgumentException("Arquivo de backup inválido.");
        }

        byte[] archiveBytes = readBounded(input, MAX_ARCHIVE_BYTES);

        byte[] manifestBytes = null;
        byte[] dataBytes = null;
        int entryCount = 0;

        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(archiveBytes))) {

            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;

                if (entryCount > 2 || entry.isDirectory()) {
                    throw new IOException("O ZIP contém entradas inesperadas.");
                }

                String name = entry.getName();

                if ("manifest.json".equals(name)) {
                    if (manifestBytes != null) {
                        throw new IOException("Manifesto duplicado.");
                    }
                    manifestBytes = readBounded(zip, MAX_ENTRY_BYTES);

                } else if ("data.json".equals(name)) {
                    if (dataBytes != null) {
                        throw new IOException("Dados duplicados.");
                    }
                    dataBytes = readBounded(zip, MAX_ENTRY_BYTES);

                } else {
                    throw new IOException("O ZIP contém um arquivo não permitido.");
                }

                zip.closeEntry();
            }
        }

        if (entryCount != 2 || manifestBytes == null || dataBytes == null) {
            throw new IOException("O backup está incompleto.");
        }

        JSONObject manifest = new JSONObject(
                new String(manifestBytes, StandardCharsets.UTF_8)
        );

        if (!"DiscBoxBackup".equals(manifest.optString("format", ""))) {
            throw new IOException("Formato de backup desconhecido.");
        }

        if (manifest.optInt("version", -1) != BACKUP_VERSION) {
            throw new IOException("Versão de backup incompatível.");
        }

        String sourceId = manifest.optString("disc_box_id", "");
        if (!sourceId.matches("DBX-[A-Fa-f0-9-]{36}")) {
            throw new IOException("Identidade de origem inválida.");
        }

        String expectedHash = manifest.optString("data_sha256", "");
        if (!expectedHash.matches("[a-fA-F0-9]{64}")) {
            throw new IOException("Hash do backup inválido.");
        }

        String actualHash = sha256(dataBytes);

        if (!MessageDigest.isEqual(
                expectedHash.toLowerCase(Locale.US)
                        .getBytes(StandardCharsets.US_ASCII),
                actualHash.getBytes(StandardCharsets.US_ASCII))) {
            throw new IOException("A verificação SHA-256 falhou. Backup alterado ou corrompido.");
        }

        JSONObject preferences = new JSONObject(
                new String(dataBytes, StandardCharsets.UTF_8)
        );

        validatePreferences(preferences);

        JSONObject result = new JSONObject();
        result.put("manifest", manifest);
        result.put("preferences", preferences);

        return result;
    }


    private static void validatePreferences(JSONObject preferences)
            throws Exception {

        String[] groups = {
                "discbox_settings",
                "discbox_profile_state",
                "discbox_play_stats",
                "discbox_connections"
        };

        if (preferences.length() != groups.length) {
            throw new IOException("O backup contém grupos de dados inesperados.");
        }

        for (String group : groups) {
            if (!(preferences.opt(group) instanceof JSONObject)) {
                throw new IOException("Grupo ausente ou inválido: " + group);
            }
        }

        JSONObject settings = preferences.getJSONObject("discbox_settings");
        validateAllowedKeys(settings,
                "language", "dark_theme", "auto_monitor",
                "game_notifications");

        if (settings.has("language")) {
            String language = requireString(settings, "language");
            if (!"pt-BR".equals(language) && !"en".equals(language)) {
                throw new IOException("Idioma inválido no backup.");
            }
        }

        validateBoolean(settings, "dark_theme");
        validateBoolean(settings, "auto_monitor");
        validateBoolean(settings, "game_notifications");

        // Nunca permitir que a restauração reative o monitoramento.
        if (settings.has("auto_monitor")) {
            settings.put("auto_monitor", typed("boolean", false));
        }

        JSONObject profile = preferences.getJSONObject("discbox_profile_state");
        validateAllowedKeys(profile, "gamertag", "gamerscore", "available");

        if (profile.has("gamertag")) {
            String gamertag = requireString(profile, "gamertag");
            if (gamertag.length() > 128) {
                throw new IOException("Gamertag excede o limite permitido.");
            }
        }

        if (profile.has("gamerscore")) {
            JSONObject score = profile.getJSONObject("gamerscore");
            if (!"int".equals(score.optString("type", ""))
                    || !(score.opt("value") instanceof Integer)
                    || score.getInt("value") < 0) {
                throw new IOException("Gamerscore inválido no backup.");
            }
        }

        validateBoolean(profile, "available");

        JSONObject stats = preferences.getJSONObject("discbox_play_stats");
        java.util.Iterator<String> statKeys = stats.keys();

        while (statKeys.hasNext()) {
            String key = statKeys.next();
            JSONObject item = requireTypedObject(stats, key);
            String type = item.optString("type", "");
            Object value = item.opt("value");

            if ("total_ms".equals(key)) {
                requireNonNegativeLong(type, value, key);

            } else if ("played_days".equals(key)) {
                if (!"string_set".equals(type) || !(value instanceof JSONArray)) {
                    throw new IOException("Conjunto de dias inválido.");
                }
                JSONArray days = (JSONArray) value;
                if (days.length() > 20000) {
                    throw new IOException("Quantidade excessiva de dias.");
                }
                java.util.HashSet<String> unique = new java.util.HashSet<>();
                for (int i = 0; i < days.length(); i++) {
                    Object day = days.get(i);
                    if (!(day instanceof String)
                            || !isValidDate((String) day)
                            || !unique.add((String) day)) {
                        throw new IOException("Data inválida no histórico.");
                    }
                }

            } else if (key.matches("day_ms_\\d{4}-\\d{2}-\\d{2}")) {
                if (!isValidDate(key.substring("day_ms_".length()))) {
                    throw new IOException("Data inválida na estatística.");
                }
                requireNonNegativeLong(type, value, key);

            } else if (key.matches("game_(ms|sessions|streak|last_played)_[0-9A-Fa-f]{8}")) {
                requireNonNegativeLong(type, value, key);

            } else if (key.matches("game_day_ms_[0-9A-Fa-f]{8}_\\d{4}-\\d{2}-\\d{2}")) {
                String date = key.substring(key.length() - 10);
                if (!isValidDate(date)) {
                    throw new IOException("Data inválida na estatística do jogo.");
                }
                requireNonNegativeLong(type, value, key);

            } else if (key.matches("game_name_[0-9A-Fa-f]{8}")) {
                if (!"string".equals(type) || !(value instanceof String)
                        || ((String) value).length() > 256) {
                    throw new IOException("Nome de jogo inválido.");
                }

            } else if (key.matches("game_last_day_[0-9A-Fa-f]{8}")) {
                if (!"string".equals(type) || !(value instanceof String)
                        || !isValidDate((String) value)) {
                    throw new IOException("Último dia de jogo inválido.");
                }

            } else {
                throw new IOException("Chave de estatística não permitida: " + key);
            }
        }

        JSONObject connections = preferences.getJSONObject("discbox_connections");
        validateAllowedKeys(connections,
                "ips", "ports", "users", "ftp_ports", "ftp_users");

        java.util.Iterator<String> connectionKeys = connections.keys();
        while (connectionKeys.hasNext()) {
            String key = connectionKeys.next();
            String raw = requireString(connections, key);
            JSONArray values = new JSONArray(raw);

            if (values.length() > 5) {
                throw new IOException("Histórico de conexões excede o limite.");
            }

            for (int i = 0; i < values.length(); i++) {
                Object value = values.get(i);
                if (!(value instanceof String)
                        || ((String) value).length() > 256
                        || containsControlCharacters((String) value)) {
                    throw new IOException("Valor inválido no histórico de conexões.");
                }
            }
        }
    }

    private static void validateAllowedKeys(
            JSONObject object, String... allowed
    ) throws IOException {
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            boolean found = false;
            for (String candidate : allowed) {
                if (candidate.equals(key)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new IOException("Campo não permitido no backup: " + key);
            }
        }
    }

    private static JSONObject requireTypedObject(JSONObject parent, String key)
            throws IOException {
        Object value = parent.opt(key);
        if (!(value instanceof JSONObject)) {
            throw new IOException("Valor tipado inválido: " + key);
        }
        return (JSONObject) value;
    }

    private static String requireString(JSONObject parent, String key)
            throws IOException {
        JSONObject item = requireTypedObject(parent, key);
        Object value = item.opt("value");
        if (!"string".equals(item.optString("type", ""))
                || !(value instanceof String)) {
            throw new IOException("Texto inválido: " + key);
        }
        return (String) value;
    }

    private static void validateBoolean(JSONObject parent, String key)
            throws IOException {
        if (!parent.has(key)) return;
        JSONObject item = requireTypedObject(parent, key);
        if (!"boolean".equals(item.optString("type", ""))
                || !(item.opt("value") instanceof Boolean)) {
            throw new IOException("Opção booleana inválida: " + key);
        }
    }

    private static void requireNonNegativeLong(
            String type, Object value, String key
    ) throws IOException {
        if (!"long".equals(type) || !(value instanceof Number)
                || ((Number) value).longValue() < 0) {
            throw new IOException("Estatística inválida: " + key);
        }
    }

    private static boolean isValidDate(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return false;
        }
        try {
            java.text.SimpleDateFormat format =
                    new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            java.util.Date parsed = format.parse(value);
            return parsed != null && format.format(parsed).equals(value);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean containsControlCharacters(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) return true;
        }
        return false;
    }


    /**
     * Valida novamente e restaura um backup Disc Box.
     * Nunca importa identidade, tokens, senhas ou sessão ativa.
     */
    public static synchronized void restoreArchive(
            Context context, InputStream input
    ) throws Exception {

        if (context == null || input == null) {
            throw new IllegalArgumentException(
                    "Contexto ou arquivo de backup inválido."
            );
        }

        ensureMonitorStopped();

        Context app = context.getApplicationContext();

        JSONObject validated = validateArchive(input);
        JSONObject preferences = validated.getJSONObject("preferences");

        validatePreferences(preferences);
        ensureMonitorStopped();

        restoreValidatedPreferences(app, preferences);
    }

    private static void ensureMonitorStopped() throws IOException {
        if (XboxMonitorService.isRunning()
                || XboxMonitorService.isStopping()) {
            throw new IOException(
                    "Pare o monitoramento do Xbox antes de restaurar o backup."
            );
        }
    }

    private static void restoreValidatedPreferences(
            Context context, JSONObject data
    ) throws Exception {

        ensureMonitorStopped();

        String[] names = {
                "discbox_settings",
                "discbox_profile_state",
                "discbox_connections",
                "discbox_play_stats"
        };

        Map<String, Map<String, ?>> snapshots = new HashMap<>();

        for (String name : names) {
            SharedPreferences prefs =
                    context.getSharedPreferences(name, Context.MODE_PRIVATE);

            Map<String, ?> original = prefs.getAll();
            Map<String, Object> copy = new HashMap<>();

            for (Map.Entry<String, ?> entry : original.entrySet()) {
                Object value = entry.getValue();

                if (value instanceof Set) {
                    value = new HashSet<>((Set<String>) value);
                }

                copy.put(entry.getKey(), value);
            }

            snapshots.put(name, copy);
        }

        JSONObject settings = data.getJSONObject("discbox_settings");
        JSONObject profile = data.getJSONObject("discbox_profile_state");
        JSONObject connections = data.getJSONObject("discbox_connections");
        JSONObject stats = data.getJSONObject("discbox_play_stats");

        SharedPreferences settingsPrefs =
                context.getSharedPreferences(
                        "discbox_settings", Context.MODE_PRIVATE);

        SharedPreferences profilePrefs =
                context.getSharedPreferences(
                        "discbox_profile_state", Context.MODE_PRIVATE);

        SharedPreferences connectionsPrefs =
                context.getSharedPreferences(
                        "discbox_connections", Context.MODE_PRIVATE);

        SharedPreferences statsPrefs =
                context.getSharedPreferences(
                        "discbox_play_stats", Context.MODE_PRIVATE);

        SharedPreferences.Editor settingsEditor =
                settingsPrefs.edit();

        SharedPreferences.Editor profileEditor =
                profilePrefs.edit();

        SharedPreferences.Editor connectionsEditor =
                connectionsPrefs.edit();

        SharedPreferences.Editor statsEditor =
                statsPrefs.edit().clear();

        applyGroup(settings, settingsEditor);
        applyGroup(profile, profileEditor);
        applyGroup(connections, connectionsEditor);
        applyGroup(stats, statsEditor);

        // Nunca iniciar o monitoramento automaticamente após a restauração.
        settingsEditor.putBoolean("auto_monitor", false);

        // O perfil restaurado não representa uma conexão ativa.
        profileEditor.putBoolean("connected", false);

        ensureMonitorStopped();

        try {
            if (!settingsEditor.commit()) {
                throw new IOException("Falha ao restaurar configurações.");
            }

            if (!profileEditor.commit()) {
                throw new IOException("Falha ao restaurar perfil.");
            }

            if (!connectionsEditor.commit()) {
                throw new IOException("Falha ao restaurar histórico de conexões.");
            }

            if (!statsEditor.commit()) {
                throw new IOException("Falha ao restaurar estatísticas.");
            }

        } catch (Exception failure) {
            boolean rollbackOk = true;

            for (String name : names) {
                try {
                    SharedPreferences prefs =
                            context.getSharedPreferences(
                                    name, Context.MODE_PRIVATE);

                    if (!restoreSnapshot(prefs, snapshots.get(name))) {
                        rollbackOk = false;
                    }
                } catch (Exception rollbackFailure) {
                    rollbackOk = false;
                }
            }

            if (!rollbackOk) {
                throw new IOException(
                        "A restauração falhou e houve também uma falha "
                                + "ao recuperar todos os dados anteriores.",
                        failure
                );
            }

            if (failure instanceof IOException) {
                throw (IOException) failure;
            }

            throw new IOException(
                    "A restauração falhou. Os dados anteriores foram recuperados.",
                    failure
            );
        }
    }

    private static void applyGroup(
            JSONObject group, SharedPreferences.Editor editor
    ) throws Exception {

        java.util.Iterator<String> keys = group.keys();

        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject typed = group.getJSONObject(key);
            applyTypedValue(editor, key, typed);
        }
    }

    private static void applyTypedValue(
            SharedPreferences.Editor editor,
            String key,
            JSONObject typed
    ) throws Exception {

        String type = typed.getString("type");
        Object value = typed.get("value");

        switch (type) {
            case "boolean":
                if (!(value instanceof Boolean)) {
                    throw new IOException("Valor booleano inválido: " + key);
                }
                editor.putBoolean(key, (Boolean) value);
                break;

            case "int":
                if (!(value instanceof Number)) {
                    throw new IOException("Valor inteiro inválido: " + key);
                }
                editor.putInt(key, ((Number) value).intValue());
                break;

            case "long":
                if (!(value instanceof Number)) {
                    throw new IOException("Valor longo inválido: " + key);
                }
                editor.putLong(key, ((Number) value).longValue());
                break;

            case "float":
                if (!(value instanceof Number)) {
                    throw new IOException("Valor decimal inválido: " + key);
                }
                editor.putFloat(key, ((Number) value).floatValue());
                break;

            case "string":
                if (!(value instanceof String)) {
                    throw new IOException("Texto inválido: " + key);
                }
                editor.putString(key, (String) value);
                break;

            case "string_set":
                if (!(value instanceof JSONArray)) {
                    throw new IOException("Lista inválida: " + key);
                }

                JSONArray array = (JSONArray) value;
                Set<String> values = new HashSet<>();

                for (int i = 0; i < array.length(); i++) {
                    Object item = array.get(i);

                    if (!(item instanceof String)) {
                        throw new IOException(
                                "Item inválido na lista: " + key);
                    }

                    values.add((String) item);
                }

                editor.putStringSet(key, values);
                break;

            default:
                throw new IOException("Tipo de dado não permitido: " + type);
        }
    }

    private static boolean restoreSnapshot(
            SharedPreferences prefs, Map<String, ?> snapshot
    ) {

        SharedPreferences.Editor editor = prefs.edit().clear();

        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            } else if (value instanceof Long) {
                editor.putLong(key, (Long) value);
            } else if (value instanceof Float) {
                editor.putFloat(key, (Float) value);
            } else if (value instanceof String) {
                editor.putString(key, (String) value);
            } else if (value instanceof Set) {
                editor.putStringSet(
                        key, new HashSet<>((Set<String>) value));
            } else {
                return false;
            }
        }

        return editor.commit();
    }

    private static byte[] readBounded(InputStream input, int maximum)
            throws IOException {

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int count;

        while ((count = input.read(buffer)) != -1) {
            total += count;

            if (total > maximum) {
                throw new IOException("O arquivo excede o limite permitido.");
            }

            output.write(buffer, 0, count);
        }

        return output.toByteArray();
    }

    private static String sha256(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(data);
        StringBuilder result = new StringBuilder();

        for (byte value : hash) {
            result.append(String.format(Locale.US, "%02x", value & 0xff));
        }

        return result.toString();
    }

    private static void writeZipEntry(
            ZipOutputStream zip,
            String name,
            byte[] content
    ) throws Exception {

        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
