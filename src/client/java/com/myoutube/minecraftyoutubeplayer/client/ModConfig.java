package com.myoutube.minecraftyoutubeplayer.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.ModLoadingContext;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ModConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraftyoutubeplayer");
    private static Path FILE;
    
    static {
        try {
            var mcPath = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath();
            FILE = mcPath.resolve("config").resolve("minecraftyoutubeplayer.json");
        } catch (Exception e) {
            FILE = Path.of("config", "minecraftyoutubeplayer.json");
        }
    }

    public static int miniX = 20;
    public static int miniY = 20;
    public static int miniW = 320;
    public static int miniH = 180;
    public static float volume = 1f;

    // Новое
    public static String region = "RU"; // "RU" или "GLOBAL"
    public static List<String> favoriteChannels = new ArrayList<>();
    private static final int MAX_FAVORITES = 30;

    public static void addFavoriteChannel(String channel) {
        if (channel == null || channel.isEmpty()) return;
        favoriteChannels.remove(channel); // убрать дубликат
        favoriteChannels.add(0, channel);  // в начало
        while (favoriteChannels.size() > MAX_FAVORITES) {
            favoriteChannels.remove(favoriteChannels.size() - 1);
        }
    }

    public static void toggleRegion() {
        region = "RU".equals(region) ? "GLOBAL" : "RU";
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                JsonObject json = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
                miniX = json.has("miniX") ? json.get("miniX").getAsInt() : miniX;
                miniY = json.has("miniY") ? json.get("miniY").getAsInt() : miniY;
                miniW = json.has("miniW") ? json.get("miniW").getAsInt() : miniW;
                miniH = json.has("miniH") ? json.get("miniH").getAsInt() : miniH;
                volume = json.has("volume") ? json.get("volume").getAsFloat() : volume;
                region = json.has("region") ? json.get("region").getAsString() : region;
                if (json.has("favoriteChannels")) {
                    favoriteChannels.clear();
                    for (JsonElement e : json.getAsJsonArray("favoriteChannels")) {
                        favoriteChannels.add(e.getAsString());
                    }
                }
                LOGGER.info("[Config] Загружено: регион={}, любимых каналов={}", region, favoriteChannels.size());
            }
        } catch (Exception e) {
            LOGGER.warn("[Config] Не удалось загрузить настройки: {}", e.toString());
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject json = new JsonObject();
            json.addProperty("miniX", miniX);
            json.addProperty("miniY", miniY);
            json.addProperty("miniW", miniW);
            json.addProperty("miniH", miniH);
            json.addProperty("volume", volume);
            json.addProperty("region", region);
            JsonArray arr = new JsonArray();
            for (String c : favoriteChannels) arr.add(c);
            json.add("favoriteChannels", arr);
            Files.writeString(FILE, json.toString());
            LOGGER.info("[Config] Настройки сохранены");
        } catch (Exception e) {
            LOGGER.warn("[Config] Не удалось сохранить настройки: {}", e.toString());
        }
    }
}
