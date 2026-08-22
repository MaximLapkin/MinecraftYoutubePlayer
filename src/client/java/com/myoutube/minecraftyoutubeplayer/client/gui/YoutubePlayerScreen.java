package com.myoutube.minecraftyoutubeplayer.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.myoutube.minecraftyoutubeplayer.client.player.PlayerSession;
import com.myoutube.minecraftyoutubeplayer.client.player.VideoDecoder;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class YoutubePlayerScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");

    private final String videoTitle;
    private final Screen backTo;
    private final VideoDecoder decoder;
    private Identifier currentTexture;
    private int lastFrame = -1;
    private long lastUpdateMs = 0;
    private int textureCounter = 0;
    private String hint = "";

    private Button playButton;
    private Button loopButton;
    private boolean draggingSeek = false;
    private boolean draggingVol = false;
    private float seekPreview = 0f;

    public YoutubePlayerScreen() {
        super(Component.literal(PlayerSession.title()));
        this.videoTitle = PlayerSession.title();
        this.backTo = PlayerSession.mainScreen();
        this.decoder = PlayerSession.decoder();
    }

    @Override
    protected void init() {
        super.init();
        this.addRenderableWidget(Button.builder(Component.literal("← Назад"), b -> goBack())
                .bounds(8, 8, 70, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Мини-плеер"), b -> {
            com.myoutube.minecraftyoutubeplayer.client.gui.MiniPlayerOverlay.show();
            this.minecraft.setScreenAndShow(null); // возвращаемся в игру, видео висит оверлеем
        }).bounds(this.width - 108, 8, 100, 20).build());

        this.playButton = Button.builder(Component.literal("Пауза"), b -> togglePause())
                .bounds(20, this.height - 42, 80, 20).build();
        this.addRenderableWidget(this.playButton);

        this.loopButton = Button.builder(Component.literal("Повтор: ВЫКЛ"), b -> toggleLoop())
                .bounds(this.width - 140, this.height - 42, 120, 20).build();
        this.addRenderableWidget(this.loopButton);

        // Синхронизируем подписи кнопок с состоянием декодера
        if (decoder != null) {
            if (decoder.isPaused()) playButton.setMessage(Component.literal("Играть"));
            if (decoder.isLoop()) loopButton.setMessage(Component.literal("Повтор: ВКЛ"));
        }
    }

    private void togglePause() {
        if (decoder == null) return;
        decoder.setPaused(!decoder.isPaused());
        playButton.setMessage(Component.literal(decoder.isPaused() ? "Играть" : "Пауза"));
    }

    private void toggleLoop() {
        if (decoder == null) return;
        decoder.setLoop(!decoder.isLoop());
        loopButton.setMessage(Component.literal(decoder.isLoop() ? "Повтор: ВКЛ" : "Повтор: ВЫКЛ"));
    }

    private void goBack() {
        if (decoder != null) {
            long dur = decoder.getDurationMicros();
            long pos = decoder.getPositionMicros();
            String channel = com.myoutube.minecraftyoutubeplayer.client.player.PlayerSession.author();
            if (dur > 0 && pos > dur / 2 && !channel.isEmpty()) {
                com.myoutube.minecraftyoutubeplayer.client.ModConfig.addFavoriteChannel(channel);
                com.myoutube.minecraftyoutubeplayer.client.ModConfig.save();
                LOGGER.info("[Player] Канал добавлен в любимые: {}", channel);
            }
        }
        PlayerSession.stop();
        if (backTo != null) {
            this.minecraft.setScreenAndShow(backTo);
        } else {
            super.onClose();
        }
    }

    @Override
    public void onClose() {
        goBack();
    }

    @Override
    public void removed() {
        // НЕ останавливаем видео здесь — при переходе в мини-плеер оно продолжается
        super.removed();
    }

    // ===== Геометрия ползунков =====
    private int seekX() { return 20; }
    private int seekW() { return this.width - 40; }
    private int seekY() { return this.height - 56; }

    private int volX() { return this.width - 300; }
    private int volW() { return 120; }
    private int volY() { return this.height - 34; }

    private boolean inSeek(double mx, double my) {
        return mx >= seekX() - 4 && mx <= seekX() + seekW() + 4 && my >= seekY() - 6 && my <= seekY() + 12;
    }

    private boolean inVol(double mx, double my) {
        return mx >= volX() - 4 && mx <= volX() + volW() + 4 && my >= volY() - 6 && my <= volY() + 14;
    }

    // ===== Мышь (API 26.2) =====
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();

            if (inSeek(mx, my)) {
                // Перемотка временно отключена
                this.hint = "Перемотка временно недоступна";
                return true;
            }
            if (inVol(mx, my)) {
                draggingVol = true;
                if (decoder != null) {
                    decoder.setVolume(clamp01((float) ((mx - volX()) / volW())));
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0) {
            double mx = event.x();

            if (draggingSeek) {
                seekPreview = clamp01((float) ((mx - seekX()) / seekW()));
                return true;
            }
            if (draggingVol) {
                if (decoder != null) {
                    decoder.setVolume(clamp01((float) ((mx - volX()) / volW())));
                }
                return true;
            }
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() == 0) {
            if (draggingSeek) {
                draggingSeek = false;
                long dur = decoder != null ? decoder.getDurationMicros() : 0;
                if (dur > 0) {
                    decoder.seekTo((long) (seekPreview * dur));
                }
                return true;
            }
            draggingVol = false;
        }
        return super.mouseReleased(event);
    }

    private static float clamp01(float v) { return Math.max(0f, Math.min(1f, v)); }

    private static String fmt(long micros) {
        long sec = Math.max(0, micros / 1_000_000);
        long m = sec / 60;
        long s = sec % 60;
        return String.format("%d:%02d", m, s);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0xE0000000);

        if (decoder != null) {
            int counter = decoder.getFrameCounter();
            long nowMs = System.currentTimeMillis();
            if (counter != lastFrame && nowMs - lastUpdateMs >= 33) {
                lastUpdateMs = nowMs;
                lastFrame = counter;
                NativeImage ni = decoder.takeLatestImage();
                if (ni != null) {
                    registerTexture(ni);
                }
            }

            if (currentTexture != null) {
                int w = Math.min(this.width - 20, (this.height - 20) * 16 / 9);
                int h = w * 9 / 16;
                int x = (this.width - w) / 2;
                int y = (this.height - h) / 2;
                graphics.blit(currentTexture, x, y, x + w, y + h, 0.0f, 1.0f, 0.0f, 1.0f);
            }

            // ===== Ползунок перемотки (только показ прогресса) =====
            long dur = decoder.getDurationMicros();
            long pos = decoder.getPositionMicros();
            float ratio = dur > 0 ? clamp01((float) pos / dur) : 0f;

            graphics.fill(seekX(), seekY(), seekX() + seekW(), seekY() + 6, 0xFF333333);
            graphics.fill(seekX(), seekY(), seekX() + (int) (seekW() * ratio), seekY() + 6, 0xFFDDDDDD);
            graphics.text(this.font, "Перемотка временно недоступна", seekX(), seekY() - 11, 0xFF777777, false);

            // ===== Время =====
            String time = fmt(pos) + " / " + fmt(dur);
            graphics.text(this.font, time, 110, this.height - 36, 0xFFFFFFFF, false);

            // ===== Ползунок громкости =====
            graphics.text(this.font, "Громкость", volX(), volY() - 11, 0xFFAAAAAA, false);
            graphics.fill(volX(), volY(), volX() + volW(), volY() + 8, 0xFF333333);
            graphics.fill(volX(), volY(), volX() + (int) (volW() * decoder.getVolume()), volY() + 8, 0xFF88CC88);
        }

        // Кнопки поверх
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        graphics.text(this.font, this.videoTitle, 86, 14, 0xFFFFFFFF, false);
        graphics.text(this.font, "Esc — назад к поиску", 8, this.height - 18, 0xFFAAAAAA, false);
        if (!this.hint.isEmpty()) {
            graphics.text(this.font, this.hint,
                    this.width / 2 - this.font.width(this.hint) / 2, 40, 0xFFFFFF55, false);
        }
    }

    private void registerTexture(NativeImage ni) {
        try {
            if (currentTexture != null) {
                this.minecraft.getTextureManager().release(currentTexture);
            }
            currentTexture = Identifier.fromNamespaceAndPath(
                    "minecraftyoutubeplayer", "frame_" + (textureCounter++));
            this.minecraft.getTextureManager().register(currentTexture,
                    new DynamicTexture(() -> "frame", ni));
        } catch (Exception e) {
            LOGGER.error("[Player] Ошибка регистрации текстуры: {}", e.toString(), e);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}