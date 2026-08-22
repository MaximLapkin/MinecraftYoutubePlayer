package com.myoutube.minecraftyoutubeplayer.client.youtube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.myoutube.minecraftyoutubeplayer.client.ModConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class YoutubeParser {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    public record VideoEntry(String title, String author, String url, String thumbnailUrl) { }

    private static final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .proxy(java.net.ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static final Pattern YT_INITIAL_DATA = Pattern.compile("ytInitialData\\s*=\\s*(\\{.+?});</script>");

    public static List<VideoEntry> search(String query) {
        try {
            String encodedQuery = java.net.URLEncoder.encode(query, "UTF-8");
            String regionParams = "RU".equals(ModConfig.region) ? "&hl=ru&gl=RU" : "&hl=en&gl=US";
            String url = "https://www.youtube.com/results?search_query=" + encodedQuery + regionParams;
            LOGGER.info("[YouTube] Запрос: {}", url);

            String lang = "RU".equals(ModConfig.region) ? "ru-RU,ru;q=0.9" : "en-US,en;q=0.9";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .header("Accept-Language", lang)
                    .header("Cookie", "CONSENT=YES+cb")
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new Exception("HTTP " + response.statusCode());
            }

            Matcher matcher = YT_INITIAL_DATA.matcher(response.body());
            if (!matcher.find()) {
                throw new Exception("ytInitialData not found");
            }

            JsonObject root = JsonParser.parseString(matcher.group(1)).getAsJsonObject();
            List<VideoEntry> videos = extractVideos(root);

            if (videos.isEmpty()) {
                videos = PipedClient.searchVideos(query);
            } else {
                videos = boostFavorites(videos);
            }
            return videos;
        } catch (Exception e) {
            LOGGER.warn("[YouTube] Прямой поиск не удался: {}", e.toString());
            return PipedClient.searchVideos(query);
        }
    }
    public static List<VideoEntry> loadHome() {
        return search("minecraft");
    }

    private static List<VideoEntry> boostFavorites(List<VideoEntry> videos) {
        if (ModConfig.favoriteChannels.isEmpty()) return videos;
        List<VideoEntry> loved = new ArrayList<>();
        List<VideoEntry> others = new ArrayList<>();
        for (VideoEntry v : videos) {
            if (ModConfig.favoriteChannels.contains(v.author())) {
                loved.add(v);
            } else {
                others.add(v);
            }
        }
        loved.addAll(others);
        return loved;
    }

    private static List<VideoEntry> extractVideos(JsonObject root) {
        List<VideoEntry> videos = new ArrayList<>();
        try {
            JsonObject contents = root.getAsJsonObject("contents")
                    .getAsJsonObject("twoColumnSearchResultsRenderer")
                    .getAsJsonObject("primaryContents")
                    .getAsJsonObject("sectionListRenderer")
                    .getAsJsonArray("contents").get(0).getAsJsonObject()
                    .getAsJsonObject("itemSectionRenderer");

            JsonArray results = contents.getAsJsonArray("contents");
            for (JsonElement element : results) {
                JsonObject item = element.getAsJsonObject();
                if (item.has("videoRenderer")) {
                    JsonObject video = item.getAsJsonObject("videoRenderer");
                    String videoId = video.get("videoId").getAsString();
                    String title = video.getAsJsonObject("title")
                            .getAsJsonArray("runs").get(0).getAsJsonObject()
                            .get("text").getAsString();

                    String author = "";
                    if (video.has("ownerText")) {
                        author = video.getAsJsonObject("ownerText")
                                .getAsJsonArray("runs").get(0).getAsJsonObject()
                                .get("text").getAsString();
                    }

                    String thumbnail = "";
                    if (video.has("thumbnail")) {
                        JsonArray thumbs = video.getAsJsonObject("thumbnail")
                                .getAsJsonArray("thumbnails");
                        if (thumbs.size() > 0) {
                            thumbnail = thumbs.get(thumbs.size() - 1).getAsJsonObject()
                                    .get("url").getAsString();
                        }
                    }

                    videos.add(new VideoEntry(title, author,
                            "https://www.youtube.com/watch?v=" + videoId, thumbnail));
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[YouTube] Ошибка извлечения видео: {}", e.toString());
        }
        return videos;
    }
}