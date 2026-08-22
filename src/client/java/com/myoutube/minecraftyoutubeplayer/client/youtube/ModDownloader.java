package com.myoutube.minecraftyoutubeplayer.client.youtube;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public class ModDownloader extends Downloader {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .proxy(java.net.ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        LOGGER.info("[YouTube] Запрос: {} {}", request.httpMethod(), request.url());

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(request.url()))
                .timeout(Duration.ofSeconds(20));

        boolean hasUserAgent = false;
        for (Map.Entry<String, List<String>> entry : request.headers().entrySet()) {
            for (String value : entry.getValue()) {
                try {
                    builder.header(entry.getKey(), value);
                } catch (IllegalArgumentException ignored) { }
                if (entry.getKey().equalsIgnoreCase("User-Agent")) hasUserAgent = true;
            }
        }
        if (!hasUserAgent) {
            builder.header("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
        }

        // Обход consent-страницы
        builder.header("Cookie", "CONSENT=YES+cb; SOCS=CAISHAgDEhJnd3NfMjAyMzA4MTAtMF9SQzQaAmVuIAEaBgiA_LyuBg");
        builder.header("Accept-Language", "en-US,en;q=0.9");

        byte[] data = request.dataToSend();
        if (data != null) {
            builder.method(request.httpMethod(), HttpRequest.BodyPublishers.ofByteArray(data));
        } else {
            builder.method(request.httpMethod(), HttpRequest.BodyPublishers.noBody());
        }

        try {
            HttpResponse<byte[]> response =
                    client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            String body = response.body() == null
                    ? "" : new String(response.body(), StandardCharsets.UTF_8);

            // Диагностика
            LOGGER.info("[YouTube] Ответ (код {}): размер {} байт", response.statusCode(), body.length());
            if (!body.isEmpty()) {
                String preview = body.length() > 800 ? body.substring(0, 800) : body;
                LOGGER.info("[YouTube] Превью ответа: {}", preview);
            }

            return new Response(response.statusCode(), "", response.headers().map(),
                    body, response.uri().toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Request interrupted", e);
        }
    }
}