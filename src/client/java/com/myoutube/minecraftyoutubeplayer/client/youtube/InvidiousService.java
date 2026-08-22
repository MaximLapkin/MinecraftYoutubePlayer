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

public final class InvidiousService {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    // Публичные Invidious инстансы (если один не работает, пробуем следующий)
    private static final String[] INSTANCES = {
            "https://vid.puffyan.us",
            "https://invidious.fdn.fr",
            "https://inv.tux.pizza"
    };

    public static String getStreamUrl(String videoUrl) throws Exception {
        // Извлекаем videoId из URL типа https://www.youtube.com/watch?v=PRp5Y543LN0
        String videoId = videoUrl;
        if (videoUrl.contains("watch?v=")) {
            videoId = videoUrl.substring(videoUrl.indexOf("v=") + 2);
            if (videoId.contains("&")) {
                videoId = videoId.substring(0, videoId.indexOf("&"));
            }
        }

        LOGGER.info("[Invidious] Получаем stream URL для videoId: {}", videoId);

        for (String instance : INSTANCES) {
            try {
                String url = instance + "/api/v1/videos/" + videoId;
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() != 200) {
                    LOGGER.warn("[Invidious] {} вернул код {}", instance, response.statusCode());
                    continue;
                }

                JsonObject video = JsonParser.parseString(response.body()).getAsJsonObject();
                JsonArray formatStreams = video.getAsJsonArray("formatStreams");

                if (formatStreams == null || formatStreams.size() == 0) {
                    LOGGER.warn("[Invidious] Нет formatStreams для {}", videoId);
                    continue;
                }

                // Берём поток с лучшим качеством до 720p
                JsonObject best = null;
                for (JsonElement element : formatStreams) {
                    JsonObject stream = element.getAsJsonObject();
                    String quality = stream.get("qualityLabel").getAsString();
                    LOGGER.info("[Invidious] Доступно качество: {}", quality);

                    if (quality.contains("720p") || quality.contains("480p") || quality.contains("360p")) {
                        if (best == null || quality.contains("720p")) {
                            best = stream;
                        }
                    }
                }

                if (best == null) {
                    best = formatStreams.get(0).getAsJsonObject();
                }

                String streamUrl = best.get("url").getAsString();
                LOGGER.info("[Invidious] Получен stream URL (длина {})", streamUrl.length());
                return streamUrl;

            } catch (Exception e) {
                LOGGER.warn("[Invidious] {} не сработал: {}", instance, e.toString());
            }
        }
        throw new Exception("Все Invidious инстансы недоступны");
    }

    public record VideoEntry(String title, String author, String url, String thumbnailUrl) { }

    private static final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public static List<VideoEntry> loadHome() {
        return search("minecraft"); // Invidious не имеет endpoint для трендов, используем популярное
    }

    public static List<VideoEntry> search(String query) {
        for (String instance : INSTANCES) {
            try {
                String url = instance + "/api/v1/search?q=" + java.net.URLEncoder.encode(query, "UTF-8") + "&type=video";
                LOGGER.info("[Invidious] Запрос: {}", url);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() != 200) {
                    LOGGER.warn("[Invidious] {} вернул код {}", instance, response.statusCode());
                    continue;
                }

                JsonArray results = JsonParser.parseString(response.body()).getAsJsonArray();
                LOGGER.info("[Invidious] {} вернул {} результатов", instance, results.size());

                List<VideoEntry> videos = new ArrayList<>();
                for (JsonElement element : results) {
                    JsonObject video = element.getAsJsonObject();
                    if (video.has("title") && video.has("author") && video.has("videoId")) {
                        String title = video.get("title").getAsString();
                        String author = video.get("author").getAsString();
                        String videoId = video.get("videoId").getAsString();
                        String videoUrl = "https://www.youtube.com/watch?v=" + videoId;
                        String thumbnail = video.has("videoThumbnails")
                                ? video.getAsJsonArray("videoThumbnails").get(0).getAsJsonObject().get("url").getAsString()
                                : "";
                        videos.add(new VideoEntry(title, author, videoUrl, thumbnail));
                    }
                }
                return videos;
            } catch (Exception e) {
                LOGGER.warn("[Invidious] {} не сработал: {}", instance, e.toString());
            }
        }
        LOGGER.error("[Invidious] Все инстансы недоступны");
        return new ArrayList<>();

    }
}