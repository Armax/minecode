# MineCode

A Minecraft Fabric mod that lets you chat with Claude Code directly from the Minecraft chat.

Press **TAB** to switch between normal chat and Claude mode, type a prompt, press **Enter**, and keep playing while Claude works in the background. Responses stream into chat in real-time — you can watch Claude read files, run commands, and write code while you mine diamonds.

## Requirements

- Minecraft **1.20.4** with Fabric
- Java **17+**
- [Claude Code CLI](https://docs.anthropic.com/en/docs/claude-code) installed and authenticated

## Build & Run

```bash
./gradlew build        # Compile the mod
./gradlew runClient    # Launch Minecraft with MineCode loaded
```

Claude CLI logs are visible in the terminal where `runClient` is running.

## Usage

1. Open chat (**T**)
2. Press **TAB** — indicator switches to gold **CLAUDE MODE**
3. Type a prompt and press **Enter**
4. Responses stream in with a gold `[Claude]` prefix; tool calls appear in yellow italic
5. Press **TAB** again to return to normal chat

### Commands (in Claude mode)

| Command | Description |
|---|---|
| `!cd <path>` | Set Claude's working directory |
| `!pwd` | Show current working directory |
| `!reset` | Reset conversation session |
| `!help` | List all commands |

## How It Works

- **Mixin into ChatScreen** intercepts TAB to toggle mode and renders the mode indicator
- **Chat messages** in Claude mode are intercepted before reaching the server and sent to the Claude CLI subprocess
- **`claude -p` with `--output-format stream-json`** streams responses as newline-delimited JSON events
- **Async execution** on a background thread; responses are queued and drained on the client tick
- **Session continuity** via `--continue` preserves conversation context across messages
