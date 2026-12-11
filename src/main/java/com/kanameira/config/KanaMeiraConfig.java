package com.kanameira.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class KanaMeiraConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("kanameira")
            .resolve("config.json");

    public float volume = 0.85f;
    public boolean showTopBarHud = true;
    public boolean liquidGlassTheme = true;

    // Opsional: Login YouTube Music (Google OAuth Device Flow)
    public String googleClientId = "";
    public String ytAccessToken = "";
    public String ytRefreshToken = "";

    // Opsional: Discord Lite (Bot/User token & Channel ID untuk chat ringan tanpa voice)
    public String discordToken = "";
    public String discordChannelId = "";

    // Opsional: WhatsApp Webhook / Bridge endpoint
    public String whatsappWebhookUrl = "";
    public String whatsappDefaultNumber = "";

    // Bookmark Pinterest lokal
    public List<String> pinterestBookmarks = new ArrayList<>();

    private static KanaMeiraConfig instance;

    public static KanaMeiraConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static KanaMeiraConfig load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH);
                KanaMeiraConfig loaded = GSON.fromJson(json, KanaMeiraConfig.class);
                if (loaded != null) {
                    if (loaded.pinterestBookmarks == null) {
                        loaded.pinterestBookmarks = new ArrayList<>();
                    }
                    return loaded;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        KanaMeiraConfig fresh = new KanaMeiraConfig();
        fresh.save();
        return fresh;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
