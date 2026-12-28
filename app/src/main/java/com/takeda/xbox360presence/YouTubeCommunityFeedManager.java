package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class YouTubeCommunityFeedManager {

    private static final String TAG = "DiscBoxYouTube";
    private static final String PREFS = "discbox_community_youtube";
    private static final String CACHE_KEY = "youtube_videos";
    private static final String REFRESH_KEY = "last_refresh_ms";
    private static final long REFRESH_INTERVAL = 45L * 60L * 1000L;
    private static final int MAX_VIDEOS = 160;

    private YouTubeCommunityFeedManager() {}

    private static final class Channel {
        final String name;
        final String handle;
        final String channelId;

        Channel(String name, String handle, String channelId) {
            this.name = name;
            this.handle = handle;
            this.channelId = channelId;
        }
    }

    private static final Channel[] CHANNELS = {
            new Channel("Horas Perdidas", "horasperdidas7675",
                    "UCFQhHYi6TLU_n_A9a-GaIKg"),
            new Channel("NilGames XP", "NilGamesXP",
                    "UCY2oRcEyDYr7IUTeBhlXfqw"),
            new Channel("DevIshimura", "DevIshimura",
                    "UCuyADmnrvIleIuS6KUads4Q"),
            new Channel("MrMario2011", "MrMario2011", ""),
            new Channel("Modern Vintage Gamer", "ModernVintageGamer", "")
    };

    private static final String[] GENERAL_SEARCHES = {
            "Xbox 360 gameplay review best games",
            "Xbox 360 nostalgia jogos clássicos",
            "Xbox 360 RGH JTAG desbloqueio tutorial",
            "Xbox 360 homebrew Aurora DashLaunch",
            "Xbox 360 ports emulation games",
            "Xbox 360 modding news community",
            "Xbox 360 gameplay análisis español",
            "Xbox 360 tutorials mods English",
            "Xbox 360 BadUpdate ABadAvatar softmod",
            "Xbox 360 Peer Pressure exploit",
            "Xbox 360 novo desbloqueio sem solda"
    };

    public static List<CommunityFeedManager.Article> loadCached(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        List<CommunityFeedManager.Article> result = new ArrayList<>();

        try {
            JSONArray array = new JSONArray(prefs.getString(CACHE_KEY, "[]"));

            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) {
                    CommunityFeedManager.Article article =
                            CommunityFeedManager.Article.fromJson(item);

                    if ("YOUTUBE".equals(article.sourceType)) {
                        result.add(article);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Erro ao ler cache do YouTube.", e);
        }

        return result;
    }

    public static List<CommunityFeedManager.Article> refresh(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        long lastRefresh = prefs.getLong(REFRESH_KEY, 0L);
        if (lastRefresh > 0L
                && System.currentTimeMillis() - lastRefresh < REFRESH_INTERVAL) {
            return loadCached(app);
        }

        Map<String, CommunityFeedManager.Article> videos = new LinkedHashMap<>();

        int successfulPages = 0;

        // Primeiro os três canais especiais.
        for (Channel channel : CHANNELS) {
            String page = "https://www.youtube.com/@" + channel.handle + "/videos";
            List<CommunityFeedManager.Article> found =
                    fetchPage(page, channel.name, channel.handle, true);

            if (!found.isEmpty()) successfulPages++;
            for (CommunityFeedManager.Article article : found) {
                videos.put(article.id, article);
            }
        }

        // Depois, pesquisas públicas gerais: não ficam limitadas aos canais especiais.
        for (String query : GENERAL_SEARCHES) {
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                String page = "https://www.youtube.com/results?search_query=" + encoded;

                List<CommunityFeedManager.Article> found =
                        fetchPage(page, "YouTube", query, false);

                if (!found.isEmpty()) successfulPages++;
                for (CommunityFeedManager.Article article : found) {
                    videos.put(article.id, article);
                }
            } catch (Exception e) {
                Log.w(TAG, "Falha ao preparar pesquisa: " + query, e);
            }
        }

        // Complementa os resultados novos com o cache antigo.
        for (CommunityFeedManager.Article cached : loadCached(app)) {
            if (cached.id != null && !videos.containsKey(cached.id)) {
                videos.put(cached.id, cached);
            }
        }

        List<CommunityFeedManager.Article> result =
                new ArrayList<>(videos.values());

        if (result.size() > MAX_VIDEOS) {
            result = new ArrayList<>(result.subList(0, MAX_VIDEOS));
        }

        if (successfulPages > 0) {
            saveCache(app, result);
            prefs.edit().putLong(REFRESH_KEY, System.currentTimeMillis()).apply();
        }

        Log.i(TAG, "Páginas com resultados: " + successfulPages
                + " | Vídeos disponíveis: " + result.size());

        return result;
    }

    private static List<CommunityFeedManager.Article> fetchPage(
            String address,
            String sourceName,
            String sourceId,
            boolean priorityChannel
    ) {
        List<CommunityFeedManager.Article> result = new ArrayList<>();
        HttpURLConnection connection = null;

        try {
            URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(18000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
            );
            connection.setRequestProperty(
                    "Accept-Language",
                    "pt-BR,pt;q=0.9,en;q=0.8"
            );

            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "HTTP " + status + " em " + address);
                return result;
            }

            StringBuilder html = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            connection.getInputStream(),
                            StandardCharsets.UTF_8
                    )
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    html.append(line).append('\n');
                    if (html.length() > 12_000_000) break;
                }
            }

            String decoded = decodePage(html.toString());
            Matcher marker = Pattern.compile(
                    "\"(?:compactVideoRenderer|videoRenderer)\"\\s*:\\s*\\{"
            ).matcher(decoded);

            while (marker.find() && result.size() < 30) {
                int start = marker.end() - 1;
                int end = findObjectEnd(decoded, start);

                if (end <= start) continue;

                String object = decoded.substring(start, end + 1);

                Matcher idMatch = Pattern.compile(
                        "\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\""
                ).matcher(object);

                if (!idMatch.find()) continue;

                String videoId = idMatch.group(1);
                String title = extractTitle(object);

                if (title.isEmpty()) continue;

                String extractedChannel = extractChannelName(object);
                String channel = extractedChannel.isEmpty()
                        ? sourceName
                        : extractedChannel;
                String category = classify(title);
                String description = priorityChannel
                        ? "Vídeo de " + sourceName + ", criador prioritário da comunidade DISC BOX."
                        : "Vídeo encontrado em uma pesquisa pública do YouTube: " + sourceId + ".";

                CommunityFeedManager.Article article =
                        new CommunityFeedManager.Article(
                                "youtube:" + videoId,
                                channel,
                                sourceId,
                                title,
                                "VÍDEO",
                                description,
                                category,
                                "",
                                "https://www.youtube.com/watch?v=" + videoId,
                                false,
                                "YOUTUBE",
                                channel,
                                videoId
                        );

                boolean duplicate = false;
                for (CommunityFeedManager.Article existing : result) {
                    if (existing.videoId.equals(videoId)) {
                        duplicate = true;
                        break;
                    }
                }

                if (!duplicate) result.add(article);
            }

        } catch (Exception e) {
            Log.w(TAG, "Não foi possível consultar " + address, e);
        } finally {
            if (connection != null) connection.disconnect();
        }

        return result;
    }

    private static String decodePage(String value) {
        return value
                .replace("\\x22", "\"")
                .replace("\\x7b", "{")
                .replace("\\x7d", "}")
                .replace("\\x5b", "[")
                .replace("\\x5d", "]")
                .replace("\\x3a", ":")
                .replace("\\x2c", ",")
                .replace("\\x2f", "/")
                .replace("\\x3d", "=")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    private static int findObjectEnd(String source, int start) {
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;

        for (int i = start; i < source.length(); i++) {
            char c = source.charAt(i);

            if (quoted) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    quoted = false;
                }
                continue;
            }

            if (c == '"') {
                quoted = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }

        return -1;
    }

    private static String extractChannelName(String object) {
        String[] fields = {
                "ownerText",
                "shortBylineText",
                "longBylineText"
        };

        for (String field : fields) {
            Matcher matcher = Pattern.compile(
                    "\"" + field + "\"\\s*:\\s*\\{.*?\"(?:simpleText|text)\"\\s*:\\s*(\"(?:\\\\.|[^\"\\\\])*\")",
                    Pattern.DOTALL
            ).matcher(object);

            if (!matcher.find()) continue;

            try {
                String name = new JSONObject("{\"value\":" + matcher.group(1) + "}")
                        .optString("value", "")
                        .replaceAll("\\s+", " ")
                        .trim();

                if (!name.isEmpty()) return name;
            } catch (Exception ignored) {
            }
        }

        return "";
    }

    private static String extractTitle(String object) {
        Matcher matcher = Pattern.compile(
                "\"title\"\\s*:\\s*\\{.*?\"(?:simpleText|text)\"\\s*:\\s*(\"(?:\\\\.|[^\"\\\\])*\")",
                Pattern.DOTALL
        ).matcher(object);

        if (!matcher.find()) return "";

        try {
            return new JSONObject("{\"value\":" + matcher.group(1) + "}")
                    .optString("value", "")
                    .replaceAll("\\s+", " ")
                    .trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String classify(String title) {
        String value = title.toLowerCase(java.util.Locale.ROOT);

        if (containsAny(value, "rgh", "jtag", "desbloque", " desbloquear",
                "godstix", "exploit", "nand")) {
            return "DESBLOQUEIO";
        }

        if (containsAny(value, "port ", "ports", "port para", "chega ao xbox",
                "versão xbox 360")) {
            return "PORTS";
        }

        if (containsAny(value, "tutorial", "como ", "aprenda", "guia ",
                "resolver", "configurar", "passo a passo")) {
            return "TUTORIAIS";
        }

        if (containsAny(value, "homebrew", "dashboard", "plugin",
                "aplicativo", "ferramenta", "emulador")) {
            return "HOMEBREW";
        }

        return "NEWS";
    }

    private static boolean containsAny(String text, String... terms) {
        for (String term : terms) {
            if (text.contains(term)) return true;
        }
        return false;
    }

    private static void saveCache(
            Context context,
            List<CommunityFeedManager.Article> articles
    ) {
        try {
            JSONArray array = new JSONArray();

            for (CommunityFeedManager.Article article : articles) {
                array.put(article.toJson());
            }

            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(CACHE_KEY, array.toString())
                    .apply();

        } catch (Exception e) {
            Log.e(TAG, "Erro ao salvar cache do YouTube.", e);
        }
    }
}
