package com.myoutube.minecraftyoutubeplayer.client.player;

import net.minecraft.client.gui.screens.Screen;

public final class PlayerSession {
    private static VideoDecoder decoder;
    private static String title = "";
    private static String youtubeUrl = "";   // оригинальный URL (youtube.com/watch?v=...)
    private static String streamUrl = "";    // разрешённый URL потока
    private static String author = "";
    private static Screen mainScreen;

    public static void start(String t, String youTubeUrl, String streamUrlResolved, String authorName, Screen main) {
        stop();
        com.myoutube.minecraftyoutubeplayer.client.gui.MiniPlayerOverlay.hide();
        title = t;
        youtubeUrl = youTubeUrl != null ? youTubeUrl : "";
        streamUrl = streamUrlResolved != null ? streamUrlResolved : "";
        author = authorName != null ? authorName : "";
        mainScreen = main;
        decoder = new VideoDecoder(streamUrl, youtubeUrl);
        decoder.start();
    }

    public static VideoDecoder decoder() { return decoder; }
    public static String title() { return title; }
    public static String youtubeUrl() { return youtubeUrl; }
    public static String streamUrl() { return streamUrl; }
    public static String author() { return author; }
    public static Screen mainScreen() { return mainScreen; }
    public static boolean active() { return decoder != null; }

    public static void stop() {
        if (decoder != null) {
            decoder.stop();
            decoder = null;
        }
        com.myoutube.minecraftyoutubeplayer.client.ModConfig.save();
    }
}