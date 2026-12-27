# AGENTS.md — 07bank Bridge (RuneLite plugin)

Instructions for any AI coding agent. Read `README.md` first.

- **Scope:** a thin, open-source (BSD-2-Clause) bridge for 07bank (https://07bank.app). All design and AI logic lives in the private `bankmaxxing-studio` repo; keep its internals out of this one.
- **Build and test:** `gradle test build` (JDK 11, Gradle 8.8; CI in `.github/workflows/ci.yml`). RuneLite ships Gson 2.8.5, so avoid newer Gson APIs.
- **Rules:** network calls only on an explicit click; send only item id, name, quantity, bank tag tabs and the random account ID; back up before writing tags; write only the changes sent, and skip a tab that changed in game since the last sync; no paywall or login wall.
- **Names:** players see "07bank Bridge". Java packages and classes keep `bankmaxxing`. Studio help text quotes the plugin name and button labels, so change both together.
- **Addresses:** the default server URL is https://07bank.app. RuneLite saves setting defaults into the player's profile, so earlier installs still call the old `run.app` address, which must keep serving.
- **Layouts:** built-in bank tags read `banktags.layout_<tag>`; the Bank Tag Layouts Hub plugin shows a built-in layout when a tab has one.
- **Accounts:** the random ID is stored in RuneLite's per-account settings (`accountId`). A cached bank belongs to one account and is dropped when the account changes. Tag tabs themselves belong to the RuneLite profile, so accounts on one profile share them.
- **Status:** Sync, Send, Apply and Undo tried in game by the owner on 2026-12-27. Not on the Plugin Hub yet.
- **Git:** work on a side branch. Do not push to `main` unless the owner asks for it.
