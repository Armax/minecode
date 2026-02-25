package com.minecode.client;

import com.minecode.MineCode;
import com.minecode.client.claude.ClaudeChatState;
import com.minecode.client.claude.ClaudeProcessManager;
import com.minecode.client.ui.ModeIndicatorRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.io.File;

public class MineCodeClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        MineCode.LOGGER.info("MineCode client initialized");

        // Intercept chat messages when in Claude mode
        ClientSendMessageEvents.ALLOW_CHAT.register(this::onChatMessage);

        // Poll for Claude responses each tick
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

        // Register HUD overlay
        ModeIndicatorRenderer.register();
    }

    private boolean onChatMessage(String message) {
        ClaudeChatState state = ClaudeChatState.getInstance();

        if (!state.isClaudeMode()) {
            return true; // Normal chat, let it through
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud == null) return true;

        // Handle special commands
        if (message.startsWith("!")) {
            handleCommand(message, client);
            return false;
        }

        // Echo the user's message
        MutableText echo = Text.literal("[You -> Claude] ").formatted(Formatting.AQUA)
                .append(Text.literal(message).formatted(Formatting.WHITE));
        client.inGameHud.getChatHud().addMessage(echo);

        // Show thinking indicator
        MutableText thinking = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                .append(Text.literal("Thinking...").formatted(Formatting.GRAY, Formatting.ITALIC));
        client.inGameHud.getChatHud().addMessage(thinking);

        // Send to Claude CLI
        ClaudeProcessManager.getInstance().sendMessage(message);

        return false; // Don't send to server
    }

    private void handleCommand(String message, MinecraftClient client) {
        ClaudeProcessManager manager = ClaudeProcessManager.getInstance();
        String cmd = message.substring(1).trim(); // strip leading '!'

        if (cmd.startsWith("cd ")) {
            String path = cmd.substring(3).trim();
            // Expand ~ to home directory
            if (path.startsWith("~")) {
                path = System.getProperty("user.home") + path.substring(1);
            }
            File dir = new File(path);
            if (dir.isDirectory()) {
                manager.setWorkingDirectory(dir);
                MutableText msg = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                        .append(Text.literal("Working directory set to: ").formatted(Formatting.WHITE))
                        .append(Text.literal(dir.getAbsolutePath()).formatted(Formatting.GREEN));
                client.inGameHud.getChatHud().addMessage(msg);
                MutableText note = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                        .append(Text.literal("Session reset (new directory context)").formatted(Formatting.GRAY, Formatting.ITALIC));
                client.inGameHud.getChatHud().addMessage(note);
            } else {
                MutableText err = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                        .append(Text.literal("Directory not found: " + path).formatted(Formatting.RED));
                client.inGameHud.getChatHud().addMessage(err);
            }
        } else if (cmd.equals("pwd")) {
            File dir = manager.getWorkingDirectory();
            String display = dir != null ? dir.getAbsolutePath() : "(default — no directory set)";
            MutableText msg = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                    .append(Text.literal("Working directory: ").formatted(Formatting.WHITE))
                    .append(Text.literal(display).formatted(Formatting.GREEN));
            client.inGameHud.getChatHud().addMessage(msg);
        } else if (cmd.equals("reset")) {
            manager.resetSession();
            MutableText msg = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                    .append(Text.literal("Session reset").formatted(Formatting.WHITE));
            client.inGameHud.getChatHud().addMessage(msg);
        } else if (cmd.equals("help")) {
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("[Claude] ").formatted(Formatting.GOLD)
                            .append(Text.literal("Commands:").formatted(Formatting.WHITE)));
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("  !cd <path>").formatted(Formatting.YELLOW)
                            .append(Text.literal(" — set working directory").formatted(Formatting.GRAY)));
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("  !pwd").formatted(Formatting.YELLOW)
                            .append(Text.literal(" — show working directory").formatted(Formatting.GRAY)));
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("  !reset").formatted(Formatting.YELLOW)
                            .append(Text.literal(" — reset session").formatted(Formatting.GRAY)));
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("  !help").formatted(Formatting.YELLOW)
                            .append(Text.literal(" — show this help").formatted(Formatting.GRAY)));
        } else {
            MutableText msg = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                    .append(Text.literal("Unknown command: !" + cmd + " (try !help)").formatted(Formatting.RED));
            client.inGameHud.getChatHud().addMessage(msg);
        }
    }

    private void onClientTick(MinecraftClient client) {
        if (client.inGameHud == null) return;

        ClaudeChatState.getInstance().drainResponses(response -> {
            if (response.startsWith("\u00a7c") || response.startsWith("\u00a7e") || response.startsWith("\u00a77")) {
                // Pre-formatted: errors (red), tool use (yellow/italic), tool result (gray)
                client.inGameHud.getChatHud().addMessage(Text.literal(response));
            } else {
                // Normal text with gold [Claude] prefix
                MutableText text = Text.literal("[Claude] ").formatted(Formatting.GOLD)
                        .append(Text.literal(response).formatted(Formatting.WHITE));
                client.inGameHud.getChatHud().addMessage(text);
            }
        });
    }
}
