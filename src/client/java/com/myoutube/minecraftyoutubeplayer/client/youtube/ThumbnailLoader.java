package com.myoutube.minecraftyoutubeplayer.client.youtube;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class ThumbnailLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    static {
        ImageIO.scanForPlugins();
        LOGGER.info("[Thumbnail] TwelveMonkeys ImageIO plugins загружены");
    }

    private static final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .proxy(java.net.ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static final Map<String, Identifier> cache = new ConcurrentHashMap<>();
    private static final Set<String> loadingUrls = ConcurrentHashMap.newKeySet();
    private static int counter = 0;

    public static CompletableFuture<Identifier> loadAsync(String url) {
        if (cache.containsKey(url)) {
            return CompletableFuture.completedFuture(cache.get(url));
        }

        if (!loadingUrls.add(url)) {
            return CompletableFuture.completedFuture(null);
        }

        LOGGER.info("[Thumbnail] Начинаем загрузку: {}", url);

        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());

                if (response.statusCode() != 200) {
                    LOGGER.error("[Thumbnail] Код {} для {}", response.statusCode(), url);
                    loadingUrls.remove(url);
                    return null;
                }

                byte[] imageBytes = response.body();

                if (imageBytes.length == 0) {
                    LOGGER.warn("[Thumbnail] Пустой ответ для {}", url);
                    loadingUrls.remove(url);
                    return null;
                }

                BufferedImage bufferedImage;
                try (ByteArrayInputStream bais = new ByteArrayInputStream(imageBytes)) {
                    bufferedImage = ImageIO.read(bais);
                }

                if (bufferedImage == null) {
                    LOGGER.warn("[Thumbnail] ImageIO не смог распарсить {} байтов для {}", imageBytes.length, url);
                    loadingUrls.remove(url);
                    return null;
                }

                // ===== ВОТ ЗДЕСЬ УМЕНЬШАЕМ ДО 160x90 =====
                BufferedImage scaled = new BufferedImage(160, 90, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = scaled.createGraphics();
                g.drawImage(bufferedImage, 0, 0, 160, 90, null);
                g.dispose();
                bufferedImage = scaled;
                // ==========================================

                int width = bufferedImage.getWidth();
                int height = bufferedImage.getHeight();

                NativeImage nativeImage = new NativeImage(NativeImage.Format.RGBA, width, height, false);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int argb = bufferedImage.getRGB(x, y);
                        int a = (argb >> 24) & 0xFF;
                        int r = (argb >> 16) & 0xFF;
                        int gg = (argb >> 8) & 0xFF;
                        int b = argb & 0xFF;
                        int abgr = (a << 24) | (b << 16) | (gg << 8) | r;
                        nativeImage.setPixelABGR(x, y, abgr);
                    }
                }

                Identifier location = Identifier.fromNamespaceAndPath(
                        "minecraftyoutubeplayer", "thumb_" + (counter++));

                Minecraft.getInstance().execute(() -> {
                    try {
                        DynamicTexture texture = new DynamicTexture(() -> "thumb_" + counter, nativeImage);
                        Minecraft.getInstance().getTextureManager().register(location, texture);
                        cache.put(url, location);
                        LOGGER.info("[Thumbnail] Успешно загружено: {} ({}x{})", url, width, height);
                    } catch (Exception e) {
                        LOGGER.error("[Thumbnail] Ошибка регистрации текстуры: {}", e.toString(), e);
                    }
                });

                return location;
            } catch (Exception e) {
                LOGGER.warn("[Thumbnail] Ошибка загрузки {}: {}", url, e.getClass().getSimpleName() + ": " + e.getMessage());
                loadingUrls.remove(url);
                return null;
            }
        });
    }

    public static Identifier get(String url) {
        return cache.get(url);
    }

    public static boolean isLoading(String url) {
        return loadingUrls.contains(url);
    }
}