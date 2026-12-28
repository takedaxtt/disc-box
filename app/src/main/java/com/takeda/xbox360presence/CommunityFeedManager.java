package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CommunityFeedManager {

    private static final String PREFS = "discbox_community";
    private static final String CACHE_KEY = "github_releases";
    private static final String LAST_REFRESH_KEY = "last_refresh_ms";
    private static final long REFRESH_INTERVAL_MS = 15 * 60 * 1000L;
    private static final int MAX_ARTICLES = 60;

    private CommunityFeedManager() {}

    public static final class Article {
        public final String id;
        public final String project;
        public final String repository;
        public final String title;
        public final String version;
        public final String description;
        public final String category;
        public final String publishedAt;
        public final String url;
        public final boolean prerelease;
        public final String imageUrl;
        public final String sourceType;
        public final String channelName;
        public final String videoId;

        Article(
                String id,
                String project,
                String repository,
                String title,
                String version,
                String description,
                String category,
                String publishedAt,
                String url,
                boolean prerelease
        ) {
            this(
                    id, project, repository, title, version, description,
                    category, publishedAt, url, prerelease, "GITHUB", "", ""
            );
        }

        Article(
                String id,
                String project,
                String repository,
                String title,
                String version,
                String description,
                String category,
                String publishedAt,
                String url,
                boolean prerelease,
                String sourceType,
                String channelName,
                String videoId
        ) {
            this.id = id;
            this.project = project;
            this.repository = repository;
            this.title = title;
            this.version = version;
            this.description = description;
            this.category = category;
            this.publishedAt = publishedAt;
            this.url = url;
            this.prerelease = prerelease;
            this.sourceType = sourceType == null ? "GITHUB" : sourceType;
            this.channelName = channelName == null ? "" : channelName;
            this.videoId = videoId == null ? "" : videoId;

            if ("YOUTUBE".equals(this.sourceType) && !this.videoId.isEmpty()) {
                this.imageUrl = "https://i.ytimg.com/vi/" + this.videoId + "/hqdefault.jpg";
            } else {
                this.imageUrl = repository == null || repository.trim().isEmpty()
                        ? ""
                        : "https://opengraph.githubassets.com/1/" + repository;
            }
        }

        JSONObject toJson() throws Exception {
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("project", project);
            json.put("repository", repository);
            json.put("title", title);
            json.put("version", version);
            json.put("description", description);
            json.put("category", category);
            json.put("publishedAt", publishedAt);
            json.put("url", url);
            json.put("prerelease", prerelease);
            json.put("imageUrl", imageUrl);
            json.put("sourceType", sourceType);
            json.put("channelName", channelName);
            json.put("videoId", videoId);
            return json;
        }

        static Article fromJson(JSONObject json) {
            return new Article(
                    json.optString("id"),
                    json.optString("project"),
                    json.optString("repository"),
                    json.optString("title"),
                    json.optString("version"),
                    json.optString("description"),
                    json.optString("category"),
                    json.optString("publishedAt"),
                    json.optString("url"),
                    json.optBoolean("prerelease"),
                    json.optString("sourceType", "GITHUB"),
                    json.optString("channelName", ""),
                    json.optString("videoId", "")
            );
        }
    }

    private static final class Source {
        final String repository;
        final String project;
        final String category;

        Source(String repository, String project, String category) {
            this.repository = repository;
            this.project = project;
            this.category = category;
        }
    }

    private static final Source[] SOURCES = {
            new Source("JustGillin/omni360", "Omni360", "HOMEBREW"),
            new Source("ExtraordinaryBen/lumen", "Lumen", "HOMEBREW"),
            new Source("ErickaguirreD/LaikaLaunch", "LAIKA Launch", "DESBLOQUEIO"),
            new Source("Digiex/Silverdash360", "Silverdash360", "HOMEBREW"),
            new Source("ulrikadam/XenonOS", "XenonOS", "HOMEBREW"),
            new Source("Scrazeloppe/xbox360-blue-archive-64", "Blue Archive 64", "PORTS"),
            new Source("Digiex/Xbox360ADK", "Xbox360ADK", "TUTORIAIS"),
            new Source("omar512876/Tether360", "Tether360", "DESBLOQUEIO")
    };

    private static void loadWololoRss(Map<String, Article> merged) {
        loadRss(merged, "https://wololo.net/feed/", "Wololo", "Wololo.net");
        loadRss(merged,
                "https://gbatemp.net/forums/gbatemp-scene-news.101/index.rss",
                "GBAtemp", "GBAtemp");
    }

    private static void loadRss(Map<String, Article> merged,
            String feedUrl, String project, String channel) {
        try {
            java.net.HttpURLConnection connection =
                    (java.net.HttpURLConnection) new java.net.URL(
                            feedUrl).openConnection();
            connection.setRequestProperty("User-Agent", "DiscBox/1.1");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);

            String xml;
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(
                            connection.getInputStream(),
                            java.nio.charset.StandardCharsets.UTF_8))) {
                StringBuilder builder = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    builder.append(line).append('\n');
                }
                xml = builder.toString();
            }

            java.util.regex.Matcher items = java.util.regex.Pattern
                    .compile("<item>([\\s\\S]*?)</item>")
                    .matcher(xml);
            int added = 0;
            while (items.find() && added < 20) {
                String item = items.group(1);
                String title = rssTag(item, "title");
                String link = rssTag(item, "link");
                String date = rssTag(item, "pubDate");
                String lower = title.toLowerCase(java.util.Locale.ROOT);
                if (!lower.contains("xbox")) continue;
                String iso = "";
                try {
                    java.util.Date parsed = new java.text.SimpleDateFormat(
                            "EEE, dd MMM yyyy HH:mm:ss Z",
                            java.util.Locale.US).parse(date);
                    iso = new java.text.SimpleDateFormat(
                            "yyyy-MM-dd'T'HH:mm:ss'Z'",
                            java.util.Locale.US).format(parsed);
                } catch (Exception ignored) {}
                Article article = new Article(
                        project + "-" + link.hashCode(),
                        project,
                        "",
                        title,
                        "",
                        "",
                        "NEWS",
                        iso,
                        link,
                        false,
                        "RSS",
                        channel,
                        "");
                merged.put(article.id, article);
                added++;
            }
        } catch (Exception ignored) {}
    }

    private static String rssTag(String item, String tag) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("<" + tag + ">(?:<!\\[CDATA\\[)?([\\s\\S]*?)(?:\\]\\]>)?</" + tag + ">")
                .matcher(item);
        return matcher.find()
                ? android.text.Html.fromHtml(matcher.group(1).trim(),
                        android.text.Html.FROM_HTML_MODE_LEGACY)
                        .toString().trim()
                : "";
    }

    public static List<Article> loadCached(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        String content = prefs.getString(CACHE_KEY, "[]");
        List<Article> articles = new ArrayList<>();

        try {
            JSONArray array = new JSONArray(content);

            for (int i = 0; i < array.length(); i++) {
                JSONObject json = array.optJSONObject(i);

                if (json != null) {
                    articles.add(Article.fromJson(json));
                }
            }
        } catch (Exception e) {
            android.util.Log.e("DiscBoxCommunity", "Erro ao ler cache", e);
        }

        sortArticles(articles);
        return articles;
    }

    public static List<Article> refresh(Context context) {
        Context appContext = context.getApplicationContext();

        SharedPreferences preferences = appContext.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
        );

        long lastRefresh = preferences.getLong(LAST_REFRESH_KEY, 0L);
        long now = System.currentTimeMillis();

        if (lastRefresh > 0L && now - lastRefresh < REFRESH_INTERVAL_MS) {
            android.util.Log.i(
                    "DiscBoxCommunity",
                    "Atualização adiada: cache dentro do intervalo de 15 minutos."
            );
            return loadCached(appContext);
        }

        Map<String, Article> merged = new LinkedHashMap<>();

        for (Article article : loadCached(appContext)) {
            merged.put(article.id, article);
        }

        loadWololoRss(merged);

        int successfulSources = 0;

        for (Source source : SOURCES) {
            HttpURLConnection connection = null;

            try {
                URL endpoint = new URL(
                        "https://api.github.com/repos/"
                                + source.repository
                                + "/releases?per_page=3"
                );

                connection = (HttpURLConnection) endpoint.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty(
                        "Accept",
                        "application/vnd.github+json"
                );
                connection.setRequestProperty(
                        "User-Agent",
                        "DISC-BOX-Community"
                );
                connection.setRequestProperty(
                        "X-GitHub-Api-Version",
                        "2022-11-28"
                );

                int responseCode = connection.getResponseCode();

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    android.util.Log.w(
                            "DiscBoxCommunity",
                            source.repository + " HTTP " + responseCode
                    );
                    continue;
                }

                StringBuilder response = new StringBuilder();

                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                connection.getInputStream(),
                                StandardCharsets.UTF_8
                        )
                )) {
                    String line;

                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                }

                JSONArray releases = new JSONArray(response.toString());
                successfulSources++;

                for (int i = 0; i < releases.length(); i++) {
                    JSONObject release = releases.optJSONObject(i);

                    if (release == null || release.optBoolean("draft")) {
                        continue;
                    }

                    String version = release.optString("tag_name", "");
                    String published = release.optString("published_at", "");

                    if (version.isEmpty() || published.isEmpty()) {
                        continue;
                    }

                    String id = source.repository + "#" + version;
                    String title = source.project + " recebe atualização " + version;

                    String description = release.optString("body", "");

                    if (description.trim().isEmpty()) {
                        description = "Confira as novidades desta versão na publicação oficial.";
                    }

                    if (description.length() > 1200) {
                        description = description.substring(0, 1200) + "...";
                    }

                    Article article = new Article(
                            id,
                            source.project,
                            source.repository,
                            title,
                            version,
                            description,
                            source.category,
                            published,
                            release.optString("html_url", ""),
                            release.optBoolean("prerelease")
                    );

                    merged.put(id, article);
                }

            } catch (Exception e) {
                android.util.Log.e(
                        "DiscBoxCommunity",
                        "Falha ao consultar " + source.repository,
                        e
                );
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }

        List<Article> result = new ArrayList<>(merged.values());
        sortArticles(result);

        if (result.size() > MAX_ARTICLES) {
            result = new ArrayList<>(
                    result.subList(0, MAX_ARTICLES)
            );
        }

        if (successfulSources > 0) {
            saveCache(appContext, result);
            preferences.edit()
                    .putLong(LAST_REFRESH_KEY, System.currentTimeMillis())
                    .apply();
        }

        android.util.Log.i(
                "DiscBoxCommunity",
                "Fontes consultadas: " + successfulSources
                        + "/" + SOURCES.length
                        + " | Publicações: " + result.size()
        );

        return result;
    }

    private static void sortArticles(List<Article> articles) {
        Collections.sort(articles, new Comparator<Article>() {
            @Override
            public int compare(Article first, Article second) {
                return second.publishedAt.compareTo(first.publishedAt);
            }
        });
    }

    private static void saveCache(
            Context context,
            List<Article> articles
    ) {
        try {
            JSONArray array = new JSONArray();

            for (Article article : articles) {
                array.put(article.toJson());
            }

            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(CACHE_KEY, array.toString())
                    .apply();

        } catch (Exception e) {
            android.util.Log.e(
                    "DiscBoxCommunity",
                    "Erro ao salvar cache",
                    e
            );
        }
    }
}
