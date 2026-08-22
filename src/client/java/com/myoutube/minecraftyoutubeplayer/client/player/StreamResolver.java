package com.myoutube.minecraftyoutubeplayer.client.player;

import com.myoutube.minecraftyoutubeplayer.client.youtube.VideoUrlParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StreamResolver {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    public static String resolve(String videoUrl) throws Exception {
        LOGGER.info("[Player] Resolving stream for: {}", videoUrl);
        String url = VideoUrlParser.getStreamUrl(videoUrl);
        LOGGER.info("[Player] Получен stream URL (длина {})", url.length());
        return url;
    }
}