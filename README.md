# BankMaxxing Bridge (RuneLite Plugin)

Optional open-source RuneLite bridge plugin for **[BankMaxxing Web Studio](https://07bank.app)**.

All layout design, visual 8-column editing, and AI assistance live in the BankMaxxing Web Studio. This plugin is intentionally minimal and auditable so you can sync your bank and apply finished **Bank Tags** & **Bank Tag Layouts** cleanly without copy-pasting strings.

## What This Plugin Does

1. **Read-Only Bank Scan:** Caches your bank's unique item IDs, names, and quantities locally when you open your bank in-game.
2. **Explicit 1-Click Sync:** When you click **1. Sync Bank to Studio**, sends your item list and your existing bank tag tabs (names, icons and layouts, from RuneLite's built-in Bank Tags or the Bank Tag Layouts Hub plugin) to your 6-character Pair Code session.
3. **Pull & Apply with Auto-Backup:** When you click **3. Pull & Apply Layouts**, previews every tab, saves a local JSON backup in `~/.runelite/bankmaxxing-backups/`, and writes your tabs via RuneLite's `ConfigManager`.
4. **1-Click Restore & Offline TSV:** Restore your previous tag setup anytime, or copy your bank TSV to clipboard without touching the network.

## Privacy & RuneLite Compliance

* **Zero background telemetry:** Network calls run *only* when you explicitly click **Sync** or **Pull**.
* **Minimal payload:** Only `itemId`, `name`, `quantity` and your bank tag tabs are sent — never your RSN, account hash, world, or chat logs.
* **100% Free & Open Source:** No paywalls, no login walls inside RuneLite, and no API keys required.

## Building & Testing

```bash
gradle test build
```
