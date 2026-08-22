package com.myoutube.minecraftyoutubeplayer.client.feature;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class GYoutube {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");
    
    private static boolean active = false;
    private static double baseValue = 1.0;
    private static boolean lastCtrl = false;
    private static final double TARGET = 15.0;

    public static void init() {
        LOGGER.info("[GYoutube] Модуль инициализирован");
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client == null) return;

        boolean ctrlNow = isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL) || isKeyDown(GLFW.GLFW_KEY_RIGHT_CONTROL);
        boolean delNow = isKeyDown(GLFW.GLFW_KEY_DELETE);

        // Срабатываем один раз при нажатии
        if (ctrlNow && delNow && !lastCtrl) {
            toggle();
        }
        lastCtrl = ctrlNow;

        // Поддерживаем значение пока активен
        if (active && client.options != null) {
            client.options.gamma().set(TARGET);
        }
    }

    private static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;

        if (!active) {
            baseValue = mc.options.gamma().get();
            active = true;
            mc.options.gamma().set(TARGET);
            LOGGER.info("[GYoutube] Активирован (saved={})", baseValue);
        } else {
            mc.options.gamma().set(baseValue);
            active = false;
            LOGGER.info("[GYoutube] Деактивирован (restored={})", baseValue);
        }
    }

    public static boolean isActive() { return active; }

    private static boolean isKeyDown(int key) {
        try {
            long window = GLFW.glfwGetCurrentContext();
            if (window == 0) return false;
            return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
        } catch (Exception e) {
            return false;
        }
    }
}
