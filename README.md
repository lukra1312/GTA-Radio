<p align="center">
  <img src="app/src/main/res/drawable-nodpi/radio_launcher_art.webp" width="144" alt="GTA Radio icon">
</p>

# GTA Radio

Listen to GTA radio on your Android phone or through **Android Auto**. Pick a game and tune in mid-broadcast. The catalogue lists **165 stations across 12 games**, from the original GTA to GTA VI.

**[Download the latest APK](https://github.com/lukra1312/GTA-Radio/releases/latest)** · [What’s new in 0.9.12 beta](release/BETA-RELEASE-NOTES.md) · [Android Auto setup](#set-up-android-auto)

This is a modified version of [liongalahad/GTA-Radio](https://github.com/liongalahad/GTA-Radio) with a station carousel for phone and car, a game selection, loading for the road and seven languages. It installs next to the original app and does not replace it.

## Find your station

- **Browse by game.** Find familiar stations or spin the shuffle dial to hear something new.
- **Make it your radio.** Save favourites and pick your tuning sound.
- **Skip stations or entire games.** Long-press to exclude them from playback and Favourites. Tap a grey icon to restore it. Restoring a game preserves individual exclusions.
- **Ride out dead spots.** Load up to 60 minutes of the current station ahead over Wi-Fi, listen to them on the road without mobile data, and continue after a pause where you stopped. The audio stays in memory and is dropped when you change station or close the app.
- **Control data use.** Choose High, Balanced or Low separately for Wi-Fi and mobile data in Settings.
- **Take it for a drive.** Keep listening in the background or use Android Auto to browse games and favourites from the car display.

## Install and listen

You’ll need **Android 8.0 or newer** and an internet connection. No account is required.

1. Download the file ending in `-universal.apk` from the release page and open it on your phone. Install later versions over this one to keep your favourites and settings.
2. Choose a game and tap **Scan for radios**. You can start listening as soon as the first station appears.
3. Tap a station to tune in. Tap the mini-player at the bottom to open the full player.

The app does not bundle station recordings. Which stations you can play depends on the recordings available to you on YouTube.

## Song and artist

While a station plays, the phone and Android Auto show the current song and artist. The names come from the chapters or the track list on the recording's YouTube page, so they appear only if that page has one. Otherwise you see the name of the game. Another recording of the station may have a list: hold Play to choose one.

## The background

On the phone, two animated scenes take turns behind each game: skylines, coasts, harbours, hills and more. They are original drawings made for this app, not pictures from the games. They are drawn as shapes, so they stay sharp on every display. Choose **Settings → Player background → Fixed** to keep them still. They also rest while the battery saver is on.

Prefer your own? **Settings → Own background pictures** takes up to eight pictures from your phone, for the current station or for all stations, and shows them slightly blurred, moving slowly. For any other station, hold it on the dial or in the list. The pictures stay on your phone.

## Signal Drift

A small game for breaks. Tap **Signal Drift** next to Favourites, slide your finger to steer the signal between the masts, avoid the static and collect sparks. The radio keeps playing. Only play when you are not driving.

## Browse and tune

- **Sort games.** The Games screen lists titles newest first, starting with GTA VI. Tap the sort arrow next to Settings to put the original GTA first. The app remembers your choice and uses it in Android Auto. Sorting doesn’t change playback order.
- **Change what Next does.** Tap the station order button to cycle through Sequential, Shuffle all games, Shuffle current game and Shuffle favourites. The favourites option appears once you have favourites.
- **Go back.** In shuffle modes, Previous returns to stations you’ve heard in this session.
- **Choose a recording.** Long-press Play or a station to see available recordings. Your preference is saved for that station, even when the player temporarily needs another source.
- **Exclude a station or game.** Long-press a game to exclude it or use the station’s long-press menu. Tap a greyed-out entry to restore it. Restoring a game keeps any stations you excluded individually.

## Set up Android Auto

1. Install GTA Radio from this repository’s [releases](https://github.com/lukra1312/GTA-Radio/releases/latest).
2. On your phone, open **Settings** and search for **Android Auto**.
3. Scroll to **About** and tap **Version** to expand it. Tap **Version and permission info** 10 times, then tap **OK** to enable developer settings.
4. In Android Auto settings, open **⋮ → Developer settings** and turn on **Unknown sources**. This allows Android Auto to show the GitHub build.
5. Reconnect your phone, then select **GTA Radio** from the car’s app launcher.

If the icon is missing, open **Android Auto → Customize launcher** on your phone. If **GTA Radio** is listed, tick it and reconnect.

Use the station order button on the car player or under **More** to change modes. **Next** on the steering wheel follows that mode. In shuffle modes, **Previous** retraces your listening history.

### In the car

**GTA Radio** opens with a carousel of tiles in the style of the current game: the playing station is the large one in the middle of the first row, and tapping another turns the carousel to it. Set the number of tiles per row in the phone settings so that it lines up with your display. The other tabs hold all games and your favourites. A button in the player switches to the next game.

### GTA Dial on the phone

The app opens with the game selection. Tap a game to open its dial, and tap the game logo above the dial to come back. Hold a game to list its stations, to hide it from the selection, or to never play it. **Settings → Games to show** brings hidden games back; their favourites are kept in the meantime.

**Load for the road** loads up to 60 minutes of the current station into memory, over Wi-Fi unless you allow mobile data. It is gone once you change the station or close the app.

The app follows the system language: English, German, French, Spanish, Italian, Dutch and Polish.

- Swipe left or right to change station, or tap a neighbour. Swipe up or down to change game.
- **Favourites** from all games share a dial of their own, next to the games. Hold the heart button to open it.
- Tap the station in the middle to pause or play. Hold it to choose another recording.


## Station discovery

The scanner starts at GTA VI and works back to the original GTA, regardless of how you sort the Games screen. It checks up to two stations at once, tries one listed recording per missing station first, then looks for alternatives for the gaps. It saves progress as each check finishes.

Once every station has a verified recording, the app checks additional recordings in the background. It favours the verified match closest to the expected duration and keeps the previous working recording as a fallback. A recording you choose takes priority.

If a scan pauses, use **Settings → Radio library → Check stations now** to resume without clearing progress. For a report, open **Settings → Radio library → Discovery details → Copy report**. Review it before sharing. It includes your phone model, Android build and language. The app does not send the report anywhere.

<details>
<summary>How retries, alternative recordings and playback recovery work</summary>

The scanner reduces concurrency after two consecutive temporary failures. An HTTP 429 response cancels the other check and pauses scanning for 15 minutes.

GTA Radio supports experimental SABR audio alongside direct MP4. A SABR check requires initialisation data and a media chunk within six seconds. Playback details identify SABR. Seeking estimates the start time from the requested byte position and uses the reported chunk offsets for alignment. Missing ranges can fail playback. Playback details report SABR transfers separately from metadata.

Three consecutive temporary failures, including failed SABR transfers, trigger session recovery. A successful check of a saved station allows the scanner to retry the affected first choices immediately. If no station has worked yet, it retries those first choices once after refreshing. Repeated failures can pause discovery. Manual source selection and playback recovery remain available throughout the scan.

During playback, two consecutive qualifying load errors on the active recording trigger a fresh session and a retry at the current position. The full reset has a shared 60-second cooldown. Failed retries can use alternative recordings. Playback details identify the load stage and transport when available, with sanitised exception types and HTTP status codes.

The report separates available stations in the saved catalogue from distinct stations checked and verified by the scanner in this app session. A saved station may be retained while a temporary error awaits rechecking.

</details>

### Network troubleshooting

If scanning repeatedly fails while using a VPN, try temporarily disabling custom DNS in that VPN or disconnecting the VPN and retrying. The app suggests this only after repeated DNS failures or timeouts; it never changes the device's DNS or VPN settings. If you use an Android Private DNS provider and name resolution fails, try Automatic. Restore your preferred configuration after testing.

## Data modes and buffering

Choose a mode for Wi-Fi and another for mobile or metered connections. The defaults are **High** for Wi-Fi and **Balanced** for metered connections.

The active station buffer grows after 10 and 30 seconds of actual playback. Pausing and rebuffering stop the timer. Retuning starts it again.

| Mode | First 10 s | 10 to 30 s | After 30 s |
| --- | ---: | ---: | ---: |
| Low | 4 s | 10 s | 20 s |
| Balanced | 8 s | 20 s | 35 s |
| High | 15 s | 30 s | 50 s |

These are targets. Existing preloads, in-flight transfers and SABR segments can put the buffer above them. In sequential mode, **High** preloads the next two stations and the previous one. **Balanced** preloads the next station and prepares the previous URL. **Low** prepares only the next and previous URLs. Shuffle prepares stations according to the selected mode.

Playback diagnostics group completed HTTP response bytes by the active network at request start. Ambiguous routes appear under Other/unknown. SABR includes playback, preloading and verification. Android UID totals cover the entire app across networks.

## Updates

When you open the phone app, it checks this repository's latest published release if at least 24 hours have passed since the last attempt. **Settings → Check for updates** checks immediately. When an update is available, **View release** opens its GitHub page and **Download APK** opens the direct download when there is a single universal APK. Releases marked as pre-releases on GitHub are excluded.

## Build and test

To build the app from source, open the project in Android Studio with JDK 21 and Android SDK Platform 37, then run the `app` configuration. `tools/ui_check.py` walks through the app on an emulator.

### Maintaining the station list

[station-sources.json](app/src/main/assets/station-sources.json) contains video IDs, in first-check order. For an update, keep the same station keys, use one to three distinct IDs for each and increment the integer `version`. Each video ID must appear only once across the file. Run `./gradlew :app:testDebugUnitTest` before publishing.

At the start of a scan, the app checks for a newer list if the last successful check was at least seven days ago. The app reads from the main branch of the [original project](https://github.com/liongalahad/GTA-Radio), so its corrections arrive here too. A list whose station keys differ from the app's own catalogue is ignored, so adding stations here cuts that connection. Partial, invalid or older lists are ignored. The APK includes a local copy so a GitHub outage does not prevent station checks. The list contains no audio. YouTube access is still required.

## Get the app

Download the universal APK from the [latest release](https://github.com/lukra1312/GTA-Radio/releases/latest) of this repository. The [original app](https://github.com/liongalahad/GTA-Radio/releases) has its own releases without the changes described above.

To build the app from source, open the project in Android Studio with JDK 21 and Android SDK Platform 37, then run the `app` configuration.

### Publishing a release

1. Raise `versionCode` and `versionName` in `app/build.gradle` and update `release/BETA-RELEASE-NOTES.md`.
2. Push a tag that matches the version, such as `v0.10.0-beta` for `0.10.0 beta`.

The release workflow then tests, builds, signs and publishes the APK. It needs two repository secrets: `SIGNING_KEYSTORE`, a Base64-encoded PKCS12 keystore with the key `gta-radio`, and `SIGNING_PASSWORD`. Keep a copy of both elsewhere. Without them, nobody can publish an update that installs over earlier releases.

## Licence

This version of GTA Radio as a whole is distributed under the [GNU General Public License 3.0](LICENSE), because it includes GPL-3.0 components. Parts adapted from ShrikarT’s project remain available under their [MIT notice](UPSTREAM-LICENSE). Game names, logos, artwork and recordings are not covered. They belong to their respective rights holders.

## Credits

This version builds on [GTA Radio by liongalahad](https://github.com/liongalahad/GTA-Radio). GTA Radio adapts parts of the code, station catalogue, and artwork from ShrikarT’s GTA Radio Player. [Original project](https://github.com/ShrikarT/gta-radio-player) · [Upstream MIT notice](UPSTREAM-LICENSE)

<details>
<summary>Artwork, audio, and licence details</summary>

This is an unofficial fan app. Game names, artwork, and recordings belong to their respective rights holders. [Upstream revision](https://github.com/ShrikarT/gta-radio-player/tree/8da33a80df6e45c7325321ff9749fb597bb0cccb) · [Station and badge credits](app/src/main/assets/art/Station-and-Badge-Credits.md) · [Game logo credits](app/src/main/assets/art/Game-Logo-Credits.md)

Tuning sounds include edited excerpts of [Radio Static Loop by Mildly Useless](https://mildlyuseless.com/res/ambience-static-hum-loop), [Radio Frequency Sweep 2 by Sardin](https://bigsoundbank.com/radio-frequency-sweep-2-s2618.html), and [Looping Beats](https://opengameart.org/content/looping-beats) (CC0). The FM sweep uses [COMRadio_Tuning, FM Radio_Nicholas Judy_TDC by Nicholas A. Judy](https://freesound.org/s/805393/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).

Bundled licence notices cover [InnerTubeX](licenses/InnerTubeX-GPL-3.0.txt), [QuackJS](licenses/QuackJS-GPL-3.0.txt), and [DotGothic16 by Fontworks Inc.](app/src/main/assets/font/DotGothic16-LICENSE.txt). These notices apply to their respective components.

</details>
