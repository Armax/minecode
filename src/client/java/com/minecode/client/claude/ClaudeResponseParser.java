package com.minecode.client.claude;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minecode.MineCode;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses stream-json events from the Claude CLI (--output-format stream-json --verbose).
 *
 * Actual format per line:
 *   {"type":"system","subtype":"init","session_id":"...","cwd":"..."}
 *   {"type":"assistant","message":{"type":"message","content":[{"type":"text","text":"..."},{"type":"tool_use","name":"Write","input":{...}}]},"session_id":"..."}
 *   {"type":"result","subtype":"success","result":"...","session_id":"..."}
 */
public class ClaudeResponseParser {

    public enum EventType { TEXT, TOOL_USE, TOOL_RESULT, SESSION_ID, ERROR, UNKNOWN }

    public record StreamEvent(EventType type, String content, String sessionId) {}

    /**
     * Parse one line of stream-json. May return multiple events (one assistant message
     * can contain both text and tool_use content blocks), so we return a list.
     */
    public static List<StreamEvent> parseStreamLine(String jsonLine) {
        List<StreamEvent> events = new ArrayList<>();
        try {
            JsonElement element = JsonParser.parseString(jsonLine);
            if (!element.isJsonObject()) {
                return events;
            }

            JsonObject obj = element.getAsJsonObject();
            String type = obj.has("type") ? obj.get("type").getAsString() : "";
            String sid = extractSessionId(obj);

            switch (type) {
                case "system": {
                    if (sid != null) {
                        events.add(new StreamEvent(EventType.SESSION_ID, null, sid));
                    }
                    break;
                }

                case "assistant": {
                    // Capture session_id from assistant events too
                    if (sid != null) {
                        events.add(new StreamEvent(EventType.SESSION_ID, null, sid));
                    }

                    if (!obj.has("message") || !obj.get("message").isJsonObject()) break;
                    JsonObject message = obj.getAsJsonObject("message");

                    // Content is an array: message.content[{type:"text",text:"..."}, {type:"tool_use",...}]
                    if (!message.has("content") || !message.get("content").isJsonArray()) break;
                    JsonArray contentArray = message.getAsJsonArray("content");

                    for (JsonElement item : contentArray) {
                        if (!item.isJsonObject()) continue;
                        JsonObject block = item.getAsJsonObject();
                        String blockType = block.has("type") ? block.get("type").getAsString() : "";

                        if ("text".equals(blockType)) {
                            String text = block.has("text") ? block.get("text").getAsString() : "";
                            if (!text.isBlank()) {
                                events.add(new StreamEvent(EventType.TEXT, text.strip(), null));
                            }
                        } else if ("tool_use".equals(blockType)) {
                            String toolName = block.has("name") ? block.get("name").getAsString() : "unknown";
                            String desc = formatToolUse(toolName, block);
                            events.add(new StreamEvent(EventType.TOOL_USE, desc, null));
                        }
                    }
                    break;
                }

                case "tool": {
                    String content = "";
                    if (obj.has("content")) {
                        content = obj.get("content").getAsString();
                        if (content.length() > 150) {
                            content = content.substring(0, 147) + "...";
                        }
                    }
                    if (!content.isEmpty()) {
                        events.add(new StreamEvent(EventType.TOOL_RESULT, content, null));
                    }
                    break;
                }

                case "result": {
                    if (sid != null) {
                        events.add(new StreamEvent(EventType.SESSION_ID, null, sid));
                    }
                    if (obj.has("subtype") && "error".equals(obj.get("subtype").getAsString())) {
                        String error = obj.has("error") ? obj.get("error").getAsString() : "Unknown error";
                        events.add(new StreamEvent(EventType.ERROR, error, null));
                    }
                    // We don't re-emit the result text — it was already streamed via assistant events
                    break;
                }
            }
        } catch (Exception e) {
            MineCode.LOGGER.debug("Failed to parse stream event: {}", jsonLine, e);
        }
        return events;
    }

    private static String formatToolUse(String toolName, JsonObject block) {
        if (!block.has("input") || !block.get("input").isJsonObject()) {
            return toolName;
        }
        JsonObject input = block.getAsJsonObject("input");

        return switch (toolName) {
            case "Write" -> {
                String path = input.has("file_path") ? input.get("file_path").getAsString() : "";
                yield "Write " + shortenPath(path);
            }
            case "Edit" -> {
                String path = input.has("file_path") ? input.get("file_path").getAsString() : "";
                yield "Edit " + shortenPath(path);
            }
            case "Read" -> {
                String path = input.has("file_path") ? input.get("file_path").getAsString() : "";
                yield "Read " + shortenPath(path);
            }
            case "Bash" -> {
                String cmd = input.has("command") ? input.get("command").getAsString() : "";
                if (cmd.length() > 60) cmd = cmd.substring(0, 57) + "...";
                yield "$ " + cmd;
            }
            case "Glob" -> {
                String pattern = input.has("pattern") ? input.get("pattern").getAsString() : "";
                yield "Glob " + pattern;
            }
            case "Grep" -> {
                String pattern = input.has("pattern") ? input.get("pattern").getAsString() : "";
                yield "Grep " + pattern;
            }
            default -> toolName;
        };
    }

    private static String shortenPath(String path) {
        if (path.length() <= 50) return path;
        int lastSlash = path.lastIndexOf('/');
        if (lastSlash > 0) {
            return "..." + path.substring(lastSlash);
        }
        return path;
    }

    private static String extractSessionId(JsonObject obj) {
        if (obj.has("session_id") && !obj.get("session_id").isJsonNull()) {
            return obj.get("session_id").getAsString();
        }
        return null;
    }
}
