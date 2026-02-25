package com.minecode.client.claude;

import com.minecode.MineCode;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ClaudeProcessManager {
    private static final ClaudeProcessManager INSTANCE = new ClaudeProcessManager();
    private static final int TIMEOUT_SECONDS = 120;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MineCode-Worker");
        t.setDaemon(true);
        return t;
    });

    private volatile String sessionId = null;
    private volatile File workingDirectory = null;

    private ClaudeProcessManager() {}

    public static ClaudeProcessManager getInstance() {
        return INSTANCE;
    }

    public void sendMessage(String prompt) {
        ClaudeChatState state = ClaudeChatState.getInstance();
        state.setThinking(true);

        executor.submit(() -> {
            try {
                streamClaudeCli(prompt, state);
            } catch (Exception e) {
                MineCode.LOGGER.error("Claude CLI error", e);
                state.enqueueResponse("\u00a7c[Claude Error] " + e.getMessage());
            } finally {
                state.setThinking(false);
            }
        });
    }

    private void streamClaudeCli(String prompt, ClaudeChatState state) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("claude");

        if (sessionId != null) {
            command.add("--continue");
        }

        command.add("-p");
        command.add(prompt);
        command.add("--output-format");
        command.add("stream-json");
        command.add("--verbose");
        command.add("--dangerously-skip-permissions");

        MineCode.LOGGER.info("Running: claude -p \"{}\" {}", prompt,
                sessionId != null ? "(session: " + sessionId.substring(0, 8) + "...)" : "(new session)");

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.environment().remove("CLAUDECODE");
        pb.environment().remove("CLAUDE_CODE_ENTRYPOINT");

        if (workingDirectory != null) {
            pb.directory(workingDirectory);
        }

        Process process = pb.start();
        process.getOutputStream().close();

        // Read stderr on daemon thread
        Thread stderrThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    System.err.println("[Claude stderr] " + line);
                }
            } catch (Exception e) {
                // Ignore
            }
        }, "MineCode-Stderr");
        stderrThread.setDaemon(true);
        stderrThread.start();

        // Stream stdout line by line — each line is a JSON event
        boolean gotAnyContent = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                List<ClaudeResponseParser.StreamEvent> events = ClaudeResponseParser.parseStreamLine(line);

                for (ClaudeResponseParser.StreamEvent event : events) {
                    switch (event.type()) {
                        case TEXT -> {
                            gotAnyContent = true;
                            for (String chatLine : splitForChat(event.content())) {
                                state.enqueueResponse(chatLine);
                            }
                        }
                        case TOOL_USE -> {
                            gotAnyContent = true;
                            state.enqueueResponse("\u00a7e\u00a7o> " + event.content());
                        }
                        case TOOL_RESULT -> {
                            if (event.content() != null && !event.content().isEmpty()) {
                                state.enqueueResponse("\u00a77  " + event.content());
                            }
                        }
                        case SESSION_ID -> {
                            if (event.sessionId() != null) {
                                sessionId = event.sessionId();
                            }
                        }
                        case ERROR -> {
                            state.enqueueResponse("\u00a7c[Error] " + event.content());
                        }
                        case UNKNOWN -> {}
                    }
                }
            }
        }

        boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            state.enqueueResponse("\u00a7c[Claude Error] Timed out after " + TIMEOUT_SECONDS + "s");
            return;
        }

        int exitCode = process.exitValue();
        if (!gotAnyContent) {
            if (exitCode != 0) {
                state.enqueueResponse("\u00a7c[Claude Error] Process exited with code " + exitCode);
            } else {
                state.enqueueResponse("\u00a7c[Claude Error] Empty response");
            }
        }
    }

    private List<String> splitForChat(String text) {
        List<String> lines = new ArrayList<>();
        String[] parts = text.split("\n");
        for (String part : parts) {
            String trimmed = part.stripTrailing();
            if (trimmed.isEmpty()) continue;
            while (trimmed.length() > 200) {
                int splitAt = trimmed.lastIndexOf(' ', 200);
                if (splitAt <= 0) splitAt = 200;
                lines.add(trimmed.substring(0, splitAt));
                trimmed = trimmed.substring(splitAt).stripLeading();
            }
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    public void setWorkingDirectory(File dir) {
        this.workingDirectory = dir;
        this.sessionId = null;
    }

    public File getWorkingDirectory() {
        return workingDirectory;
    }

    public void resetSession() {
        sessionId = null;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
