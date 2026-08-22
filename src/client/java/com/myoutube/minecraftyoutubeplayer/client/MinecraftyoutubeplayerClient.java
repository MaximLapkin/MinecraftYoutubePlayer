package com.myoutube.minecraftyoutubeplayer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.myoutube.minecraftyoutubeplayer.client.gui.YoutubeMainScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MinecraftyoutubeplayerClient implements ClientModInitializer {
    public static final String MOD_ID = "minecraftyoutubeplayer";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static KeyMapping.Category CATEGORY;
    public static KeyMapping openYoutubeKey;

    @Override
    public void onInitializeClient() {

        com.myoutube.minecraftyoutubeplayer.client.feature.GYoutube.init();
        com.myoutube.minecraftyoutubeplayer.client.ModConfig.load();
        // Сохраняем настройки при выходе из игры
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                client -> com.myoutube.minecraftyoutubeplayer.client.ModConfig.save());

        LOGGER.info("MinecraftYoutubePlayer загружен! MC 26.2");

        CATEGORY = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );

        openYoutubeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.minecraftyoutubeplayer.open",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_Y,
                CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openYoutubeKey.consumeClick()) {
                LOGGER.info("Клавиша YouTube нажата! Открываем окно...");

                // Открываем наш экран
                if (client.player != null) {
                    client.setScreenAndShow(new YoutubeMainScreen());
                }
            }
        });
    }
}