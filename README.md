# CyberR41nHUD

A cyberpunk info wall for an Android TV's screensaver. A neon city (three
[backgrounds](#backgrounds) to choose from) sits behind a tactical HUD showing:

- an analog glyph-ring clock
- the time and date
- the weather (°C large, °F small)
- your teams' scores (NFL, MLB, NWSL)
- your security cameras, one snapshot at a time

It runs only while the screensaver is showing: no background service, nothing at boot.

It was built alongside the [Clean Your TV](https://github.com/Gathin23/cleanyourtv) launcher and
declares that launcher's [module card](https://github.com/Gathin23/cleanyourtv/blob/main/docs/modules.md),
so there it shows as a card on Home. On any other Android TV home it is an ordinary app with a Preview
button.

![CyberR41nHUD at night, captured on an Android TV emulator](screenshot.jpg)

- Package: `io.github.scottbatemanaz.cyberr41nhud`
- Author: [@ScottBatemanAZ](https://github.com/ScottBatemanAZ)
- Tested on: Sony BRAVIA VH1 (`BRAVIA_VH1_UC`, Android TV 12, API 31, 1 GB-class MediaTek SoC)
- Needs OpenGL ES 3.0 for Neo-Seattle. Measured on that TV: 31 ms a frame at 1080p, so it drops itself to 810p
  (19 ms) after about two seconds and holds 30 frames a second. Its textures take about 35 MB of graphics
  memory at night and 45 MB by day, on top of the app's own 50 MB. The still backgrounds need no OpenGL ES 3.0.

## What is on screen

| Panel | Shows | Without data |
|---|---|---|
| **T-STAMP** | Time (12-hour) and date, from the TV's clock | — |
| **Clock** | Glyph ring turning backwards once per 90 s, dashed ring forwards once per 60 s, edge-lit hour and minute blades, amber second dot | — |
| **ATMOS · *city*** | Temperature in °C (large) and °F, conditions, wind (compass + km/h). An amber warning line such as `⚠ HEAVY RAIN · 6 PM` when heavy rain, heavy snow or a storm is forecast within 6 hours | `--°C --°F AWAITING FEED` |
| **ENGAGEMENTS** | One row per team (see [Score rules](#score-rules)), five rows at a time | `AWAITING FEED`, or `NO TEAMS SET` until you add some |
| **NET STATUS** | TV model, link (`WIFI · -41 dBm` or `ETHERNET`), feed counts, time since the oldest successful update | `SYNC PENDING` |
| **Camera** | `OPTIC 01 · NAME`, the latest snapshot, a blinking `LIVE`; the next camera every 30 s | `NO SIGNAL` for a camera that has not answered yet; a camera that stops answering keeps its own last frame, dimmed under `SIGNAL LOST` |
| **Signs** | Three neon signs that fail at random: a letter blinks, the sign stutters, one character dies for a few seconds, or the whole sign browns out | — |
| **Rain** | Follows the real weather, from drizzle up to a downpour; snow drifts instead of falling | See [Backgrounds](#backgrounds) |

**Day and night** switch at your local sunrise and sunset (from the weather feed, or 07:00 to 18:00
before the first one).

- **Night:** dark sky, lit windows and neon.
- **Day:** hazy amber light. The signs are dimmed, the rain is lighter, and the HUD
  glass is darker so the text stays readable.

The change is a cross-fade.

If the TV's **Remove animations** setting is on, the rings stop, the signs stay lit and the whole
city holds still. The clock and the data keep updating.

### Backgrounds

Open the app on the TV and press OK on **Background** to step through them. The screensaver uses the one shown.

| Background | What it is | In dry weather |
|---|---|---|
| **Neo-Seattle** (default) | The live city from a rooftop parking deck: Space Needle, cranes, an LED wall with a blinking eye, air traffic, steam, searchlights, a carbon-black Viper, and lightning in a downpour | Drizzle |
| **Street** | A rendered street canyon, wet and hazy, with shopfronts and parked cars | Nothing falls |
| **Skyline** | The first version: a simple skyline drawn in code. The lightest on the TV | Drizzle |

## Data sources and privacy

| What | From | How often | Account or key |
|---|---|---|---|
| Weather, sunrise and sunset | [Open-Meteo](https://open-meteo.com/) forecast API | every 15 min | none |
| MLB schedules, scores, opening day | MLB Stats API (`statsapi.mlb.com`), regular season and postseason only: spring training and exhibitions are skipped | every 10 min | none |
| NFL and NWSL schedules and scores | ESPN's public site API (`site.api.espn.com`): each team's schedule, plus the league scoreboards from yesterday to a week ahead, which carry live games and playoff games the schedules leave out | every 10 min | none |
| Camera snapshots | your own cameras or NVR, on your LAN | one camera every 30 s, on its own thread | your camera login |

- **Fetching:** happens only while the screensaver or the preview is on screen, and stops the moment it
  closes.
- **When a fetch fails:** the last good value stays on screen with its age under `SYNC`, and that feed
  is tried again after one minute instead of waiting its full interval.
- **Between sessions:** the last good weather and scores are kept in the app's private storage, so a
  screensaver that starts while the network is down shows them, with their age, rather than
  placeholders. Camera pictures are never stored.
- **ESPN's API is unofficial**, so ESPN can change it without notice. Everything that reads it is in one
  class, [`EspnSource.java`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/scores/EspnSource.java),
  and a single event it describes oddly is skipped rather than breaking the panel.
- **Scores and schedules** belong to MLB Advanced Media and ESPN. This app shows them for personal use
  and stores nothing beyond the last screen.
- **No telemetry, no ads, no analytics.** Nothing is sent anywhere except the requests above.

### Permissions

| Permission | Why |
|---|---|
| `INTERNET` | The four sources above |
| `ACCESS_NETWORK_STATE` | NET STATUS shows whether the link is Wi-Fi or Ethernet |
| `ACCESS_WIFI_STATE` | NET STATUS shows the Wi-Fi signal strength |

No location permission is requested. That is why the network *name* is not shown: Android 10 and later
only reveal it to apps that hold location.

### Camera passwords

Camera snapshot URLs usually carry a login, and the app handles it as follows:

- **Plain `http://` only on your own network.** It is allowed only to private addresses (192.168.x.x,
  10.x.x.x, 172.16–31.x.x, link-local, loopback). `Net.requireSafeScheme` refuses plain `http` to any
  public address, so a login in a URL never crosses the internet unencrypted.
- **Where the configuration lives:** in the app's private storage on the TV.
- **Who can change it:** the configuration can only be sent from a computer over ADB. The import screen
  requires `WRITE_SECURE_SETTINGS`, which ordinary apps do not hold.
- **Use a view-only user.** Create one on your NVR (on Reolink: Settings → User Management → Add User,
  level *User*), and never give the screensaver your admin password.
- **Keep your configuration file out of any repository.**

## Requirements

- An Android TV or Google TV with Android 8.0 or later (API 26+). Tested on Android TV 12.
- To build: JDK 17 and Android SDK platform 34.
- To install and configure: Google's `adb` (Android SDK platform-tools) and network debugging on the TV
  (Settings → Device Preferences → About → press Build seven times, then Developer options →
  Network debugging or USB debugging, depending on the TV).

## Build and install

```bash
./gradlew assembleRelease            # Windows: .\gradlew.bat assembleRelease
adb connect 192.168.1.50:5555        # accept the debugging prompt on the TV the first time
adb -s 192.168.1.50:5555 install -r app/build/outputs/apk/release/app-release.apk
```

If Gradle cannot find the SDK, put `sdk.dir=C:/path/to/Android/Sdk` (forward slashes) in
`local.properties`.

If `adb install` hangs on Android 14, the TV is waiting for an on-screen confirmation. Push the APK and
install it from the shell instead:

```bash
adb -s 192.168.1.50:5555 push app/build/outputs/apk/release/app-release.apk /data/local/tmp/hud.apk
adb -s 192.168.1.50:5555 shell pm install -r /data/local/tmp/hud.apk
```

On the Clean Your TV launcher, press Home: it asks once whether to show the card.

## Configure

Until you send your own configuration, the app shows New York weather, no teams (`NO TEAMS SET`) and no
cameras ([`default_config.json`](app/src/main/assets/default_config.json)). Write your own file, keep it
out of any repository, and send it with [PowerShell](https://aka.ms/powershell) (Windows, macOS or
Linux):

```powershell
./configure.ps1 -TvHost 192.168.1.50 -Config ~/cyberr41nhud.json
```

The script:

1. checks the file is valid JSON
2. connects with `adb` and sends it to the TV, which shows `CONFIG LOADED` (with the team and camera
   counts) or the reason it was rejected. The TV rejects an unknown time zone, an unknown league, or a
   `city` without `lat` and `lon`, so a typo can never stop the screensaver from starting. The reason
   shown never repeats the file's contents, so a camera password never appears on screen.
3. makes CyberR41nHUD the screensaver

Add `-NoScreensaver` to skip step 3, or `-Adb <path>` if `adb` is not on your PATH. Run it again
whenever you change the file.

Without PowerShell, the same from a shell:

```bash
adb -s 192.168.1.50:5555 shell am start -n io.github.scottbatemanaz.cyberr41nhud/.ImportActivity \
    --es cfg "$(base64 < ~/cyberr41nhud.json | tr -d '\n')"
adb -s 192.168.1.50:5555 shell settings put secure screensaver_components io.github.scottbatemanaz.cyberr41nhud/.HudDream
```

### The file

```json
{
  "city": { "label": "CHICAGO", "lat": 41.8781, "lon": -87.6298, "zone": "America/Chicago" },
  "teams": [
    { "league": "NFL",  "name": "BEARS",   "key": "chi", "pinned": true },
    { "league": "NFL",  "name": "LIONS",   "key": "det" },
    { "league": "MLB",  "name": "CUBS",    "key": "112" },
    { "league": "NWSL", "name": "STARS",   "key": "Chicago Stars FC" }
  ],
  "reolink": {
    "host": "192.168.1.20", "user": "viewer", "password": "…",
    "channels": [[0, "DRIVEWAY"], [1, "BACKYARD"]]
  },
  "cameras": [
    { "name": "PORCH", "url": "http://192.168.1.30:5000/api/porch/latest.jpg" }
  ],
  "cameraSeconds": 30
}
```

| Key | Meaning |
|---|---|
| `city.label` | Printed in the ATMOS header, upper case reads best |
| `city.lat`, `city.lon` | Where the weather is for (required when `city` is given) |
| `city.zone` | IANA time zone for game times and sunrise/sunset, e.g. `America/Chicago` |
| `teams` | In display order. Leagues stay in the order they first appear |
| `teams[].league` | `NFL`, `MLB` or `NWSL` |
| `teams[].name` | What the row prints, e.g. `BEARS` |
| `teams[].key` | **NFL:** ESPN's team abbreviation (`chi`, `det`, `bal`, as in `espn.com/nfl/team/_/name/chi`). **MLB:** the Stats API team id (Cubs `112`, Rockies `115`, Tigers `116`; all at `statsapi.mlb.com/api/v1/teams?sportId=1`). **NWSL:** the club's name as ESPN writes it (`Chicago Stars FC`, `Gotham FC`, `Seattle Reign FC`) |
| `teams[].pinned` | Set on the **first** team to keep its row on top while the rest page in fours every 15 s (only the first team's flag counts) |
| `reolink` | Shorthand for a Reolink NVR or camera: one snapshot URL per `[channel, name]`. Channels count from 0 |
| `cameras` | Any other camera, as a name and a snapshot URL that returns a JPEG. They come first, then the Reolink ones |
| `cameraSeconds` | Seconds per camera; default 30 (at least 5) |

Cameras:

- **Reolink NVRs** are tested. Reolink's `cmd=Snap` API answers a wrong password or an offline channel
  with a JSON error rather than a picture, and the tile shows `SIGNAL LOST` for it.
- **Other cameras** work if their snapshot URL needs no login, or takes the login in the query string.
  [Frigate](https://frigate.video/)'s `http://<host>:5000/api/<camera>/latest.jpg` is one example.
- **Not supported:** cameras that need HTTP digest authentication, or a cloud login (Ring, Nest,
  Blink, Wyze).

Leave indoor cameras out of a screensaver in a shared room.

### Score rules

Each team gets one row:

1. **A live game** shows the live score and `LIVE`.
2. **Otherwise, a game that finished in the last 36 hours** shows the final: `BEARS 24 – 17 PACKERS ·
   FINAL` (`FT` for NWSL).
3. **Otherwise, the next game** shows its kickoff in the configured zone: `NEXT · SUN 12:00 PM`.
4. **If no team in a league has any of those** (between seasons, or the next game is more than 60 days
   away), the league folds into one row:
   - MLB: `OPENING DAY · MAR 25`
   - NWSL or NFL: `SEASON · MAR 2027` when the next game is already published, otherwise `OFF-SEASON`
5. **A league none of whose teams has answered yet** (its source is down) gets no row at all, rather
   than a misleading `OFF-SEASON`.

Playoff games count like any other: the league scoreboards a week ahead supply the next round as soon
as ESPN schedules it.

Times are compared as real instants, so a game across a daylight-saving change is still exactly 36
hours old when it should be.

## Use it as the screensaver

`configure.ps1` sets it. To pick it by hand:

- **In the TV's menus:** Settings → Device Preferences → Screen saver → CyberR41nHUD.
- **From the app's own screen:** choose **Choose screensaver…**.

To see it straight away:

```bash
adb -s 192.168.1.50:5555 shell am start -n com.android.systemui/.Somnambulator
```

Press any button to wake the TV. It goes back to wherever it was.

### Preview and checks

The app's own screen has a **Preview** button. From a computer, the preview also takes extras that are
useful when checking a change:

```bash
P=io.github.scottbatemanaz.cyberr41nhud/.PreviewActivity
adb -s 192.168.1.50:5555 shell am start -n $P --es background street             # neo-seattle | street | skyline, this preview only
adb -s 192.168.1.50:5555 shell am start -n $P --es force day                    # or night, or dusk (day turning to night)
adb -s 192.168.1.50:5555 shell am start -n $P --es force night --es precip heavy # none | drizzle | rain | heavy | snow
adb -s 192.168.1.50:5555 shell am start -n $P --ez offline true                  # every fetch fails, empty cache
```

## Troubleshooting

| You see | Why | What to do |
|---|---|---|
| `AWAITING FEED` in ATMOS or ENGAGEMENTS | No fetch has succeeded yet and nothing was saved from an earlier session | Check the TV is online. If a DNS filter is set (Private DNS), make sure it allows `api.open-meteo.com`, `statsapi.mlb.com` and `site.api.espn.com` |
| `NO TEAMS SET` | The configuration has no `teams` | Add some and run `configure.ps1` again |
| `SIGNAL LOST` on a camera | The camera returned an error or no picture | Open the snapshot URL in a browser on your computer. For Reolink, check the user and the channel number |
| `NO CAMERAS` | No `cameras` or `reolink` in the configuration | Add some and run `configure.ps1` again |
| `CONFIG REJECTED` on the TV | The JSON has an error, or a value the screensaver cannot use (time zone, league, missing `lat`/`lon`) | The message names it. `configure.ps1` also checks the syntax before sending |
| A team is missing in season | That team has no live game, no final in 36 h and no next game in its feed | Check `teams[].key`; for NWSL use ESPN's exact club name |
| A whole league is missing | None of its teams has answered since the screensaver started (the source is down) | Nothing: the row returns with the next successful fetch, retried every minute |

## How it is built

The code is plain Java with no runtime dependencies:

- **Logic:** [`Config`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/Config.java),
  [`Weather`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/Weather.java),
  [`scores/`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/scores/),
  [`Snapshot`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/Snapshot.java) and
  [`Flicker`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/Flicker.java). All of it is
  unit-tested on the JVM against real captured API answers in
  [`src/test/resources`](app/src/test/resources).
- **Fetching:** [`DataHub`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/DataHub.java) fetches
  weather and scores on one background thread and cameras on another, keeps the last good value of
  each feed, and saves weather and scores between sessions.
- **Drawing:** [`HudView`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/HudView.java) draws
  the HUD in a 1920×1080 design space, transparent over the live city. Its chrome is pre-drawn once per look.
  Glow is blurred once into bitmaps, never per frame. The two still backgrounds it draws itself.
- **Backgrounds:** [`Background`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/Background.java) lists
  them, each with its own night and day palette.
- **Neo-Seattle:** a 3D scene, path-traced once on a PC ([`art/`](art)) into a night plate, a day plate and one
  plate per light. [`City`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/draw/City.java) adds the
  lights up on the GPU each frame ([shaders](app/src/main/assets/city)), so a sign that fades takes its glow
  and its reflection with it. The night plate also stores distance, which is how traffic hides behind towers.
  It times its first frames: if one costs more than 24 ms, it drops from 1080p to 810p, then 648p
  (the HUD stays sharp). `adb logcat -s CyberR41nHUD` shows the figure.
- **Street:** two pictures in [`assets/street`](app/src/main/assets/street), one per look, rendered in
  Blender from one scene. The three flickering signs are drawn live over blank sign boxes in the
  picture, so moving a sign means rendering the street again.
- **Skyline:** drawn in code by [`Skyline`](app/src/main/java/io/github/scottbatemanaz/cyberr41nhud/draw/Skyline.java).
- **Clock:** its face, rings, hands and hub are images in [`assets/clock`](app/src/main/assets/clock),
  rendered 1:1 from the approved design mockup in a browser, so the TV shows exactly the clock that was
  designed. `ClockFace` only rotates them.

Render the city again after changing [`art/scene.py`](art/scene.py) (needs Python 3.13, an RTX card,
and `pip install bpy OpenEXR scipy pillow`). The car is [`art/car.py`](art/car.py);
`python art/studio.py out concept,rear` renders it alone, and `python art/asset.py out` saves it as `viper.blend` and
`viper.glb` for use in other projects (real scale, named parts, wheels that turn on their hubs):

```bash
python art/eye.py $CYBER_WORK/eye.png
art/render_all.sh 100 320                              # every pass, a few minutes on an RTX 3060
python art/plates.py preview still.png                 # check it
python art/plates.py ship app/src/main/assets/city     # and ship it
```

Run the tests:

```bash
./gradlew testDebugUnitTest          # Windows: .\gradlew.bat testDebugUnitTest
```

## Remove

```bash
adb -s 192.168.1.50:5555 shell pm uninstall io.github.scottbatemanaz.cyberr41nhud
```

If it was the screensaver, pick another one in Settings → Device Preferences → Screen saver.

## Credits and licences

- **Code:** [MIT](LICENSE).
- **Fonts (bundled):** [Orbitron](https://fonts.google.com/specimen/Orbitron),
  [Rajdhani](https://fonts.google.com/specimen/Rajdhani) and
  [Share Tech Mono](https://fonts.google.com/specimen/Share+Tech+Mono), each under the SIL Open Font
  License 1.1 ([`assets/OFL.txt`](app/src/main/assets/OFL.txt)).
- **Neo-Seattle's car:** modelled in code for this project from the owner's concept art. A fan piece: Viper is a
  trademark of its owner, which has nothing to do with this app.
- **Art:** Neo-Seattle, the skyline, the flickering signs, rain and HUD are made in code. The street was rendered in
  [Blender](https://www.blender.org/) for this app, with building parts, street furniture, textures and
  sky from [Poly Haven](https://polyhaven.com/) (CC0) and the cars listed below. The clock images were rendered from this
  app's own design. The runes and technical symbols on its rings were drawn with
  [Noto Sans Runic](https://fonts.google.com/noto/specimen/Noto+Sans+Runic), Noto Sans Symbols,
  Noto Sans Symbols 2 and Noto Sans Math (SIL OFL 1.1, notices in the same `OFL.txt`). They ship as
  pictures in the PNGs, not as font files.
- **Cars (3D models, repainted and rendered into the street pictures):**
  [Lamborghini Aventador LP750-4 SV](https://sketchfab.com/3d-models/fec3fec276d240f6b8a660e2a7874435) by
  Hari Prasath R (Haris3D) and [Dodge Viper, 2010](https://sketchfab.com/3d-models/feb6d7152f23488a96e23ed34e29c3b9) by
  dixmp (dixmp3), both [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The car makers are not
  connected with this project.
- **Inspiration:** the look borrows from the cyberpunk genre; no assets from any film, game or show are
  used.
