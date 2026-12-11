package com.kanameira.social;

import com.google.gson.*;
import com.kanameira.config.KanaMeiraConfig;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SocialServices {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public record PinItem(String title, String imageUrl, String pinUrl) {}
    public record ChatMessage(String author, String content, String timestamp) {}

    /**
     * Pinterest Search Ringan (Mencari referensi build, skin, atau inspirasi visual)
     */
    public static CompletableFuture<List<PinItem>> searchPinterest(String query) {
        return CompletableFuture.supplyAsync(() -> {
            List<PinItem> results = new ArrayList<>();
            try {
                String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
                String url = "https://www.pinterest.com/resource/BaseSearchResource/get/?source_url=%2Fsearch%2Fpins%2F%3Fq%3D"
                        + encoded + "&data=%7B%22options%22%3A%7B%22query%22%3A%22" + encoded + "%22%7D%7D";

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .GET()
                        .build();

                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                String body = res.body();

                Pattern imgPattern = Pattern.compile("https://i\\.pinimg\\.com/236x/[a-zA-Z0-9/_-]+\\.jpg");
                Matcher m = imgPattern.matcher(body);
                int idx = 1;
                while (m.find() && results.size() < 12) {
                    String img = m.group();
                    if (results.stream().noneMatch(p -> p.imageUrl().equals(img))) {
                        results.add(new PinItem("Pin #" + idx + " - " + query, img, "https://www.pinterest.com/search/pins/?q=" + encoded));
                        idx++;
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return results;
        });
    }

    /**
     * Discord Lite: Membaca pesan terbaru dari channel (REST API ringan tanpa WebRTC)
     */
    public static CompletableFuture<List<ChatMessage>> fetchDiscordMessages() {
        return CompletableFuture.supplyAsync(() -> {
            List<ChatMessage> messages = new ArrayList<>();
            KanaMeiraConfig cfg = KanaMeiraConfig.get();
            if (cfg.discordToken == null || cfg.discordToken.isBlank() || cfg.discordChannelId == null || cfg.discordChannelId.isBlank()) {
                messages.add(new ChatMessage("Info", "Isi discordToken & discordChannelId di config/kanameira/config.json", ""));
                return messages;
            }
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://discord.com/api/v10/channels/" + cfg.discordChannelId.trim() + "/messages?limit=10"))
                        .header("Authorization", cfg.discordToken.trim())
                        .header("User-Agent", "KanaMeira-MC/1.0")
                        .GET()
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    JsonArray arr = JsonParser.parseString(res.body()).getAsJsonArray();
                    for (JsonElement el : arr) {
                        JsonObject msg = el.getAsJsonObject();
                        String author = msg.getAsJsonObject("author").get("username").getAsString();
                        String content = msg.get("content").getAsString();
                        if (content.isBlank()) content = "[Embed / Lampiran]";
                        messages.add(new ChatMessage(author, content, ""));
                    }
                } else {
                    messages.add(new ChatMessage("Discord", "Gagal memuat chat (HTTP " + res.statusCode() + ")", ""));
                }
            } catch (Exception e) {
                messages.add(new ChatMessage("Discord", "Error koneksi: " + e.getMessage(), ""));
            }
            return messages;
        });
    }

    /**
     * Discord Lite: Mengirim pesan chat ke channel
     */
    public static CompletableFuture<Boolean> sendDiscordMessage(String text) {
        return CompletableFuture.supplyAsync(() -> {
            KanaMeiraConfig cfg = KanaMeiraConfig.get();
            if (cfg.discordToken == null || cfg.discordToken.isBlank() || cfg.discordChannelId == null || cfg.discordChannelId.isBlank()) {
                return false;
            }
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("content", text);
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://discord.com/api/v10/channels/" + cfg.discordChannelId.trim() + "/messages"))
                        .header("Authorization", cfg.discordToken.trim())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                return res.statusCode() == 200 || res.statusCode() == 201;
            } catch (Exception e) {
                return false;
            }
        });
    }

    /**
     * WhatsApp Bridge: Mengirim pesan via Webhook/Bridge API opsional tanpa beban RAM di HP
     */
    public static CompletableFuture<String> sendWhatsAppBridge(String text) {
        return CompletableFuture.supplyAsync(() -> {
            KanaMeiraConfig cfg = KanaMeiraConfig.get();
            if (cfg.whatsappWebhookUrl == null || cfg.whatsappWebhookUrl.isBlank()) {
                return "Atur whatsappWebhookUrl di config/kanameira/config.json untuk kirim pesan langsung.";
            }
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("to", cfg.whatsappDefaultNumber);
                payload.addProperty("message", text);

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(cfg.whatsappWebhookUrl.trim()))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                return (res.statusCode() >= 200 && res.statusCode() < 300)
                        ? "Pesan WhatsApp terkirim!"
                        : "Bridge merespons HTTP " + res.statusCode();
            } catch (Exception e) {
                return "Gagal menghubungi WA Bridge: " + e.getMessage();
            }
        });
    }
}
