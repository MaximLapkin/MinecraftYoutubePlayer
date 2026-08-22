package com.myoutube.minecraftyoutubeplayer.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.myoutube.minecraftyoutubeplayer.client.player.PlayerSession;
import com.myoutube.minecraftyoutubeplayer.client.player.VideoDecoder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.myoutube.minecraftyoutubeplayer.client.ModConfig;

public final class MiniPlayerOverlay {
    private static int ox = ModConfig.miniX, oy = ModConfig.miniY, ow = ModConfig.miniW, oh = ModConfig.miniH;
    private static boolean visible = false;
    private static boolean dragging = false;
    private static boolean resizing = false;
    private static int offX, offY;
    private static Identifier texture;
    private static int lastFrame = -1;
    private static long lastUpdateMs = 0;
    private static int texCounter = 0;

    public static void show() { visible = true; }

    public static void hide() {
        visible = false;
        dragging = false;
        resizing = false;
    }

    public static void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (!visible || !PlayerSession.active()) return;

        VideoDecoder decoder = PlayerSession.decoder();
        if (decoder == null) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Перетаскивание / ресайз (только когда есть координаты мыши)
        if (mouseX >= 0) {
            if (dragging) {
                ox = clamp(mouseX - offX, 0, Math.max(0, sw - ow));
                oy = clamp(mouseY - offY, 0, Math.max(0, sh - oh));
            } else if (resizing) {
                ow = clamp(mouseX - ox, 160, Math.max(160, sw - ox));
                oh = clamp(mouseY - oy, 90, Math.max(90, sh - oy));
            }
        }

        // Обновление текстуры
        int counter = decoder.getFrameCounter();
        long now = System.currentTimeMillis();
        if (counter != lastFrame && now - lastUpdateMs >= 33) {
            lastUpdateMs = now;
            lastFrame = counter;
            NativeImage ni = decoder.takeLatestImage();
            if (ni != null) {
                try {
                    if (texture != null) mc.getTextureManager().release(texture);
                    texture = Identifier.fromNamespaceAndPath("minecraftyoutubeplayer", "mini_" + (texCounter++));
                    mc.getTextureManager().register(texture, new DynamicTexture(() -> "mini", ni));
                } catch (Exception ignored) { }
            }
        }

        // Видео
        if (texture != null) {
            g.blit(texture, ox, oy, ox + ow, oy + oh, 0f, 1f, 0f, 1f);
        } else {
            g.fill(ox, oy, ox + ow, oy + oh, 0xFF222222);
        }

        // Рамка
        g.fill(ox, oy - 1, ox + ow, oy, 0xFF555555);
        g.fill(ox, oy + oh, ox + ow, oy + oh + 1, 0xFF555555);
        g.fill(ox - 1, oy, ox, oy + oh, 0xFF555555);
        g.fill(ox + ow, oy, ox + ow + 1, oy + oh, 0xFF555555);

        // Кнопка "развернуть" — слева снизу
        int ex = ox + 2, ey = oy + oh - 16;
        g.fill(ex, ey, ex + 14, ey + 14, 0xCC000000);
        g.fill(ex, ey, ex + 14, ey + 1, 0xFFFFFFFF);
        g.fill(ex, ey + 13, ex + 14, ey + 14, 0xFFFFFFFF);
        g.fill(ex, ey, ex + 1, ey + 14, 0xFFFFFFFF);
        g.fill(ex + 13, ey, ex + 14, ey + 14, 0xFFFFFFFF);
        g.fill(ex + 4, ey + 4, ex + 10, ey + 10, 0xFFFFFFFF);

        // Кнопка "закрыть" (стоп) — справа сверху
        int cx = ox + ow - 16, cy = oy + 2;
        g.fill(cx, cy, cx + 14, cy + 14, 0xCC000000);
        g.fill(cx, cy, cx + 14, cy + 1, 0xFFFFFFFF);
        g.fill(cx, cy + 13, cx + 14, cy + 14, 0xFFFFFFFF);
        g.fill(cx, cy, cx + 1, cy + 14, 0xFFFFFFFF);
        g.fill(cx + 13, cy, cx + 14, cy + 14, 0xFFFFFFFF);
        g.fill(cx + 4, cy + 4, cx + 10, cy + 10, 0xFFAA0000);

        // Уголок ресайза — тонкие полоски справа снизу (без серого квадрата)
        g.fill(ox + ow - 8, oy + oh - 2, ox + ow, oy + oh, 0xFFAAAAAA);
        g.fill(ox + ow - 2, oy + oh - 8, ox + ow, oy + oh, 0xFFAAAAAA);
    }

    /** Возвращает true, если клик пришёлся по оверлею (тогда экран его не получит) */
    public static boolean handleClick(double x, double y) {
        if (!visible || !PlayerSession.active()) return false;
        Minecraft mc = Minecraft.getInstance();

        int ex = ox + 2, ey = oy + oh - 16;
        int cx = ox + ow - 16, cy = oy + 2;

        // Развернуть на весь экран
        if (x >= ex && x <= ex + 14 && y >= ey && y <= ey + 14) {
            hide();
            mc.setScreenAndShow(new YoutubePlayerScreen());
            return true;
        }
        // Закрыть (остановить видео)
        if (x >= cx && x <= cx + 14 && y >= cy && y <= cy + 14) {
            PlayerSession.stop();
            hide();
            return true;
        }
        // Ресайз за уголок
        if (x >= ox + ow - 8 && x <= ox + ow && y >= oy + oh - 8 && y <= oy + oh) {
            resizing = true;
            return true;
        }
        // Перетаскивание за любую часть
        if (x >= ox && x <= ox + ow && y >= oy && y <= oy + oh) {
            dragging = true;
            offX = (int) x - ox;
            offY = (int) y - oy;
            return true;
        }
        return false;
    }

    public static void release() {
        dragging = false;
        resizing = false;
        // Сохраняем позицию и размер после перетаскивания
        ModConfig.miniX = ox;
        ModConfig.miniY = oy;
        ModConfig.miniW = ow;
        ModConfig.miniH = oh;
        ModConfig.save();
    }

    private static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }
}