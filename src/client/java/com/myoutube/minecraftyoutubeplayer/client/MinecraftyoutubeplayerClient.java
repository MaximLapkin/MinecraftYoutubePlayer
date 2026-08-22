package com.myoutube.minecraftyoutubeplayer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.myoutube.minecraftyoutubeplayer.client.gui.YoutubeMainScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = MinecraftyoutubeplayerClient.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class MinecraftyoutubeplayerClient {
    public static final String MOD_ID = "minecraftyoutubeplayer";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static KeyMapping openYoutubeKey;

    public MinecraftyoutubeplayerClient(ModContainer modContainer) {
        LOGGER.info("MinecraftYoutubePlayer загружен! MC 1.21.1 NeoForge");
        com.myoutube.minecraftyoutubeplayer.client.feature.GYoutube.init();
        com.myoutube.minecraftyoutubeplayer.client.ModConfig.load();
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        var category = KeyMapping.Category.create(
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "main")
        );

        openYoutubeKey = new KeyMapping(
                "key.minecraftyoutubeplayer.open",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_Y,
                category
        );
        event.register(openYoutubeKey);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        while (openYoutubeKey.consumeClick()) {
            LOGGER.info("Клавиша YouTube нажата! Открываем окно...");

            // Открываем наш экран
            if (mc.player != null) {
                mc.setScreenAndShow(new YoutubeMainScreen());
            }
        }
    }
}