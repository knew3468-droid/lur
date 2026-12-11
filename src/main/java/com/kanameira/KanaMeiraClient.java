package com.kanameira;

import com.kanameira.config.KanaMeiraConfig;
import com.kanameira.media.KanaAudioEngine;
import com.kanameira.ui.KanaMeiraScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class KanaMeiraClient implements ClientModInitializer {
    public static final String MOD_ID = "kanameira";
    public static KeyBinding OPEN_HUB_KEY;

    @Override
    public void onInitializeClient() {
        KanaMeiraConfig.get();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "general"));
        OPEN_HUB_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kanameira.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_HUB_KEY.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new KanaMeiraScreen());
                }
            }
        });

        // Mini Dynamic Island / TopBar Pill saat lagu diputar
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.of(MOD_ID, "now_playing_pill"),
                (drawContext, tickCounter) -> {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (!KanaMeiraConfig.get().showTopBarHud) return;
                    if (client.currentScreen != null) return;

                    KanaAudioEngine engine = KanaAudioEngine.get();
                    if (!engine.isPlaying()) return;

                    int sw = drawContext.getScaledWindowWidth();
                    int pillW = 196;
                    int pillH = 20;
                    int x = (sw - pillW) / 2;
                    int y = 6;

                    drawContext.fill(x, y, x + pillW, y + pillH, 0xCC12141E);
                    drawContext.fill(x, y + pillH - 1, x + pillW, y + pillH, 0x99FF6B6B);

                    String title = engine.getCurrentTitle();
                    if (title.length() > 26) {
                        title = title.substring(0, 25) + "...";
                    }
                    drawContext.drawCenteredTextWithShadow(
                            client.textRenderer,
                            "♪ " + title,
                            sw / 2,
                            y + 6,
                            0xFFFFFFFF
                    );
                }
        );

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> KanaAudioEngine.get().shutdown());
    }
}
