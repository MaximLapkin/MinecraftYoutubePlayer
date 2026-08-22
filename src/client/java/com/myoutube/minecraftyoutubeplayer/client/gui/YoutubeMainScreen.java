package com.myoutube.minecraftyoutubeplayer.client.gui;

import com.myoutube.minecraftyoutubeplayer.client.ModConfig;
import com.myoutube.minecraftyoutubeplayer.client.youtube.YoutubeParser;
import com.myoutube.minecraftyoutubeplayer.client.youtube.YoutubeParser.VideoEntry;
import com.myoutube.minecraftyoutubeplayer.client.youtube.ThumbnailLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class YoutubeMainScreen extends Screen {

    private static final int CARD_WIDTH = 160;
    private static final int CARD_HEIGHT = 120;
    private static final int CARD_SPACING = 10;
    private static final int GRID_TOP = 60;

    private EditBox searchBox;
    private String searchText = "";
    private String status = "";
    private boolean loading = false;
    private List<VideoEntry> videos = new ArrayList<>();

    private Button regionButton;
    private int scrollOffset = 0;  // номер первого видимого видео

    public YoutubeMainScreen() {
        super(Component.literal("Minecraft YouTube Player"));
    }

    @Override
    protected void init() {
        super.init();
        rebuildWidgets();
        if (this.videos.isEmpty()) {
            requestLoad("");
        }
    }

    protected void rebuildWidgets() {
        this.clearWidgets();
        int left = 50;
        int right = this.width - 50;

        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(this.width - 24, 4, 20, 20).build());

        this.searchBox = new EditBox(this.font, left, 24, (right - left) - 56, 20,
                Component.literal("Поиск"));
        this.searchBox.setMaxLength(100);
        this.searchBox.setValue(this.searchText);
        this.addRenderableWidget(this.searchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Найти"), b -> {
            this.searchText = this.searchBox.getValue().trim();
            scrollOffset = 0;
            requestLoad(this.searchText);
        }).bounds(right - 52, 24, 52, 20).build());

        // Переключатель региона
        this.regionButton = Button.builder(
                Component.literal("Регион: " + ModConfig.region),
                b -> {
                    ModConfig.toggleRegion();
                    ModConfig.save();
                    regionButton.setMessage(Component.literal("Регион: " + ModConfig.region));
                    scrollOffset = 0;
                    requestLoad(this.searchText);
                }).bounds(right - 140, 4, 110, 18).build();
        this.addRenderableWidget(this.regionButton);

        this.addRenderableWidget(Button.builder(Component.literal("Мини-плеер"),
                        b -> System.out.println("Открыть мини-плеер"))
                .bounds(this.width / 2 - 50, this.height - 30, 100, 20).build());
    }

    private void requestLoad(String query) {
        if (this.loading) return;
        this.loading = true;
        this.status = query.isEmpty()
                ? "Загрузка YouTube (" + ModConfig.region + ")..."
                : "Поиск (" + ModConfig.region + "): " + query;

        CompletableFuture.supplyAsync(() -> {
            try {
                return query.isEmpty() ? YoutubeParser.loadHome() : YoutubeParser.search(query);
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, Util.backgroundExecutor()).whenComplete((list, error) ->
                this.minecraft.execute(() -> {
                    this.loading = false;
                    if (error != null) {
                        com.myoutube.minecraftyoutubeplayer.client.MinecraftyoutubeplayerClient.LOGGER
                                .error("YouTube error", error);
                        Throwable root = error;
                        while (root.getCause() != null) root = root.getCause();
                        this.status = "Ошибка: " + root.getMessage();
                    } else {
                        this.videos = list;
                        this.status = "Видео: " + list.size();
                        for (VideoEntry v : list) {
                            if (!v.thumbnailUrl().isEmpty()) {
                                ThumbnailLoader.loadAsync(v.thumbnailUrl());
                            }
                        }
                    }
                    rebuildWidgets();
                }));
    }

    private void onVideoClicked(VideoEntry entry) {
        this.status = "Подготовка плеера: " + entry.title();
        Screen backScreen = this;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return com.myoutube.minecraftyoutubeplayer.client.youtube.VideoUrlParser.getStreamUrl(entry.url());
            } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, net.minecraft.util.Util.backgroundExecutor()).whenComplete((url, error) ->
                this.minecraft.execute(() -> {
                    if (error != null || url == null) {
                        this.status = "Не удалось получить видеопоток";
                    } else {
                        com.myoutube.minecraftyoutubeplayer.client.player.PlayerSession.start(entry.title(), entry.url(), url, entry.author(), backScreen);
                        this.minecraft.setScreenAndShow(new YoutubePlayerScreen());
                    }
                }));
    }

    // ===== Прокрутка колёсиком =====
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        int cols = Math.max(1, (this.width - 100) / (CARD_WIDTH + CARD_SPACING));
        int visibleRows = Math.max(1, (this.height - GRID_TOP - 40) / (CARD_HEIGHT + CARD_SPACING));
        int maxOffset = Math.max(0, videos.size() - cols * visibleRows);
        scrollOffset -= (int) Math.signum(deltaY) * cols; // 1 ряд за щелчок
        scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset));
        rebuildWidgets();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        String title = "Minecraft YouTube Player";
        graphics.text(this.font, title, (this.width - this.font.width(title)) / 2, 8,
                0xFFFFFFFF, false);
        graphics.text(this.font, this.status, 50, 46, 0xFFAAAAAA, false);

        int left = 50;
        int right = this.width - 50;
        int cols = (right - left) / (CARD_WIDTH + CARD_SPACING);
        if (cols < 1) cols = 1;

        // Отрисовка начиная с scrollOffset
        int totalVisible = videos.size() - scrollOffset;
        for (int i = 0; i < totalVisible; i++) {
            int globalIndex = i + scrollOffset;
            VideoEntry entry = videos.get(globalIndex);
            int col = i % cols;
            int row = i / cols;
            int x = left + col * (CARD_WIDTH + CARD_SPACING);
            int y = GRID_TOP + row * (CARD_HEIGHT + CARD_SPACING);

            if (y + CARD_HEIGHT > this.height - 40) break;

            // Кнопка-карточка (создаётся каждый кадр, но это не страшно для простоты)
            // Лучше добавить виджеты один раз в rebuildWidgets — сделаю это ниже

            Identifier thumb = ThumbnailLoader.get(entry.thumbnailUrl());
            if (thumb != null) {
                graphics.blit(thumb, x + 2, y + 2, x + CARD_WIDTH - 2, y + 82, 0.0f, 1.0f, 0.0f, 1.0f);
            } else {
                if (!ThumbnailLoader.isLoading(entry.thumbnailUrl())) {
                    ThumbnailLoader.loadAsync(entry.thumbnailUrl());
                }
                graphics.fill(x + 2, y + 2, x + CARD_WIDTH - 2, y + 82, 0xFF333333);
                graphics.text(this.font, "Загрузка...", x + 40, y + 35, 0xFFAAAAAA, false);
            }

            String titleText = entry.title();
            if (this.font.width(titleText) > CARD_WIDTH - 8) {
                while (this.font.width(titleText + "...") > CARD_WIDTH - 8 && titleText.length() > 0) {
                    titleText = titleText.substring(0, titleText.length() - 1);
                }
                titleText += "...";
            }
            graphics.text(this.font, titleText, x + 4, y + 86, 0xFFFFFFFF, false);

            String author = entry.author();
            // Любимые каналы подсвечиваем зелёным
            int authorColor = ModConfig.favoriteChannels.contains(author) ? 0xFF88DD88 : 0xFFAAAAAA;
            if (this.font.width(author) > CARD_WIDTH - 8) {
                author = author.substring(0, Math.min(15, author.length())) + "...";
            }
            graphics.text(this.font, author, x + 4, y + 100, authorColor, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        // Проверяем, попали ли по карточке видео (с учётом scrollOffset)
        if (event.button() == 0 && my >= GRID_TOP && my < this.height - 40) {
            int left = 50;
            int right = this.width - 50;
            int cols = Math.max(1, (right - left) / (CARD_WIDTH + CARD_SPACING));
            int col = (int) ((mx - left) / (CARD_WIDTH + CARD_SPACING));
            int row = (int) ((my - GRID_TOP) / (CARD_HEIGHT + CARD_SPACING));
            if (col >= 0 && col < cols && mx >= left) {
                int localIdx = row * cols + col;
                int globalIdx = localIdx + scrollOffset;
                if (globalIdx >= 0 && globalIdx < videos.size()) {
                    int cardX = left + col * (CARD_WIDTH + CARD_SPACING);
                    int cardY = GRID_TOP + row * (CARD_HEIGHT + CARD_SPACING);
                    if (mx >= cardX && mx <= cardX + CARD_WIDTH && my >= cardY && my <= cardY + CARD_HEIGHT) {
                        onVideoClicked(videos.get(globalIdx));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}