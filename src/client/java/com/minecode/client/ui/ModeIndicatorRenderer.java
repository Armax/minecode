package com.minecode.client.ui;

import com.minecode.client.claude.ClaudeChatState;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;

public class ModeIndicatorRenderer implements HudRenderCallback {

    public static void register() {
        HudRenderCallback.EVENT.register(new ModeIndicatorRenderer());
    }

    @Override
    public void onHudRender(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClaudeChatState state = ClaudeChatState.getInstance();

        // Only show HUD overlay when NOT in chat screen (the mixin handles chat screen rendering)
        if (client.currentScreen instanceof ChatScreen) {
            return;
        }

        // Show a subtle indicator when in Claude mode and/or thinking
        if (state.isClaudeMode() || state.isThinking()) {
            int y = client.getWindow().getScaledHeight() - 20;

            if (state.isClaudeMode()) {
                String text = "CLAUDE MODE";
                context.drawTextWithShadow(client.textRenderer, text, 4, y, 0xFFD4A017);
            }

            if (state.isThinking()) {
                String thinkingText = "Claude is thinking...";
                int x = client.getWindow().getScaledWidth() - client.textRenderer.getWidth(thinkingText) - 4;
                context.drawTextWithShadow(client.textRenderer, thinkingText, x, y, 0xFFFFAA00);
            }
        }
    }
}
