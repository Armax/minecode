package com.minecode.client.mixin;

import com.minecode.client.claude.ClaudeChatState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    @Shadow
    protected TextFieldWidget chatField;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void minecode$interceptTab(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            // Don't intercept TAB if typing a command (vanilla command completion)
            if (chatField != null && chatField.getText().startsWith("/")) {
                return;
            }
            ClaudeChatState.getInstance().toggleMode();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void minecode$renderModeIndicator(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ClaudeChatState state = ClaudeChatState.getInstance();
        ChatScreen screen = (ChatScreen) (Object) this;
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;

        boolean claudeMode = state.isClaudeMode();
        String modeText = claudeMode ? "CLAUDE MODE" : "CHAT MODE";
        int color = claudeMode ? 0xFFD4A017 : 0xFF888888; // Gold or gray

        // Draw mode indicator above the chat input field
        int x = 4;
        int y = screen.height - 28;

        // Background
        context.fill(x - 2, y - 2, x + textRenderer.getWidth(modeText) + 4, y + 10, 0x80000000);
        context.drawTextWithShadow(textRenderer, modeText, x, y, color);

        // TAB hint
        String hint = "[TAB to switch]";
        int hintX = x + textRenderer.getWidth(modeText) + 8;
        context.drawTextWithShadow(textRenderer, hint, hintX, y, 0xFF666666);

        // Thinking indicator
        if (state.isThinking()) {
            String thinkingText = "Claude is thinking...";
            int thinkX = screen.width - textRenderer.getWidth(thinkingText) - 4;
            context.drawTextWithShadow(textRenderer, thinkingText, thinkX, y, 0xFFFFAA00);
        }
    }
}
