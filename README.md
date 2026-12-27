<p align="center">
  <a href="https://07bank.app"><img src="docs/readme-hero-banner.png" alt="07bank: zero bankstanding, pure tick efficiency" width="100%" /></a>
</p>

<h1 align="center">07bank Bridge</h1>

<p align="center">
  <strong>Ask for a boss tab. Get it in RuneLite.</strong><br />
  The free RuneLite plugin that connects your Bank Tags to <a href="https://07bank.app">07bank.app</a>.
</p>

<p align="center">
  <a href="https://07bank.app"><img src="https://img.shields.io/badge/Open-07bank.app-ff981f?style=for-the-badge" alt="Open 07bank.app" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-BSD--2--Clause-463d32?style=for-the-badge" alt="BSD-2-Clause License" /></a>
  <img src="https://img.shields.io/badge/Price-Free-2e7d32?style=for-the-badge" alt="Free" />
</p>

<p align="center">
  <img src="docs/demo.gif" alt="Asking Banker AI for a Tombs of Amascut tab on 07bank, then sending it to RuneLite" width="100%" />
</p>
<p align="center"><sub>07bank with a demo bank. Waiting times are shortened.</sub></p>

## How it works

<table>
  <tr>
    <td width="42%" valign="top"><img src="docs/plugin-panel.png" alt="The 07bank Bridge panel in RuneLite" width="100%" /></td>
    <td valign="top">
      <p><strong>1. Sync</strong><br />Open your bank once, then click <strong>Sync and open 07bank</strong>. Your items and tag tabs open in the browser, already connected.</p>
      <p><strong>2. Edit</strong><br />Ask Banker AI for a tab, or drag items yourself. New tabs start as drafts. <strong>Send</strong> hands over only what you changed.</p>
      <p><strong>3. Apply</strong><br />Close your bank and click <strong>Apply changes from 07bank</strong>. You see what will change, a backup is saved, and your tabs are updated.</p>
      <p>Not happy? <strong>Undo last apply</strong> puts everything back.</p>
    </td>
  </tr>
</table>

## Tabs built from the gear you own

<p align="center">
  <img src="docs/boss-tab.png" alt="A Tombs of Amascut tab with melee, ranged, magic, utility and supply zones" width="70%" />
</p>

One block per combat style, laid out like the equipment screen, with switches and supplies beside it. Move anything you like before you send it.

## Your own tabs are safe

- **Only what you changed is written.** All other tabs stay exactly as they are.
- **Changes made in game win.** If a tab changed in game since your last sync, it is skipped. Sync again and 07bank shows both versions to choose from.
- **Nothing is overwritten by name.** A new tab never replaces one you made in game with the same name.
- **There is always a way back.** Every apply saves a backup first, and **Backups...** lists the last 10. They are in `~/.runelite/plugin-data/07bank-bridge/`.

Tabs are written for RuneLite's built-in **Bank Tags** plugin, so you need no other plugin. **Bank Tag Layouts** shows the same layouts.

## Privacy

| Sent when you click Sync or Apply | Never sent |
| --- | --- |
| Item IDs, names and quantities (bank, worn and carried) | Your character name |
| Your bank tag tabs | Your login or RuneLite's account hash |
| A random ID that keeps your accounts apart | Your world or chat |

- The plugin never contacts 07bank in the background.
- As with any website, the server also sees your IP address.
- Synced data is deleted after about 30 days without use, or at once with **Delete all my data** on the website. See the [privacy page](https://07bank.app/privacy).
- The code at the bottom of the panel opens your bank on another computer or phone. Anyone who has it can see your items and tabs, so keep it to yourself.

## Install

07bank Bridge is not on the RuneLite Plugin Hub yet. Until then, you can paste your bank on [07bank.app](https://07bank.app) without the plugin, or build it yourself:

```bash
./gradlew run     # start a RuneLite development client with the plugin loaded
./gradlew build   # compile and test
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. You need JDK 11. To log in with a Jagex account, follow RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) page.

## Help

Found a bug or have an idea? [Open an issue](https://github.com/FancyToe/osrs-bankmaxxing/issues). Issues are public, so leave out your connection code.

## Credits

Boss gear suggestions on 07bank use data from the [OSRS Wiki](https://oldschool.runescape.wiki), CC BY-NC-SA 3.0.

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.
