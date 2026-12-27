# 07bank Bridge (RuneLite Plugin)

Optional open-source RuneLite bridge plugin for **[07bank](https://07bank.app)**, formerly BankMaxxing.

All layout design, visual 8-column editing, and AI assistance live on the 07bank website. This plugin is intentionally minimal and auditable so you can sync your bank and apply finished **Bank Tags** and their layouts cleanly without copy-pasting strings.

## What This Plugin Does

1. **Read-Only Item Scan:** Caches your bank's unique item IDs, names, and quantities locally when you open your bank in-game. Sync and copy add what you are wearing and carrying at that moment.
2. **Explicit 1-Click Sync:** When you click **1. Sync Bank to 07bank**, sends that list and your bank tag tabs (names, icons and layouts, from RuneLite's built-in Bank Tags or the Bank Tag Layouts Hub plugin) to your 6-character Pair Code session.
3. **Pull & Apply with Auto-Backup:** When you click **3. Pull & Apply Layouts** with your bank closed, previews every tab, saves a local JSON backup in `~/.runelite/07bank-backups/`, and writes your tabs via RuneLite's `ConfigManager`.
4. **Restore & Offline TSV:** Restore your previous tag setup anytime (backups made under the old name are still found), or copy the same item list as TSV to your clipboard without touching the network.

## Layouts and Your Own Tabs

* Layouts are written for RuneLite's built-in **Bank Tags** plugin, so no Hub plugin is needed. The **Bank Tag Layouts** Hub plugin shows the same layouts.
* A tag tab you have synced to 07bank is updated in place when you pull it back. A tab that was never synced is not overwritten: a pulled tab with the same name is added as `name_2`.
* Pulling a tab again removes the tags of items that were taken out of it on 07bank. Tags you added since the last sync or pull stay, and their items are placed below the design.
* **Replace Existing Tabs on Apply** (off by default) deletes your tag tabs first.

## Privacy & RuneLite Compliance

* **Zero background telemetry:** Network calls run *only* when you explicitly click **Sync** or **Pull**.
* **Minimal payload:** Only `itemId`, `name`, `quantity` and your bank tag tabs are sent — never your RSN, account hash, world, or chat logs.
* **100% Free & Open Source:** No paywalls, no login walls inside RuneLite, and no API keys required.

## Building & Testing

```bash
./gradlew build   # compile and test
./gradlew run     # start a RuneLite development client with the plugin loaded
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. You need JDK 11. To log in with a Jagex account, follow RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) page.
