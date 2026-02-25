package com.minecode.client.claude;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

public class ClaudeChatState {
    private static final ClaudeChatState INSTANCE = new ClaudeChatState();

    private volatile boolean claudeMode = false;
    private volatile boolean thinking = false;
    private final ConcurrentLinkedQueue<String> pendingResponses = new ConcurrentLinkedQueue<>();

    private ClaudeChatState() {}

    public static ClaudeChatState getInstance() {
        return INSTANCE;
    }

    public boolean isClaudeMode() {
        return claudeMode;
    }

    public void toggleMode() {
        claudeMode = !claudeMode;
    }

    public boolean isThinking() {
        return thinking;
    }

    public void setThinking(boolean thinking) {
        this.thinking = thinking;
    }

    public void enqueueResponse(String response) {
        pendingResponses.add(response);
    }

    public void drainResponses(Consumer<String> handler) {
        String response;
        while ((response = pendingResponses.poll()) != null) {
            handler.accept(response);
        }
    }
}
