# Bank Tag Architect (RuneLite Plugin)

AI-powered OSRS **Bank Tag Layout** generator for RuneLite. Scans your real bank in-client and uses your chosen LLM (**OpenAI**, **Anthropic Claude**, **Google Gemini**, **OpenRouter**, or **local Ollama**) to generate optimal equipped-silhouette boss, activity, and 100%-coverage storage tabs directly into `Bank Tags` + `Bank Tag Layouts`.

## Features
- **Live Bank Scanner**: Automatically captures `(itemId, name, quantity)` when you open your bank (skipping empty placeholders).
- **Multi-Provider BYOK + Local Ollama**: Plug in your own API key (stored locally with `secret = true`) or run 100% locally with Ollama.
- **Equipped Paper-Doll + ZigZag Layouts**: Formats PvM and skilling-activity tabs with worn gear on the left (`Cols 0–2`), a blank spacer (`Col 3`), switches/teleports/Rune Pouch on the right (`Cols 4–7`), and ZigZag supplies underneath.
- **Strict Validation**: Strips any hallucinated/unowned item IDs, prevents slot collisions, and sanitizes RuneLite tag names before writing.
- **1-Click Backup & Restore**: Saves timestamped JSON snapshots to `~/.runelite/bank-tag-architect-backups/` before applying any changes.
- **Direct Config Application + Import String Export**: Writes straight to RuneLite's `banktags` and `banktaglayouts` config groups, and lets you copy standard `banktaglayoutsplugin:...` strings to your clipboard.

## Running Locally
1. Open the `bank-tag-architect` folder in IntelliJ IDEA (or use Gradle CLI with JDK 11+).
2. Run unit tests:
   ```bash
   gradle test
   ```
3. Launch a RuneLite dev client with the plugin loaded:
   - Run `com.banktagarchitect.BankTagArchitectPluginTest` in IntelliJ (with `-ea` VM options).
4. In RuneLite, open **Bank Tag Architect** in the right sidebar, configure your LLM provider in plugin settings, open your bank to scan, check your bosses/activities, and click **Generate & Apply Layouts**.
