<p align="center">
  <img src="docs/banner.png" alt="DubTonic — every source, one library" width="100%">
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack-Compose-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Media3" src="https://img.shields.io/badge/Media3-ExoPlayer-FF8A1E">
  <a href="https://github.com/atomxkc-drold/DubTonic/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/atomxkc-drold/DubTonic/actions/workflows/android.yml/badge.svg"></a>
  <img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-yellow.svg">
  <img alt="Version" src="https://img.shields.io/badge/version-1.7.1-2C39C8">
</p>

**DubTonic** has mostly been made for personal use and was planned, executed, then built using ONLY a Samsung Galaxy S25. Using AntiGem & models from Ollama. Was mostly curious if it could be done and I'd say yes it absolutely can be. Without a doubt.

DubTonic is an Android music player for people whose library is spread across a Subsonic/Navidrome server, the files on their phone and YouTube Music. It treats all three as one collection: the same now playing screen, the same queue, the same search, the same storage
report.

The badge is the only place the source should show.

## What it does

- **One library.** Server songs are synced into Room for offline browsing; on-device folders are
  scanned directly; YouTube Music is an embedded web surface for the catalogue the server cannot
  hold. Canonical track ids merge a downloaded copy with its server row, so playback picks the
  best source without asking.
- **Songs first.** A paged bulk search fills the song table before album details, so a large
  Navidrome library syncs in seconds instead of one `getAlbum` request per album. Servers
  without an empty-query search fall back to the per-album crawl automatically.
- **No duplicate rows.** If the server exposes several music folders, Settings lets you choose
  which ones feed the library. Overlapping scans are also merged by title, artist, album and
  duration, keeping the best copy (a download outranks a stream).
- **Artists work everywhere.** The Home artist rail opens a real artist page for server,
  on-device and YouTube artists; local-only names are matched against the scanned files and
  YouTube rows by the same artist.
- **Real album covers for YouTube.** A YouTube row starts with the video thumbnail; on play the
  app looks up the release cover through MusicBrainz and the Cover Art Archive, falling back to
  the keyless iTunes Search API when MusicBrainz is unavailable.
- **The same actions everywhere.** A YouTube or on-device row has the same menu as a server
  song: favourite, play next, add to queue, add to playlist. Now Playing's heart, playlist
  button and related-mix sparkle work for all three sources.
- **Lyrics and tag editing.** Now Playing → More → Lyrics pulls plain or synced lyrics from
  LRCLIB for any source. The same menu opens a downloaded or on-device file in a third-party
  metadata editor through a chooser.
- **A real player.** Media3 / ExoPlayer with a MediaSession, queue, shuffle, repeat, gapless
  playback, headset controls, a notification and a mini player. Bluetooth codecs and USB DACs
  are reported in the UI.
- **Audio that can be shaped.** Parametric 10-band EQ, ReplayGain (track or album), a live
  spectrum visualiser, a compatibility mode that bypasses the DSP chain, and a fade at track
  boundaries. YouTube audio reports the real codec from the resolved stream — normally Opus,
  sometimes AAC — with its bitrate and sample rate.
- **A home wall, not a grid.** The hero responds to the time of day and the playing album's
  palette. Shelves cover recently played, favourites, playlists and discovery; the Music Dial
  turns the library's own years and genres into a playable ring.
- **Mixes without a server.** Era dials, local vibe stacks and Sonic Flow generate queues from
  the library itself — no smart-playlist plugin to install.
- **Storage you can see.** One card splits server, local, stream cache and artwork into a donut,
  packed bubbles or a 10x10 waffle (switch on the card's gear), with a 2x2 legend, a format
  breakdown and a savings estimate for re-encoding FLAC.
- **Offline library, split.** Local now has two shelves — server downloads and on-device
  folders — so cached server songs and scanned files never mix.
- **Smart Library, on the phone.** An optional 6 MB sentence encoder (downloaded on request)
  indexes the collection for semantic search, six mood filters, "more like this" and voice
  search. Queries never leave the device; without the model everything falls back to keywords.
- **A transport that matches the source.** The Now Playing play/pause is a YouTube Music-style
  plate whose disc is lime for the server, blue for local files and red for YouTube Music; the
  mini player uses the same control.
- **Notification your way.** The media notification keeps previous / play / next, and Settings
  picks the two outer buttons: shuffle, repeat or AI shuffle, and thumbs-up or heart.
- **Offline copies at your size.** A bundled FFmpeg re-encodes downloads on the phone to the
  codec, bitrate, sample rate and channel count you pick (Opus, MP3, AAC or FLAC), so a large
  server file does not have to cost the same device space.
- **Matte, not glossy.** A frosted-surface design system with diffused shadows, capsule geometry,
  an ambient album-colour wash, and light/dark themes plus saved looks.

## Screens

Album art drives the ambient colour, so the same layout reads green, amber or olive.
Light and dark are the same design on a different canvas.

<table>
  <tr>
    <td align="center"><img src="docs/screens/now-playing-dark.jpg" width="240"><br><sub>Now Playing · dark</sub></td>
    <td align="center"><img src="docs/screens/now-playing-light.jpg" width="240"><br><sub>Now Playing · light</sub></td>
    <td align="center"><img src="docs/screens/home-storage.jpg" width="240"><br><sub>Home · storage & sources</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/library-local.jpg" width="240"><br><sub>Library · local files</sub></td>
    <td align="center"><img src="docs/screens/library-songs.jpg" width="240"><br><sub>Library · songs</sub></td>
    <td align="center"><img src="docs/screens/youtube-home.jpg" width="240"><br><sub>YouTube Music · home</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/youtube-new.jpg" width="240"><br><sub>YouTube Music · new music</sub></td>
    <td align="center" colspan="2"><img src="docs/screens/home-shelves.jpg" width="240"><br><sub>Home · shelves &amp; featured artists</sub></td>
  </tr>
</table>

## Getting started

Requirements: JDK 17–21 and Android SDK platform 37.

```bash
git clone https://github.com/atomxkc-drold/DubTonic.git
cd DubTonic
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and installs with the
application id `com.atom.DubTonic`.

Open **Settings → Server**, enter the base URL, username and password of any Subsonic-compatible
server, then sync. Local folders are added under **Settings → Local files** through the system
folder picker or a filesystem path. YouTube Music is optional and lives behind its own switch.

## Architecture

Single Gradle module, package `com.dubtonic.app`.

```
app/src/main/kotlin/com/dubtonic/app/
  core/       DI modules, shared models, result types
  domain/     repository interfaces, settings models
  data/       Room, Subsonic API, DataStore, sync, cache, scrobbling
  playback/   Media3 service, DSP chain, cache, stream resolution
  feature/    Compose screens and ViewModels (home, library, player, ...)
  ui/         theme, glass/chrome primitives, icons
```

- **Jetpack Compose** with Material 3 for all UI.
- **Hilt + KSP** for dependency injection.
- **Room** is the offline source of truth; the Subsonic API fills it.
- **DataStore** stores typed settings as normalized JSON, with migrations and clamping.
- **Media3** owns playback, the media session and the audio chain.
- **Coil** handles artwork through the authenticated OkHttp client.

## Privacy

No analytics, no crash SDKs, no ads. Optional artist metadata (TheAudioDB, MusicBrainz, Last.fm)
and ListenBrainz scrobbling are switches, not defaults that phone home. A privacy kill-switch can
block every outbound request while cached artwork and local files keep working. Server
credentials use a salted token and live in encrypted preferences, never in the repository.

`local.properties` is ignored by git. If you build a fork, keep your API keys out of version
control.

## Status

 Expect rough edges around release signing and store packaging; the debug build is the
supported path today. Issues and focused pull requests are welcome.

## License

MIT © 2026 atomxkc-drold. See [LICENSE](LICENSE).
