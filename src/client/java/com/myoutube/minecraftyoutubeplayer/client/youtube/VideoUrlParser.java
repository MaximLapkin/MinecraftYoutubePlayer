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

public final class VideoUrlParser {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    private static final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .proxy(java.net.ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    // Попробуем несколько клиентов
    private static final String[][] CLIENTS = {
            // iOS клиент со своим API-ключом
            {"IOS", "20.10.38", "iPhone14,3", "Apple", "com.google.ios.youtube/20.10.38 (iPhone; CPU iPhone OS 18_0 like Mac OS X)", "AIzaSyB-63vPrdThhDuerbVv2bJYKKN7a2Fm1iM"},
            // Android клиент (ключ веб-версии — работает)
            {"ANDROID", "20.10.38", "sdk_gphone64_x86_64", "Google", "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip", "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"}
    };

    /**
     * Главная точка входа: сначала прямой YouTube API, при сбое — Piped API.
     */
    public static String getStreamUrl(String videoUrl) throws Exception {
        LOGGER.info("[VideoURL] Получаем stream URL для: {}", videoUrl);

        // 1. Пробуем прямой YouTube API (быстрее, если работает)
        try {
            String url = getStreamUrlDirect(videoUrl);
            if (url != null && !url.isEmpty()) {
                LOGGER.info("[VideoURL] ✅ Успех через прямой YouTube API");
                return url;
            }
        } catch (Exception e) {
            LOGGER.warn("[VideoURL] Прямой API не сработал: {}", e.toString());
        }

        // 2. Fallback на Piped API (работает без Zapret)
        String videoId = PipedClient.extractVideoId(videoUrl);
        if (videoId != null) {
            try {
                LOGGER.info("[VideoURL] Пробуем Piped API для videoId={}", videoId);
                String url = PipedClient.getStreamUrl(videoId);
                LOGGER.info("[VideoURL] ✅ Успех через Piped API");
                return url;
            } catch (Exception e) {
                LOGGER.error("[VideoURL] Piped API тоже не сработал: {}", e.toString());
                throw new Exception("Не удалось получить поток ни через YouTube, ни через Piped", e);
            }
        }

        throw new Exception("Не удалось извлечь videoId из URL");
    }

    /** Старая логика прямого запроса к YouTube API */
    private static String getStreamUrlDirect(String videoUrl) throws Exception {
        String videoId = videoUrl;
        if (videoUrl.contains("watch?v=")) {
            videoId = videoUrl.substring(videoUrl.indexOf("v=") + 2);
            if (videoId.contains("&")) {
                videoId = videoId.substring(0, videoId.indexOf("&"));
            }
        }

        LOGGER.info("[VideoURL] Получаем stream URL для: {}", videoId);

        // Пробуем каждый клиент по очереди
        for (String[] clientInfo : CLIENTS) {
            String clientName = clientInfo[0];
            String clientVersion = clientInfo[1];
            String deviceModel = clientInfo[2];
            String deviceMake = clientInfo[3];
            String userAgent = clientInfo[4];

            try {
                LOGGER.info("[VideoURL] Пробуем {} клиент версии {}", clientName, clientVersion);
                String url = tryGetStream(videoId, clientName, clientVersion, deviceModel, deviceMake, userAgent, clientInfo[5]);
                if (url != null) {
                    LOGGER.info("[VideoURL] ✅ Успешно с {} клиентом", clientName);
                    return url;
                }
            } catch (Exception e) {
                LOGGER.warn("[VideoURL] {} клиент не сработал: {}", clientName, e.getMessage());
            }
        }

        throw new Exception("Все клиенты не смогли получить stream URL");
    }

    private static String tryGetStream(String videoId, String clientName, String clientVersion,
                                       String deviceModel, String deviceMake, String userAgent, String apiKey) throws Exception {

        String body = "{"
                + "\"videoId\":\"" + videoId + "\","
                + "\"contentCheckOk\":true,"
                + "\"racyCheckOk\":true,"
                + "\"context\":{"
                + "  \"client\":{"
                + "    \"clientName\":\"" + clientName + "\","
                + "    \"clientVersion\":\"" + clientVersion + "\","
                + "    \"deviceMake\":\"" + deviceMake + "\","
                + "    \"deviceModel\":\"" + deviceModel + "\","
                + "    \"userAgent\":\"" + userAgent + "\","
                + "    \"hl\":\"en\","
                + "    \"gl\":\"US\","
                + "    \"platform\":\"MOBILE\""
                + "  }"
                + "}"
                + "}";

        // Используем тот же API ключ что и в веб-версии
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://www.youtube.com/youtubei/v1/player?key=" + apiKey))
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent)
                .header("X-YouTube-Client-Name", clientName.equals("IOS") ? "5" : "3")
                .header("X-YouTube-Client-Version", clientVersion)
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            String errorBody = response.body();
            LOGGER.warn("[VideoURL] {} вернул код {}. Ответ: {}", clientName, response.statusCode(),
                    errorBody.length() > 300 ? errorBody.substring(0, 300) : errorBody);
            return null;
        }

        String responseBody = response.body();
        LOGGER.info("[VideoURL] {} вернул {} байт", clientName, responseBody.length());

        JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();

        if (root.has("playabilityStatus")) {
            JsonObject playability = root.getAsJsonObject("playabilityStatus");
            String status = playability.has("status") ? playability.get("status").getAsString() : "";
            LOGGER.info("[VideoURL] playabilityStatus: {}", status);
            if (!"OK".equals(status)) {
                String reason = playability.has("reason") ? playability.get("reason").getAsString() : "неизвестно";
                LOGGER.warn("[VideoURL] Видео недоступно: {}", reason);
                return null;
            }
        }

        JsonObject streamingData = root.getAsJsonObject("streamingData");
        if (streamingData == null) {
            LOGGER.warn("[VideoURL] streamingData отсутствует");
            return null;
        }

        // 1. Пробуем formats (прогрессивные)
        if (streamingData.has("formats")) {
            JsonArray formats = streamingData.getAsJsonArray("formats");
            LOGGER.info("[VideoURL] Найдено {} прогрессивных потоков", formats.size());

            JsonObject best = null;
            int bestHeight = 0;

            for (JsonElement el : formats) {
                JsonObject fmt = el.getAsJsonObject();
                if (!fmt.has("url")) continue;

                int height = fmt.has("height") ? fmt.get("height").getAsInt() : 0;
                String mime = fmt.has("mimeType") ? fmt.get("mimeType").getAsString() : "?";
                LOGGER.info("[VideoURL] Прогрессивный поток: {}p, mime={}", height, mime);

                if (height > bestHeight) {
                    bestHeight = height;
                    best = fmt;
                }
            }

            if (best != null) {
                String url = best.get("url").getAsString();
                LOGGER.info("[VideoURL] ✅ Выбран прогрессивный поток {}p", bestHeight);
                return url;
            }
        }

        LOGGER.warn("[VideoURL] {} вернул данные, но без подходящих потоков", clientName);
        return null;
    }
}