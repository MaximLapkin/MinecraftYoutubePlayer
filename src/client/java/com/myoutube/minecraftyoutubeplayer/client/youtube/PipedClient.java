package com.myoutube.minecraftyoutubeplayer.client.youtube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class PipedClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    private static final List<String> INSTANCES = List.of(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.in.projectsegfau.lt",
            "https://pipedapi.leptons.xyz",
            "https://api.piped.projectsegfau.lt",
            "https://pipedapi.drgns.space",
            "https://pipedapi.colinslegacy.com",
            "https://pipedapi-libre.kavin.rocks"
    );

    private static final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public static String getStreamUrl(String videoId) throws Exception {
        Exception lastError = null;
        for (String instance : INSTANCES) {
            try {
                String url = instance + "/streams/" + videoId;
                LOGGER.info("[Piped] Пробуем инстанс: {}", instance);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0")
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    LOGGER.warn("[Piped] {} вернул код {}", instance, response.statusCode());
                    continue;
                }

                JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
                if (root.has("error")) {
                    LOGGER.warn("[Piped] Ошибка: {}", root.get("error").getAsString());
                    continue;
                }

                if (root.has("videoStreams")) {
                    JsonArray streams = root.getAsJsonArray("videoStreams");
                    String bestUrl = null;
                    int bestHeight = 0;

                    for (JsonElement el : streams) {
                        JsonObject s = el.getAsJsonObject();
                        boolean videoOnly = s.has("videoOnly") && s.get("videoOnly").getAsBoolean();
                        if (videoOnly) continue;

                        int height = s.has("height") ? s.get("height").getAsInt() : 0;
                        String streamUrl = s.has("url") ? s.get("url").getAsString() : null;
                        if (streamUrl == null || streamUrl.isEmpty()) continue;

                        if (height <= 720 && height > bestHeight) {
                            bestHeight = height;
                            bestUrl = streamUrl;
                        }
                    }

                    if (bestUrl != null) {
                        LOGGER.info("[Piped] ✅ Найден прогрессивный поток {}p через {}", bestHeight, instance);
                        return bestUrl;
                    }
                }

                LOGGER.warn("[Piped] {} не вернул подходящих потоков", instance);
            } catch (Exception e) {
                LOGGER.warn("[Piped] {} недоступен: {}", instance, e.toString());
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new Exception("Все Piped инстансы недоступны");
    }

    public static List<YoutubeParser.VideoEntry> searchVideos(String query) {
        List<YoutubeParser.VideoEntry> results = new ArrayList<>();
        for (String instance : INSTANCES) {
            try {
                String encodedQuery = java.net.URLEncoder.encode(query, "UTF-8");
                String url = instance + "/search?q=" + encodedQuery + "&filter=videos";
                LOGGER.info("[Piped] Поиск: {}", url);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0")
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    LOGGER.warn("[Piped] {} вернул код {}", instance, response.statusCode());
                    continue;
                }

                JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
                if (!root.has("items")) continue;

                JsonArray items = root.getAsJsonArray("items");
                for (JsonElement el : items) {
                    JsonObject item = el.getAsJsonObject();
                    if (!item.has("url")) continue;

                    String videoUrlPath = item.get("url").getAsString();
                    String videoId = extractVideoId("https://youtube.com" + videoUrlPath);
                    if (videoId == null) continue;

                    String title = item.has("title") ? item.get("title").getAsString() : "";
                    String author = item.has("uploaderName") ? item.get("uploaderName").getAsString() : "";
                    String thumb = item.has("thumbnail") ? item.get("thumbnail").getAsString() : "";

                    results.add(new YoutubeParser.VideoEntry(title, author,
                            "https://www.youtube.com/watch?v=" + videoId, thumb));
                }

                if (!results.isEmpty()) {
                    LOGGER.info("[Piped] ✅ Поиск успешен через {}: {} видео", instance, results.size());
                    return results;
                }
            } catch (Exception e) {
                LOGGER.warn("[Piped] Поиск через {} не удался: {}", instance, e.toString());
            }
        }
        return results;
    }

    public static String extractVideoId(String youtubeUrl) {
        if (youtubeUrl == null) return null;
        if (youtubeUrl.contains("googlevideo.com") || youtubeUrl.contains("videoplayback")) {
            return null;
        }
        try {
            int vIdx = youtubeUrl.indexOf("v=");
            if (vIdx >= 0) {
                String id = youtubeUrl.substring(vIdx + 2);
                int amp = id.indexOf('&');
                if (amp > 0) id = id.substring(0, amp);
                return id;
            }
            if (youtubeUrl.contains("youtu.be/")) {
                return youtubeUrl.substring(youtubeUrl.indexOf("youtu.be/") + 9);
            }
        } catch (Exception ignored) { }
        return null;
    }
}