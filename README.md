<p align="center">
  <img src="docs/readme-hero-banner.png" alt="07bank — Zero bankstanding. Pure tick efficiency." width="100%" />
</p>

<h1 align="center">07bank Bridge (RuneLite Plugin)</h1>

<p align="center">
  <a href="https://07bank.app"><img src="https://img.shields.io/badge/Web%20Studio-07bank.app-ff981f?style=for-the-badge" alt="07bank.app" /></a>
  <img src="https://img.shields.io/badge/License-BSD--2--Clause-463d32?style=for-the-badge" alt="BSD-2-Clause License" />
  <img src="https://img.shields.io/badge/RuneLite-Java%2011-2e7d32?style=for-the-badge" alt="RuneLite Java 11" />
</p>

<p align="center">
  Optional open-source RuneLite bridge plugin for <strong><a href="https://07bank.app">07bank</a></strong>, formerly BankMaxxing.<br />
  All layout design, visual 8-column editing, and AI assistance live on the 07bank website. This plugin is intentionally minimal and auditable so you can sync your bank and apply finished <strong>Bank Tags</strong> and their layouts cleanly without copy-pasting strings.
</p>

---

## What This Plugin Does

<p align="center">
  <img src="docs/07bank-workflow.gif" alt="07bank 3-step RuneLite workflow" width="90%" />
</p>

1. **Sync and open 07bank:** sends your items (bank, worn and carried) and your bank tag tabs, then opens 07bank already connected. Tabs come from RuneLite's built-in Bank Tags or the Bank Tag Layouts Hub plugin, in their in-game order. You must be logged in, and the plugin knows your bank once you have opened it.
2. **Edit on the website:** your in-game tabs are under **In RuneLite**. Anything new starts in **Drafts** and never reaches the game unless you add it. **Send** hands over only what you changed.
3. **Apply changes from 07bank:** with your bank closed, lists the tabs that will be updated, added and removed, and asks once. It saves a backup in `~/.runelite/plugin-data/07bank-bridge/`, writes the changes through RuneLite's `ConfigManager`, and syncs again so the website shows what is in game.
4. **Undo last apply** and **Backups...:** go back to how your tabs were before the last apply, or to one of the last 10 backups. **Copy bank** copies your item list as text without touching the network.

To use 07bank on another computer or phone, enter the code at the bottom of the plugin panel there. Treat it like a link to your bank: anyone who has it can see your items and tabs.

## Your Own Tabs Are Safe

* Only the tabs you changed on 07bank are written. All others stay exactly as they are.
* A tab that changed in game since your last sync is skipped. Sync again, and 07bank shows both versions to choose from.
* A new tab never overwrites one you made in game under the same name.
* Tags you added in game since the last sync stay, and their items are placed below the design.
* Layouts are written for RuneLite's built-in **Bank Tags** plugin, so no Hub plugin is needed. The **Bank Tag Layouts** Hub plugin shows the same layouts.

## Privacy & RuneLite Compliance

* **Zero background telemetry:** Network calls run *only* when you click **Sync** or **Apply**.
* **Minimal payload:** `itemId`, `name`, `quantity`, your bank tag tabs, and a random ID the plugin makes for each of your accounts so their banks stay apart. Never your RSN, RuneLite's account hash, world, or chat logs.
* **You can delete it:** what was synced is deleted after 30 days without use, or at once with **Delete all my data** on the website. See the [privacy page](https://07bank.app/privacy).
* **100% Free & Open Source:** No paywalls, no login walls inside RuneLite, and no API keys required.

## Building & Testing

```bash
./gradlew build   # compile and test
./gradlew run     # start a RuneLite development client with the plugin loaded
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. You need JDK 11. To log in with a Jagex account, follow RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) page.

## Credits

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.
