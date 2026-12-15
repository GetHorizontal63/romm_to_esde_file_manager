<p align="center">
  <img src="docs/img/logo.png" width="84" alt="RomM Downloader logo: a white game cartridge with a green download arrow">
</p>

<h1 align="center">RomM Downloader</h1>

<p align="center"><b>Browse your RomM library on Android and download games straight into ES-DE style ROM folders.</b></p>

<p align="center"><img src="docs/img/hero.png" alt="The app in portrait on a phone, with a Featured carousel and rows of game tiles, next to the landscape dashboard with a top tab bar and large Featured cards"></p>

<p align="center"><i>Home in portrait (bottom tabs) and landscape (console-style dashboard). The app switches the moment you rotate.</i></p>

It signs in to your own [RomM](https://github.com/rommapp/romm) server, shows your games the way a console dashboard would, and saves each download into the folder your emulation frontend already reads: PSP games land in `ROMs/psp`, SNES games in `ROMs/snes`, and so on. Archives can be unzipped automatically, console by console. Game tracking and RetroAchievements sync back to RomM.

There is no account to create and nothing is sent anywhere except your RomM server (and GitHub, to check for app updates).

Project home: **https://github.com/GetHorizontal63/romm_to_esde_file_manager**

---

## Contents

| | |
|---|---|
| [Quick start](#quick-start) | Install the app and sign in |
| [What you need](#what-you-need) | Server, device, and the folder layout the app uses |
| [The screen at a glance](#screen) | What every button does, in portrait and landscape |
| [Using the app](#steps) | Nine steps, with pictures |
| [Troubleshooting](#troubleshooting) | Fixes for common problems, step by step |
| [Reference](#reference) | Consoles, settings, permissions, building and releasing |

---

<a id="quick-start"></a>

## Quick start

| 1. Download | 2. Install | 3. Sign in |
|---|---|---|
| On your Android device, open<br>**[Releases → latest](https://github.com/GetHorizontal63/romm_to_esde_file_manager/releases/latest)**<br>and download the **`.apk`** file. | Open the downloaded file. If Android asks, allow your browser or file manager to **install unknown apps**, then tap **Install**. | Enter your RomM server address and login, then pick your **ROMs** folder. That's it. |

> [!IMPORTANT]
> The app talks to **your** RomM server. If you're away from home, the server has to be reachable from where you are (same Wi-Fi, a VPN such as Tailscale or WireGuard, or a public HTTPS address). See [Troubleshooting → Can't connect](#ts-connect).

> [!TIP]
> After the first install you never need to visit GitHub again: the app checks for new versions on launch and offers to update itself (see [Step 9](#step-9)).

---

<a id="what-you-need"></a>

## What you need

- **A RomM server**, version 3.x to 5.4 (tested against the 5.4 API), with your games scanned in.
- **A RomM login**: a username and password, or an API client token from RomM's settings.
- **An Android device** running Android 8.0 or newer: phone, tablet, or handheld (Retroid, AYN Odin, Anbernic and similar). It also appears on Android TV home screens, though that hasn't been tested.
- **A ROMs folder** on the device or SD card, such as `Internal/ROMs` or `SD card/ROMs`. If ES-DE is already set up, use the same folder it reads.

**Where each console's games go** (inside the ROMs folder you pick):

| Console | Folder | Unzip by default | | Console | Folder | Unzip by default |
|---|---|:-:|---|---|---|:-:|
| NES | `nes` | | | PS1 | `psx` | ✓ |
| SNES | `snes` | | | PS2 | `ps2` | ✓ |
| Game Boy | `gb` | | | PS3 | `ps3` | ✓ |
| Game Boy Color | `gbc` | | | PSP | `psp` | ✓ |
| Game Boy Advance | `gba` | | | PS Vita | `psvita` | ✓ |
| DS | `nds` | | | Xbox | `xbox` | ✓ |
| 3DS | `n3ds` | ✓ | | Xbox 360 | `xbox360` | ✓ |
| N64 | `n64` | | | Steam | `steam` | |
| GameCube | `gc` | ✓ | | Atari 2600 | `atari2600` | |
| Wii | `wii` | ✓ | | Atari 5200 | `atari5200` | |
| Wii U | `wiiu` | ✓ | | Genesis / Mega Drive | `genesis` | |
| Switch | `switch` | ✓ | | Game Gear | `gamegear` | |
| Switch 2 | `switch-2` | ✓ | | | | |

Folder names match ES-DE's defaults. Cartridge systems keep their `.zip` files because most emulators read zips directly; disc-based systems unzip because their emulators need the `.iso`, `.chd` or similar. Every one of these can be changed per console (see [Step 7](#step-7)).

---

<a id="screen"></a>

## The screen at a glance

### Portrait

<img src="docs/img/tour-home.png" width="400" alt="Home in portrait with numbered callouts">

| # | What it is | What it does |
|:-:|---|---|
| 1 | **Your avatar** | Opens **Profile**. Your RetroAchievements total is shown beside it. |
| 2 | **Refresh** | Reloads Home from the server. |
| 3 | **Search** | Searches every console at once. |
| 4 | **Featured** | A carousel of games released on today's date in past years (anniversaries) and highly rated games. It turns every 7 seconds; swipe to move it yourself. |
| 5 | **Recently added** | The newest games on your server. **Jump back in** appears above it once you've played something. |
| 6 | **ON DEVICE** | This game is already in its console folder on this device. |
| 7 | **3 versions** | Several copies of one game (regions, revisions) are grouped into one tile. You choose which one on the game page. |
| 8 | **ON PS2** | You don't have this version, but the same game is on the device for another console. |
| 9 | **Console row** | A few games from each console that has any. |
| 10 | **See all** | Opens that console's full list. |
| 11 | **Tabs** | **Home**, **Library** (all consoles), **Downloads** and **Profile**. Grey when inactive, white when selected. |

### Landscape

Rotate the device and the layout becomes a console-style dashboard with bigger tiles. The status bar hides; swipe down from the top edge to peek at it.

<img src="docs/img/tour-landscape.png" alt="The landscape dashboard with numbered callouts">

| # | What it is | What it does |
|:-:|---|---|
| 1 | **Your avatar** | Opens **Profile**. |
| 2 | **Tabs** | The same four tabs as the portrait bottom bar, moved to the top. |
| 3 | **Search** | Searches every console. |
| 4 | **Achievements** | Your RetroAchievements total. |
| 5 | **Clock** | The time, since the status bar is hidden. |
| 6 | **Featured cards** | The Featured games as large dashboard cards; scroll sideways for more. |
| 7 | **Console rows** | One row per console, as in portrait. |
| 8 | **See all** | Opens the console's full list. |

---

<a id="steps"></a>

## Using the app

### Step 1: Sign in to RomM

<table><tr>
<td width="320"><img src="docs/img/connect.png" width="300" alt="The sign-in screen with a server address, username and password"></td>
<td>

1. **Server address:** the address you use for RomM in a browser. All of these work:
   - `192.168.1.20:8080` (an IP and port on your home network)
   - `romm.local:8080`
   - `https://romm.example.com`

   If you leave out `http://` or `https://`, the app tries plain `http://`.
2. Choose how to sign in:
   - **Username & password:** your normal RomM login.
   - **API token:** a client token created in RomM. It's handy if you'd rather not store your password on the device.
3. **Allow self-signed certificates:** turn this on **only** if your server uses HTTPS with a certificate you made yourself and the app says the certificate isn't trusted.
4. Press **Sign in**.

Your password or token is encrypted with the device's secure keystore before it's saved.

</td></tr></table>

---

### Step 2: Choose your ROMs folder

<table><tr>
<td width="320"><img src="docs/img/storage.png" width="300" alt="The folder setup screen showing Internal/ROMs and the sub-folder each console will use"></td>
<td>

1. Press **Choose**. Android's folder picker opens.
2. Open your ROMs folder (for example **ROMs** on internal storage, or on the SD card) and press **Use this folder**, then **Allow**.
3. The list underneath shows where each console's games will go, for example `Internal/ROMs/psp`.
4. Press **Continue**.

Sub-folders are created the first time you download a game for that console, so an empty ROMs folder is fine.

> [!NOTE]
> Android won't let apps use the top of internal storage or the **Download** folder itself. Choose or create a folder such as **ROMs**.

</td></tr></table>

---

### Step 3: Browse your library

<table><tr>
<td width="320"><img src="docs/img/library.png" width="300" alt="The library grid with square glass tiles for SNES, PS2 and PSP"></td>
<td>

1. Open the **Library** tab. Every supported console has a square tile, with the controller icon from your RomM server and a game count.
2. Use the filters across the top:
   - **Has games** hides consoles your server has nothing for.
   - **Nintendo**, **Sony**, **Microsoft** and so on show one maker's consoles.
3. Tap a console to open its games.

Consoles marked **Not on server** have no matching platform in RomM. If RomM uses an unusual name for one, you can match it by hand (see [Step 7](#step-7)).

</td></tr></table>

---

### Step 4: Find a game

<img src="docs/img/tour-console.png" width="400" alt="The PSP game list with numbered callouts">

| # | Do this | To… |
|:-:|---|---|
| 1 | Tap **All**, **On device** or **Not on device** | see everything, only what you have, or only what you're missing |
| 2 | Tap **Search** | search within this console |
| 3 | Tap **Sort** | order by **Name**, **Recently added** or **Largest** |
| 4 | Tap **⋮** | **Download all missing** (one copy of every game you don't have yet) or open **Console settings** |
| 5 | Tap **Show** | show the games RomM couldn't identify (see below) |
| 6–8 | Read the tags | **ON DEVICE**, **3 versions** and **ON PS2** mean the same as on Home |

**Unidentified games are hidden.** When RomM can't match a file to IGDB, ScreenScraper or any other metadata source, it has no cover, date or description. Those files are usually homebrew, hacks, bad dumps or oddly named files, so they're left out of Home, console lists and search. The line above the grid says how many were hidden; **Show** brings them back. To always see them, turn on **Profile → Library → Show unidentified games**.

**Search everything:** the magnifier on Home (or in the landscape top bar) searches all consoles at once.

<img src="docs/img/search.png" width="300" alt="Search results for 'quest' showing Puzzle Quest on PSP and Rune Quest II on SNES">

---

### Step 5: Download a game

<img src="docs/img/tour-game.png" width="400" alt="A game page with numbered callouts">

| # | What it is | What it does |
|:-:|---|---|
| 1 | **Title** | The console, name, release year and developer. |
| 2 | **Details** | Size, region, and **On device** once you have it. |
| 3 | **Download** / **Installed** | Downloads the selected version. Once it's on the device, it shows **Installed**. |
| 4 | **Re-download** | Downloads it again, replacing the files on the device. |
| 5 | **Delete** | Removes the files this app saved for the game. Your RomM library isn't touched. |
| 6 | **Saves to** | The exact folder it will go to, and whether it will be unzipped. |
| 7 | **Mark as played now** | Tells RomM you just played it, so it appears in **Jump back in**. |
| 8 | **Versions** | Every copy of this game on this console. Pick one before downloading. The best match is chosen for you: **USA** or **World** first, then Europe, then Japan; betas, prototypes and demos last. |
| 9 | **ON DEVICE** | Marks which version you already have. |
| 10 | **Game tracking** | See [Step 6](#step-6). |

The page takes its colours from the game's box art, or from the console maker's colours when there is no art.

To download:

1. Pick a version under **Versions** if there's more than one.
2. Press **Download** (or **Download this version**).
3. The download runs in the background with a notification. You can leave the app, lock the screen, or queue more games; two download at a time.
4. Follow progress in the **Downloads** tab. Press **✕** on an item to cancel it, or **Clear finished** to tidy the list.

<table><tr>
<td width="320"><img src="docs/img/game-download.png" width="300" alt="A game page for a game not yet on the device, with a green Download button"></td>
<td width="320"><img src="docs/img/downloads.png" width="300" alt="The Downloads tab with three finished downloads"></td>
</tr></table>

**What happens to the file:**

- It's saved as `<name>.part` while downloading and renamed when it's complete, so a frontend never sees a half-finished file.
- If **Unzip** is on for that console and the file is a `.zip` or `.7z`, it's extracted into the console folder, and the archive is deleted afterwards (unless you turned that off).
- Games that RomM stores as a folder of files (multi-disc games, for example) arrive as a single zip and are unzipped the same way.

**Already got it on another console?** The app scans all your console folders and matches games by title. If *Test Drive Unlimited* is in `ROMs/ps2`, the PSP version gets an **ON PS2** tag and its page says *Already on this device for PS2*. You can still download it.

---

<a id="step-6"></a>

### Step 6: Track your games and achievements

<table><tr>
<td width="320"><img src="docs/img/game-tracking.png" width="300" alt="Game tracking controls and achievements on a game page"></td>
<td>

Everything here is saved to your RomM account straight away, so it matches RomM's web interface.

1. **Now playing** and **Backlog:** tap to toggle.
2. **Status:** *Playing / Incomplete*, *Finished*, *100% Completed*, *Retired* or *Never playing*.
3. **Your rating:** 1 to 5 stars.
4. **Difficulty** and **Completion:** drag the sliders.
5. **Achievements:** each achievement with its points, and which ones you've unlocked.

To link RetroAchievements:

1. Open **Profile**.
2. Type your **RetroAchievements username** and press **Save**.
3. Press **Sync achievements** whenever you want RomM to fetch your latest unlocks.

</td></tr></table>

---

<a id="step-7"></a>

### Step 7: Set up a console

<table><tr>
<td width="320"><img src="docs/img/console-settings.png" width="300" alt="PSP console settings: folder name, unzip switches and RomM platform"></td>
<td>

Open a console, press **⋮ → Console settings** (or **Profile → Consoles** and tap one).

| Setting | What it does |
|---|---|
| **Show this console** | Hides the console from Home and Library when off. |
| **Sub-folder inside your ROMs folder** | The folder name, `psp` by default. Change it if your frontend uses another name. |
| **Use a different folder** | Puts this console somewhere else entirely, for example PS2 games on the SD card while everything else stays on internal storage. |
| **Unzip after download** | Extracts `.zip` and `.7z` files. |
| **Delete archive after extracting** | Saves space. Turn it off to keep the original zip too. |
| **Extract into a folder per game** | Puts each game in `psp/<game name>/` instead of directly in `psp/`. Useful for multi-file games. |
| **RomM platform** | Which RomM platform feeds this console. It's matched automatically; **Choose platform** lets you pick one by hand. |

</td></tr></table>

---

### Step 8: Use it in landscape

Turn the device sideways. Every screen adapts:

| Library | Game list |
|---|---|
| <img src="docs/img/landscape-library.png" alt="The library in landscape"> | <img src="docs/img/landscape-console.png" alt="The PSP list in landscape with filters and search inline"> |

The game page splits into two panes, with details and download on the left and tracking on the right:

<img src="docs/img/landscape-game.png" alt="A game page in landscape with two panes">

---

<a id="step-9"></a>

### Step 9: Keep the app up to date

<table><tr>
<td width="320"><img src="docs/img/update-available.png" width="300" alt="The Update available prompt showing version 1.1.0 and what's new"></td>
<td>

Each time the app starts, it asks GitHub whether a newer version has been released. If there is one:

1. A prompt shows the new version number, its size and **What's new**.
2. Choose:
   - **Update** downloads it inside the app.
   - **Later** asks again next time.
   - **Skip this version** stays quiet until an even newer one appears.
3. When it has downloaded, press **Install**. Android asks you to confirm; your settings, login and downloaded games are kept.

The first time, Android will say the app isn't allowed to install updates. Press **Allow installs**, turn on **Allow from this source**, come back, and press **Install**.

To check by hand, open **Profile → App updates → Check for updates**. To stop the automatic check, turn off **Check for updates on launch**.

</td></tr></table>

<img src="docs/img/profile-settings.png" width="300" alt="Profile settings: Show unidentified games, App updates and Check for updates on launch">

---

<a id="troubleshooting"></a>

## Troubleshooting

Find your symptom below and follow the steps in order.

<a id="ts-connect"></a>

### 1. "Can't reach server" or sign-in fails

**Cause:** the device can't reach the address, or the address is missing the port.

1. On the same device, open the address in a browser, for example `http://192.168.1.20:8080`. If RomM's page doesn't load, the app can't reach it either.
2. Check you're on the same network as the server, or that your VPN is connected.
3. Include the port if RomM uses one (`:8080` is common).
4. **"Invalid credentials":** check the username and password by signing in to RomM's web page. With **API token**, make sure the token hasn't been deleted or expired in RomM.
5. **A certificate error on HTTPS:** turn on **Allow self-signed certificates**, but only for your own server.

### 2. A download fails with "has no file to download" or "No files found"

**Cause:** RomM's record of the game says its file is missing, often after files were moved or renamed on the server.

1. The app already works around this: when the normal download is refused, it fetches the game's files one by one instead. Press **Re-download**.
2. If it still fails, open RomM in a browser, go to the platform and run a **scan** so RomM re-checks its files.
3. Still failing? Check the game in RomM's web interface. If it won't download there either, the file really is missing on the server.

### 3. Downloads stay at "Waiting"

1. Open **Downloads**. Only two run at a time; the rest wait their turn.
2. If nothing is moving, check the notification shade for a download notification. If there isn't one, Android may be restricting the app: **Settings → Apps → RomM Downloader → Battery → Unrestricted**.
3. Cancel the stuck item with **✕** and download it again.

### 4. "No folder set" or "Couldn't create …"

**Cause:** the app lost permission to the ROMs folder (for example after the SD card was removed, or app data was cleared).

1. Open **Profile → Storage → ROMs folder → Change**.
2. Pick the same folder again and press **Allow**.

### 5. A game I have shows as missing, or the wrong game shows ON DEVICE

**Cause:** games are matched by title. Unusual file names or very similar titles can confuse it.

1. Make sure the game is in the folder shown under **Saves to** on its page.
2. After copying files in by hand, press **Refresh** on Home or reopen the console list.
3. Matching ignores region tags, disc numbers, punctuation and "The", so *Test Drive Unlimited (USA) (Disc 1).iso* matches *Test Drive Unlimited*. Very short titles (one or two letters) aren't matched across consoles.

### 6. A console says "Not on server" but RomM has it

1. Open the console's settings (**Profile → Consoles**).
2. Under **RomM platform**, press **Choose platform** and pick the right one.

### 7. Games are missing from a console list

1. They may be **unidentified**: look for *N unidentified games hidden* above the grid and press **Show**, or turn on **Profile → Library → Show unidentified games**.
2. Check the **All / On device / Not on device** filter.

### 8. The update prompt never appears, or the update won't install

1. Open **Profile → App updates → Check for updates**. An error message there says what went wrong (usually no internet).
2. **"App not installed" or "conflicts with an existing package":** the new version was built on a different computer and is signed with a different key. Uninstall the app, then install the new APK. You'll need to sign in and choose the ROMs folder again; downloaded games stay where they are.
3. If **Install** does nothing, open **Settings → Apps → Special app access → Install unknown apps → RomM Downloader** and allow it.

> [!NOTE]
> Still stuck? Note the exact error text, your RomM version (shown under your name in **Profile**) and what you pressed, and include them when you ask for help.

---

<a id="reference"></a>

## Reference

### What the app sends where

| Destination | When | What |
|---|---|---|
| Your RomM server | Always | Your login, library requests, downloads, tracking and achievement updates. Covers and console icons load from the server too. |
| api.github.com / github.com | On launch (can be turned off) and when you check by hand | One request for the latest release. If you choose **Update**, the APK download. Nothing about you or your library is sent. |

### RomM features used

| Feature | RomM API |
|---|---|
| Sign in | HTTP Basic (username and password) or Bearer client token; `GET /api/users/me` |
| Server version | `GET /api/heartbeat` |
| Consoles | `GET /api/platforms`; icons from `/assets/platforms/<slug>.svg` / `.ico` |
| Game lists, search, Featured | `GET /api/roms` with `platform_ids`, `search_term`, `order_by`, `released_days` and similar |
| Game details, versions, achievements | `GET /api/roms/{id}` (including `sibling_roms` and RetroAchievements metadata) |
| Downloads | `GET /api/roms/{id}/content/{name}`; fallback per file: `GET /api/roms/{file id}/files/content/{name}` |
| Tracking | `PUT /api/roms/{id}/props` |
| RetroAchievements | `PUT /api/users/{id}` (username), `POST /api/users/{id}/ra/refresh` (sync) |

### Android permissions

| Permission | Why |
|---|---|
| Internet, network state | Talk to RomM and GitHub |
| Notifications | Download progress and "ready" alerts |
| Foreground service (data sync), wake lock | Keep long downloads running with the screen off |
| Install packages | Hand a downloaded update to Android's installer (you always confirm) |
| Folder access | Only the ROMs folder (and any per-console folders) you pick, via Android's folder picker |

### Known limits

- **Popularity:** RomM doesn't publish vote counts, so "acclaimed" in Featured uses the average rating from your metadata sources (80 or more; 90 or more is labelled **Must play**).
- **Featured needs metadata:** games without a release date or rating can't be featured.
- **Steam:** RomM has no Steam icon, so that tile uses its Windows or default icon.
- **Ownership matching** is by title only, so different games with the same name on different consoles will be flagged as the same game.
- **Updates must be signed with the same key.** Release APKs are signed with the debug key of the computer that built them; build every release on the same machine (see below).

<details>
<summary><b>How it works, building and releasing</b> (for developers)</summary>

#### Build

Requires JDK 17+ (Android Studio's bundled `jbr` works) and the Android SDK with platform 36.

```
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`. It's signed with the local debug key so it can be side-loaded.

> On Windows, when the project lives on a network share (`\\server\share\...`), run Gradle from a local folder and point it at the project: `gradlew.bat -p \\server\share\project assembleRelease`. `gradle.properties` turns off file watching, which doesn't work on network shares.

#### Publish with `push.py`

```
python push.py                            # bump patch, build the APK, commit, push, publish a release
python push.py "Fix PSP downloads"        # same; the message goes in the commit and the release notes
python push.py minor "New featured row"   # bump minor (or major, patch, or an exact 1.4.0)
python push.py --no-release "README fix"  # commit and push only: no build, no release
```

- **Every push is a release.** It writes the new `versionCode`/`versionName` to `app/build.gradle.kts`, builds the APK, copies it to `dist/`, commits, tags `v<version>`, and creates a GitHub release with the APK attached. Installed apps then get the update prompt.
- The first release keeps the version already in `app/build.gradle.kts` (1.0.0); every later one bumps it.
- If the build fails, nothing is pushed and the version number is put back. If nothing has changed since the last release, it does nothing.
- It honours `.gitignore` and works around git's "dubious ownership" check on network shares without changing your global git settings.
- If the folder has no `.git`, or its `.git` belongs to a different repository, it connects to this repository without touching your files. An old `.git` is moved to `.git-old-<n>`, so nothing from another project is pushed here.
- It publishes using the GitHub sign-in git already has, or `GITHUB_TOKEN` if set.
- `push.py` itself is git-ignored, like `local.properties` and `dist/`.

#### How the pieces fit

| Area | How |
|---|---|
| UI | Jetpack Compose + Material 3; frosted-glass panels over an animated black and green glow; game pages tinted from the cover with Palette. Orientation switches between bottom tabs and the landscape dashboard. |
| Network | OkHttp; credentials only go to your server's host. Optional trust-all TLS for self-signed servers. JSON parsed leniently so RomM 3.x–5.x shapes all work. |
| Downloads | WorkManager foreground workers (two at a time), Storage Access Framework for folders, Apache Commons Compress for zip and 7z with zip-slip protection. |
| Versions and ownership | Titles are normalised (tags, extension, disc numbers and "The" removed, letters and digits only) to group versions and match games across consoles. |
| Featured | Server-side `released_days` and rating queries, re-checked on the device, ranked with exact-day and round-number anniversaries first. |
| Unidentified | RomM's `is_unidentified` flag, or no metadata IDs at all on older servers. |
| Updates | GitHub's "latest release" API, newest `.apk` asset, downloaded to the app cache and opened with the system installer through a FileProvider. |
| Secrets | Password and token encrypted with an Android Keystore AES-GCM key. |

#### Files

```
app/src/main/java/com/romdownloader/app/
  MainActivity.kt, RommApp.kt     App start-up, shared container, image loader
  data/Consoles.kt                The 24 consoles: ES-DE folders, RomM slugs, unzip defaults
  data/RommApi.kt                 RomM API client
  data/Models.kt                  Lenient JSON models (games, users, achievements)
  data/GameGrouping.kt            Title normalisation, version grouping, ownership
  data/Featured.kt                Anniversary and acclaimed picks
  data/SettingsRepository.kt      Saved settings (DataStore)
  data/Crypto.kt                  Keystore encryption for secrets
  download/DownloadQueue.kt       Queue, progress, cancel, delete
  download/DownloadWorker.kt      The download itself, per-file fallback, unzip
  download/Storage.kt             Folders, device index, zip/7z extraction
  update/Updater.kt               GitHub release check, APK download, install
  ui/AppRoot.kt                   Navigation, tabs, landscape top bar
  ui/screens/                     Home, Library, Console, Game, Search, Downloads, Profile, setup
  ui/components/                  Tiles, buttons, tags, icons, update prompt
  ui/theme/Theme.kt               Colours, glass effect, palettes
docs/img/                         Pictures used in this README
push.py                           Commit, push and release helper (git-ignored)
```

</details>

<p align="center"><sub>RomM Downloader is an independent app for <a href="https://github.com/rommapp/romm">RomM</a> and is not affiliated with the RomM project, ES-DE, or any console maker. Screenshots show demo data.</sub></p>
