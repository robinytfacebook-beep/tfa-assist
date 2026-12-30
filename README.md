# TFA Assist

**Dry streaks, gear inspector, and net profit** for **The Fractured Archive (TFA)**. It tracks your KC, supply costs, boss times, and AFK time **per day** (saved to disk between sessions), and lets you inspect the worn gear and lobby messages of pending party applicants.

It starts on its own when you log in. No setup is needed: the lobby, the raid rooms (detected automatically) and all 8 bosses are built in.

## Panel

**Compact card** (default view):
- **Net today** in large text, with `Loot − Costs` underneath.
- **+ Set today's KC goal** button. Once set: `Goal 3/6 KC · 50%`, a progress bar with one mark per KC, `3 KC left ≈ 1:33:16 ≈ +39.4M`, and an **Edit goal** button.
- Six tiles: **KC today**, **Net GP/h**, **Supplies**, **Per KC** (net per KC + average time), **AFK at TFA** (+ GP lost) and **Your dry** (+ team dry).
- While in a raid: `▶ In raid 12:00 · -73k`.

**Applicants tab (Party gear):**
- Automatically opens the **TFA Assist** sidebar on the **Applicants** tab when you open the TFA Party Board (`Applicants` or `Members` tab) or when someone applies to your party, and switches back to **Session** on raid entry.
- Click any applicant's or party member's name chip to switch between their 9 visible worn gear slots (icons, item names, slot/value tooltips, combat level, KC) and their last 5 lobby messages in ascending order (`[0]`–`[4]`).
- Toggle **Auto-open Applicants tab** or preview with **Test applicants** under *Party gear* in plugin settings.

**Details ▸** view:
- Summary, costs by category with game icons (Restores, Brews, Bolts, Ammo, Food, Boosts, Runes, Charges, Deaths), AFK breakdown, KC history (route with official boss times, loot in one line, supplies), dry & purples log, boss records.
- Day selector, **Reset** and **CSV** export. Reset (also available as the *Reset today* switch in the settings) restarts today's KC, net, supplies and history, and keeps your dry streaks, purples, records and today's goal.

## Overlay
In-game box: move it with **Alt + drag**, resize it with **Alt + drag on its edge**. Every line can be toggled: KC, Net, GP/h, Supplies, Per KC, AFK, Goal, Your dry / Team dry, Last KC, Current raid. Option to only show it at TFA.

## Chat
- After each boss: `Ocellus 8:50` or `Ocellus 8:50 · New PB!` (uses the game's official time).
- After each KC: `TFA #4 · 21:16 · +3.9M net · Dry 12 (team 3) · Today: 4 KC, +39.3M`.

## KC progress popup
After each KC, a short popup shows `KC 6 / 15`, the animated goal bar and **"Keep it up, gamer!"** (or **"Goal complete! GG, gamer!"** on the KC that hits the goal). Toggles: *KC progress popup* and *Test KC popup*.

## Goal reminder
After **CLICK HERE TO PLAY**, a short notice appears at the top of the screen: *"Remember to set your daily goal!"*, or your progress if the goal is already set.

## Dry streaks
- **Your dry:** completed KC in a row without a purple **for you**.
- **Team dry:** completed KC in a row without a purple **for anyone** (you included).
- Global: never reset by day or session, only by a purple. Saved immediately (`state.json`).
- Purple log with item, player, dry count and date. **Edit dry** to enter the dry you had before installing the plugin.
- **Purple detection by chest (before opening anything):** TFA chests are NPCs with "mine / not mine" variants visible in the reward vault. The plugin only inspects already-visible vault chest NPCs (no hidden data): if the **unique chest** (north platform, purple braziers) is visible and **none of the normal chests is yours**, the purple is **yours** (whoever gets the unique has no normal chest). Backup: your loot and the game message (`<player> found something special: <item>`, verified). If the player is you, it ends your dry; otherwise only the team dry.

## "BYE DRYS!" celebration
As soon as the plugin sees that the unique chest is yours (it appears a moment after the normal chests; you have no normal chest of your own), before you open anything, a banner animation (bounce, glow, light sweep, crystal shards) shows `Dry 31 → 0` and plays an original sound (`bye-drys.wav`), or your own WAV file. The item name is not shown because the chest has not been opened yet. Use the **Test celebration** switch (Goals & records) or the button in Details → Dry & purples to preview it.

**Custom sound:** turn on **Choose custom sound** (Goals & records) and pick a **WAV** file from your PC (max 5 MB). It is copied to the plugin's RuneLite data directory (`custom-sound.wav`) and *Sound* switches to **Custom**. Set *Sound* back to **Default** to use the built-in sound.

## How it calculates
- **Supplies:** compares inventory + equipment + **rune pouch** when entering the raid with what disappears. Potions are counted by dose. Only items brought from the bank cost GP; supplies given by the raid count as free. Coins, gear and other items are never counted as costs. If many things disappear at once (3+ supply types, more than 20 bolts/arrows or more than 100 runes of one type in the same instant), it is a death or a transfer, not consumption, so it is ignored.
- **Deaths:** items that disappear from your inventory when you die (they go to the retrieval) are **not** counted as costs. What you actually pay is counted: if coins leave your inventory after a death (not through the bank), that amount is added to your costs (Supplies). If no payment is seen and the whole team wipes (the raid ends unfinished within 3 minutes of your death), the **wipe fee** (500k by default, setting *Wipe fee*) is used instead.
- **Loot:** from RuneLite's loot event if available; otherwise items gained after the KC (chest or lobby wheelbarrow, during the loot window).
- **Net GP/h** = net of finished raids ÷ raid time. Shown after **1 hour of raid time** ("in 23 min" before that). Never negative.
- **Per KC** = average net per completed KC (abandoned raids are not mixed in).
- **AFK:** no input for 60 s = AFK. Only AFK **at TFA** (lobby + raid) counts as lost time. Idle for more than 15 min = a break (you left the PC), not AFK. GP lost = AFK at TFA × your net rate.
- **Times:** official game times ("Challenge complete … Duration" and "Total completion time").

## Icon
`icon.png` (48×72) in the repository root is the Plugin Hub icon.

## Data
Stored inside RuneLite's managed plugin directory via the `Filepath` API (`getPluginDirectory()`):
```
<runelite-plugin-dir>/<account id>/
  day-2026-11-29.json   one file per day
  state.json            dry streaks, purple log, boss records
```

## Build and test
Requires JDK 11+. Open the folder in IntelliJ IDEA, wait for Gradle, then run the `run` task (Gradle panel → Tasks → application → run). With a Jagex account, log in through the Jagex account button in the sidebar of the development client.

## Known limitations
- Weapon charges (Blowpipe, Shadow, Sang…) are not counted as costs.
- Dropping a single supply inside the raid counts as consumed.
- Read-only: the plugin never automates anything (Plugin Hub rules).
