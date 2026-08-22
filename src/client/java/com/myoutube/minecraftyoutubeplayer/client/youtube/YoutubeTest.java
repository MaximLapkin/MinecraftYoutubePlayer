package com.myoutube.minecraftyoutubeplayer.client.youtube;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

public class YoutubeTest {
    public static void test() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .proxy(java.net.ProxySelector.getDefault())
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://www.youtube.com/results?search_query=minecraft"))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Cookie", "CONSENT=YES+cb; SOCS=CAISHAgDEhJnd3NfMjAyMzA4MTAtMF9SQzQaAmVuIAEaBgiA_LyuBg")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            String body = response.body();

            // Ищем ytInitialData
            int idx = body.indexOf("ytInitialData");
            String result = "URL: " + response.uri() + "\n";
            result += "Code: " + response.statusCode() + "\n";
            result += "Body length: " + body.length() + "\n";
            result += "ytInitialData found at index: " + idx + "\n";

            if (idx >= 0) {
                // Показываем 500 символов после ytInitialData
                int start = Math.min(idx, body.length());
                int end = Math.min(idx + 500, body.length());
                result += "Context: " + body.substring(start, end);
            } else {
                // Ищем другие варианты
                result += "var ytInitialData found: " + (body.indexOf("var ytInitialData") >= 0) + "\n";
                result += "window[\"ytInitialData\"] found: " + (body.indexOf("window[\"ytInitialData\"]") >= 0) + "\n";
            }

            Files.writeString(Path.of("youtube_response.txt"), result);
            System.out.println("Результат записан в youtube_response.txt");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}