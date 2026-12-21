# Bundled FFmpeg

DubTonic ships a small, audio-only FFmpeg 9.1 executable so offline downloads can be
re-encoded on the phone with the format, bitrate, sample rate and channel count the listener
picks. Subsonic's API has no sample-rate field, so this has to happen locally.

## What is in the binary

- Built for Android arm64 (`aarch64-linux-android26`) with NDK 28.2.
- Static: only `libc.so` and `libm.so` are needed at runtime.
- 16 KB page aligned, so it runs on Android 15+ devices with 16 KB pages.
- Encoders: native AAC, FLAC, ALAC, PCM; LAME MP3; libopus.
- Decoders/demuxers: AAC, MP3, FLAC, Opus, Vorbis, ALAC, PCM, WAV, AIFF, CAF, Ogg,
  Matroska/WebM, MP4/M4A.
- No network protocols, no video, no GPL components.

The binary is packaged as `app/src/main/jniLibs/arm64-v8a/libffmpeg.so`. That name is
deliberate: Android 10+ forbids `execve` from the app's writable data directory, but a file
in the extracted native-library directory (enabled by `useLegacyPackaging = true`) can be
executed. The `.so` suffix is only what makes the package manager extract it there.

## Rebuilding

Run inside AntiGem's Ubuntu container, where the Android NDK lives:

```sh
bash scripts/build-ffmpeg.sh
```

The script downloads FFmpeg 9.1, LAME 3.100 and Opus 1.5.2, builds them with the NDK, strips
the CLI and writes it to `app/src/main/jniLibs/arm64-v8a/libffmpeg.so`. Expect about
4 MB and 15–25 minutes on a phone.

## Licence

FFmpeg is built without `--enable-gpl`, so the executable is LGPL-2.1-or-later. LAME is
LGPL-2.1-or-later and Opus is BSD-3-Clause. FFmpeg source: <https://ffmpeg.org/download.html>.
LAME source: <https://lame.sourceforge.io/>. Opus source: <https://opus-codec.org/>.

The app invokes the binary as a separate process; it is not linked into DubTonic's own code.
