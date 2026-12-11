package com.kanameira.ui;

import com.kanameira.config.KanaMeiraConfig;
import com.kanameira.media.KanaAudioEngine;
import com.kanameira.media.TrackInfo;
import com.kanameira.media.YTMusicService;
import com.kanameira.social.SocialServices;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class KanaMeiraScreen extends Screen {
    public enum Tab {
        YT_MUSIC("YT Music"),
        YOUTUBE("YouTube"),
        PINTEREST("Pinterest"),
        DISCORD("Discord"),
        WHATSAPP("WhatsApp");

        final String label;
        Tab(String label) { this.label = label; }
    }

    private Tab activeTab = Tab.YT_MUSIC;
    private TextFieldWidget inputField;
    private final YTMusicService ytService = new YTMusicService();

    private List<TrackInfo> trackResults = new ArrayList<>();
    private List<SocialServices.PinItem> pinResults = new ArrayList<>();
    private List<SocialServices.ChatMessage> discordMessages = new ArrayList<>();
    private String bannerInfo = "Kana Meira • YT Music siap (Tanpa Login / Login Opsional)";

    public KanaMeiraScreen() {
        super(Text.literal("Kana Meira"));
    }

    @Override
    protected void init() {
        int winW = Math.min(this.width - 24, 460);
        int winH = Math.min(this.height - 20, 270);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 102;

        // Input Box (Pencarian atau Ketik Pesan Chat)
        this.inputField = new TextFieldWidget(
                this.textRenderer,
                x0 + 8,
                y0 + 25,
                sidebarW - 16,
                16,
                Text.literal("Input")
        );
        this.inputField.setMaxLength(160);
        this.inputField.setPlaceholder(Text.literal("Cari / Pesan..."));
        this.addDrawableChild(this.inputField);

        // Tombol Tab Sidebar (gaya screenshot Mine Music / Liquid Glass)
        int tabStartY = y0 + 47;
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            final Tab t = tabs[i];
            this.addDrawableChild(ButtonWidget.builder(Text.literal(t.label), btn -> switchTab(t))
                    .dimensions(x0 + 8, tabStartY + (i * 20), sidebarW - 16, 17)
                    .build());
        }

        // Tombol Login YT Opsional di kiri bawah sidebar
        String loginLabel = ytService.isLoggedIn() ? "● YT Signed In" : "Login YT (Opsional)";
        this.addDrawableChild(ButtonWidget.builder(Text.literal(loginLabel), btn -> handleOptionalLogin())
                .dimensions(x0 + 8, y0 + winH - 55, sidebarW - 16, 16)
                .build());

        // Tombol Aksi Utama (Cari / Kirim) di kanan atas
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Cari / Kirim"), btn -> handlePrimaryAction())
                .dimensions(x0 + winW - 68, y0 + 7, 60, 16)
                .build());

        // Kontrol Media Bawah (Prev, Play/Pause, Next, Vol-, Vol+)
        int barY = y0 + winH - 26;
        int cx = x0 + (winW / 2) + 15;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏮"), b -> KanaAudioEngine.get().prev())
                .dimensions(cx - 46, barY, 20, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏯"), b -> KanaAudioEngine.get().togglePause())
                .dimensions(cx - 22, barY, 24, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏭"), b -> KanaAudioEngine.get().next())
                .dimensions(cx + 6, barY, 20, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Vol-"), b -> {
            float v = KanaMeiraConfig.get().volume - 0.1f;
            KanaAudioEngine.get().setVolume(v);
            this.bannerInfo = "Volume: " + Math.round(KanaMeiraConfig.get().volume * 100) + "%";
        }).dimensions(x0 + winW - 68, barY, 30, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Vol+"), b -> {
            float v = KanaMeiraConfig.get().volume + 0.1f;
            KanaAudioEngine.get().setVolume(v);
            this.bannerInfo = "Volume: " + Math.round(KanaMeiraConfig.get().volume * 100) + "%";
        }).dimensions(x0 + winW - 35, barY, 30, 18).build());
    }

    private void switchTab(Tab tab) {
        this.activeTab = tab;
        this.bannerInfo = "Mode: " + tab.label;
        if (tab == Tab.DISCORD) {
            this.bannerInfo = "Memuat pesan Discord...";
            SocialServices.fetchDiscordMessages().thenAccept(msgs -> {
                this.discordMessages = msgs;
                this.bannerInfo = "Discord Lite (" + msgs.size() + " pesan)";
            });
        }
    }

    private void handleOptionalLogin() {
        if (ytService.isLoggedIn()) {
            ytService.logout();
            this.bannerInfo = "Logout YT Music berhasil (Mode Tanpa Login aktif)";
            return;
        }
        String clientId = KanaMeiraConfig.get().googleClientId;
        if (clientId == null || clientId.isBlank()) {
            this.bannerInfo = "Tanpa Login aktif! Isi googleClientId di config.json jika ingin login.";
            return;
        }
        this.bannerInfo = "Meminta kode perangkat Google...";
        ytService.startDeviceLogin().thenAccept(info -> {
            if (info != null) {
                this.bannerInfo = "Buka " + info.verificationUrl() + " • Kode: " + info.userCode();
            } else {
                this.bannerInfo = "Gagal memulai Device Login Google.";
            }
        });
    }

    private void handlePrimaryAction() {
        String query = this.inputField.getText().trim();
        if (query.isEmpty()) return;

        switch (activeTab) {
            case YT_MUSIC -> {
                this.bannerInfo = "Mencari di YT Music: " + query;
                ytService.searchMusic(query).thenAccept(list -> {
                    this.trackResults = list;
                    this.bannerInfo = "YT Music: " + list.size() + " lagu ditemukan";
                });
            }
            case YOUTUBE -> {
                this.bannerInfo = "Mencari di YouTube: " + query;
                ytService.searchVideos(query).thenAccept(list -> {
                    this.trackResults = list;
                    this.bannerInfo = "YouTube: " + list.size() + " video ditemukan (klik untuk putar audio)";
                });
            }
            case PINTEREST -> {
                this.bannerInfo = "Mencari inspirasi Pinterest: " + query;
                SocialServices.searchPinterest(query).thenAccept(pins -> {
                    this.pinResults = pins;
                    this.bannerInfo = "Pinterest: " + pins.size() + " referensi ditemukan";
                });
            }
            case DISCORD -> {
                this.bannerInfo = "Mengirim pesan ke Discord...";
                this.inputField.setText("");
                SocialServices.sendDiscordMessage(query).thenAccept(ok -> {
                    this.bannerInfo = ok ? "Pesan terkirim ke Discord!" : "Gagal kirim (cek token/channelId)";
                    switchTab(Tab.DISCORD);
                });
            }
            case WHATSAPP -> {
                this.bannerInfo = "Mengirim via WhatsApp Bridge...";
                this.inputField.setText("");
                SocialServices.sendWhatsAppBridge(query).thenAccept(msg -> this.bannerInfo = msg);
            }
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int winW = Math.min(this.width - 24, 460);
        int winH = Math.min(this.height - 20, 270);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 102;

        // Fake Liquid Glass ringan (hemat GPU/RAM untuk Zalith Launcher)
        ctx.fill(x0, y0, x0 + winW, y0 + winH, 0xCC12141E);
        ctx.fill(x0, y0, x0 + sidebarW, y0 + winH - 32, 0xAA0B0D14);
        ctx.fill(x0, y0 + winH - 32, x0 + winW, y0 + winH, 0xE0181B28);
        drawOutline(ctx, x0, y0, winW, winH, 0x44FFFFFF);

        // Indikator aksen coral-pink pada tab yang sedang aktif
        int activeIdx = activeTab.ordinal();
        int indicatorY = y0 + 47 + (activeIdx * 20);
        ctx.fill(x0 + 4, indicatorY + 2, x0 + 6, indicatorY + 15, 0xFFFF6B6B);

        // Judul & Status Banner
        ctx.drawTextWithShadow(this.textRenderer, "Kana Meira", x0 + 10, y0 + 10, 0xFFFF758F);
        String trimmedBanner = trimText(bannerInfo, winW - sidebarW - 84);
        ctx.drawTextWithShadow(this.textRenderer, trimmedBanner, x0 + sidebarW + 10, y0 + 11, 0xFFE2E8F0);

        // Area Konten Utama
        int cx = x0 + sidebarW + 10;
        int cy = y0 + 32;
        int cw = winW - sidebarW - 18;

        if (activeTab == Tab.YT_MUSIC || activeTab == Tab.YOUTUBE) {
            renderTrackList(ctx, cx, cy, cw, mouseX, mouseY);
        } else if (activeTab == Tab.PINTEREST) {
            renderPinterestList(ctx, cx, cy, cw, mouseX, mouseY);
        } else if (activeTab == Tab.DISCORD) {
            renderDiscordChat(ctx, cx, cy, cw);
        } else if (activeTab == Tab.WHATSAPP) {
            renderWhatsAppPanel(ctx, cx, cy, cw);
        }

        // Info lagu aktif di pojok kiri bawah
        String nowPlaying = trimText(KanaAudioEngine.get().getCurrentTitle(), 110);
        ctx.drawTextWithShadow(this.textRenderer, "♪ " + nowPlaying, x0 + 8, y0 + winH - 21, 0xFFFFFFFF);

        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderTrackList(DrawContext ctx, int x, int y, int w, int mouseX, int mouseY) {
        if (trackResults.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Ketik judul lagu di kotak kiri atas lalu tekan 'Cari / Kirim'.", x + 4, y + 10, 0xFF94A3B8);
            ctx.drawTextWithShadow(this.textRenderer, "Mendukung pemutaran langsung tanpa login.", x + 4, y + 24, 0xFF64748B);
            return;
        }
        int maxRows = Math.min(trackResults.size(), 6);
        for (int i = 0; i < maxRows; i++) {
            TrackInfo t = trackResults.get(i);
            int rowY = y + (i * 31);
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + 27;
            ctx.fill(x, rowY, x + w, rowY + 27, hover ? 0x66FF6B6B : 0x441E2230);
            drawOutline(ctx, x, rowY, w, 27, 0x22FFFFFF);

            ctx.drawTextWithShadow(this.textRenderer, trimText(t.title(), w - 16), x + 8, rowY + 5, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, trimText(t.artist() + " • " + t.source(), w - 16), x + 8, rowY + 16, 0xFF94A3B8);
        }
    }

    private void renderPinterestList(DrawContext ctx, int x, int y, int w, int mouseX, int mouseY) {
        if (pinResults.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Cari ide build, shader, atau skin Minecraft di Pinterest.", x + 4, y + 10, 0xFF94A3B8);
            ctx.drawTextWithShadow(this.textRenderer, "Klik item untuk menyimpan tautan ke bookmark lokal.", x + 4, y + 24, 0xFF64748B);
            return;
        }
        int maxRows = Math.min(pinResults.size(), 6);
        for (int i = 0; i < maxRows; i++) {
            SocialServices.PinItem pin = pinResults.get(i);
            int rowY = y + (i * 31);
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + 27;
            ctx.fill(x, rowY, x + w, rowY + 27, hover ? 0x55E60023 : 0x441E2230);
            drawOutline(ctx, x, rowY, w, 27, 0x22FFFFFF);

            ctx.drawTextWithShadow(this.textRenderer, trimText(pin.title(), w - 16), x + 8, rowY + 5, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, trimText(pin.imageUrl(), w - 16), x + 8, rowY + 16, 0xFFCBD5E1);
        }
    }

    private void renderDiscordChat(DrawContext ctx, int x, int y, int w) {
        int maxRows = Math.min(discordMessages.size(), 7);
        for (int i = 0; i < maxRows; i++) {
            SocialServices.ChatMessage m = discordMessages.get(i);
            int rowY = y + (i * 26);
            ctx.fill(x, rowY, x + w, rowY + 23, 0x441E2230);
            ctx.drawTextWithShadow(this.textRenderer, m.author() + ":", x + 6, rowY + 3, 0xFF818CF8);
            ctx.drawTextWithShadow(this.textRenderer, trimText(m.content(), w - 14), x + 6, rowY + 13, 0xFFE2E8F0);
        }
    }

    private void renderWhatsAppPanel(DrawContext ctx, int x, int y, int w) {
        ctx.fill(x, y, x + w, y + 76, 0x441E2230);
        drawOutline(ctx, x, y, w, 76, 0x3325D366);
        ctx.drawTextWithShadow(this.textRenderer, "WhatsApp Quick Bridge (Mode Hemat RAM HP)", x + 8, y + 8, 0xFF4ADE80);
        ctx.drawTextWithShadow(this.textRenderer, "1. Ketik pesan di kotak kiri atas lalu tekan 'Cari / Kirim'.", x + 8, y + 24, 0xFFE2E8F0);
        ctx.drawTextWithShadow(this.textRenderer, "2. Mengirim lewat webhook ringan tanpa menjalankan browser", x + 8, y + 38, 0xFF94A3B8);
        ctx.drawTextWithShadow(this.textRenderer, "   berat di dalam Minecraft Java Zalith Launcher.", x + 8, y + 50, 0xFF94A3B8);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();

        int winW = Math.min(this.width - 24, 460);
        int winH = Math.min(this.height - 20, 270);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 102;
        int cx = x0 + sidebarW + 10;
        int cy = y0 + 32;
        int cw = winW - sidebarW - 18;

        if ((activeTab == Tab.YT_MUSIC || activeTab == Tab.YOUTUBE) && !trackResults.isEmpty()) {
            int maxRows = Math.min(trackResults.size(), 6);
            for (int i = 0; i < maxRows; i++) {
                int rowY = cy + (i * 31);
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + 27) {
                    KanaAudioEngine.get().setQueueAndPlay(trackResults, i);
                    this.bannerInfo = "Memutar: " + trackResults.get(i).title();
                    return true;
                }
            }
        } else if (activeTab == Tab.PINTEREST && !pinResults.isEmpty()) {
            int maxRows = Math.min(pinResults.size(), 6);
            for (int i = 0; i < maxRows; i++) {
                int rowY = cy + (i * 31);
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + 27) {
                    SocialServices.PinItem pin = pinResults.get(i);
                    KanaMeiraConfig cfg = KanaMeiraConfig.get();
                    if (!cfg.pinterestBookmarks.contains(pin.imageUrl())) {
                        cfg.pinterestBookmarks.add(pin.imageUrl());
                        cfg.save();
                    }
                    this.bannerInfo = "Tersimpan ke bookmark Pinterest!";
                    return true;
                }
            }
        }

        return super.mouseClicked(click, doubled);
    }

    private void drawOutline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private String trimText(String text, int maxPixelWidth) {
        if (text == null) return "";
        if (this.textRenderer.getWidth(text) <= maxPixelWidth) return text;
        String suffix = "...";
        int target = Math.max(10, maxPixelWidth - this.textRenderer.getWidth(suffix));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(text.charAt(i));
            if (this.textRenderer.getWidth(sb.toString()) >= target) {
                break;
            }
        }
        return sb + suffix;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
