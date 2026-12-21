#!/usr/bin/env bash
# Builds a minimal, statically linked FFmpeg CLI for Android arm64.
#
# Run inside AntiGem's Ubuntu container (proot-distro login ubuntu), where the
# Android NDK and the arm64 toolchain live:
#
#   bash scripts/build-ffmpeg.sh
#
# Output: app/src/main/jniLibs/arm64-v8a/libffmpeg.so (stripped, ~4 MB).
#
# The build is audio-only on purpose: offline conversion needs the common audio
# demuxers/decoders plus AAC, FLAC, ALAC, MP3 (LAME) and Opus encoders. No
# network protocols, no video, no GPL components.
set -euo pipefail

NDK="${ANDROID_NDK_HOME:-/root/android-sdk/ndk/28.2.13676358}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
API=26
TARGET="aarch64-linux-android$API"
BUILD="${BUILD_DIR:-/root/ffbuild}"
PREFIX="$BUILD/prefix"
JOBS="${JOBS:-3}"

REPO="${REPO:-/data/data/ai.antigem/files/home/DubTonic}"
OUT="$REPO/app/src/main/jniLibs/arm64-v8a/libffmpeg.so"

FFMPEG_VERSION="${FFMPEG_VERSION:-9.1}"
LAME_VERSION=3.100
OPUS_VERSION=1.5.2

export CC="$TC/bin/clang"
export CXX="$TC/bin/clang++"
export AR="$TC/bin/llvm-ar"
export RANLIB="$TC/bin/llvm-ranlib"
export STRIP="$TC/bin/llvm-strip"
export NM="$TC/bin/llvm-nm"
export PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig"
export PATH="$PREFIX/bin:$PATH"
TARGET_FLAGS="--target=$TARGET --sysroot=$TC/sysroot"
export CFLAGS="$TARGET_FLAGS -O2 -fPIC"
export CXXFLAGS="$TARGET_FLAGS -O2 -fPIC"
export LDFLAGS="$TARGET_FLAGS -pie"

mkdir -p "$BUILD" "$PREFIX"
cd "$BUILD"

fetch() {
    local url="$1" file="$2"
    if [ ! -f "$file" ]; then
        echo "== downloading $file"
        curl -fL --retry 3 -o "$file.part" "$url"
        mv "$file.part" "$file"
    fi
}

# --- LAME (MP3 encoder) -----------------------------------------------------
fetch "https://downloads.sourceforge.net/project/lame/lame/$LAME_VERSION/lame-$LAME_VERSION.tar.gz" "lame-$LAME_VERSION.tar.gz"
if [ ! -f "$PREFIX/lib/libmp3lame.a" ]; then
    echo "== building LAME"
    rm -rf "lame-$LAME_VERSION"
    tar xf "lame-$LAME_VERSION.tar.gz"
    cd "lame-$LAME_VERSION"
    ./configure \
        --build=aarch64-unknown-linux-gnu \
        --host="$TARGET" \
        --prefix="$PREFIX" \
        --disable-shared --enable-static \
        --disable-frontend \
        --disable-asm \
        CC="$CC" CFLAGS="$CFLAGS"
    make -j"$JOBS"
    make install
    cd "$BUILD"
fi

# --- Opus (Opus encoder) ----------------------------------------------------
fetch "https://downloads.xiph.org/releases/opus/opus-$OPUS_VERSION.tar.gz" "opus-$OPUS_VERSION.tar.gz"
if [ ! -f "$PREFIX/lib/libopus.a" ]; then
    echo "== building Opus"
    rm -rf "opus-$OPUS_VERSION"
    tar xf "opus-$OPUS_VERSION.tar.gz"
    cd "opus-$OPUS_VERSION"
    ./configure \
        --host="$TARGET" \
        --prefix="$PREFIX" \
        --disable-shared --enable-static \
        --disable-doc --disable-extra-programs \
        CC="$CC" CFLAGS="$CFLAGS"
    make -j"$JOBS"
    make install
    cd "$BUILD"
fi

# --- FFmpeg -----------------------------------------------------------------
fetch "https://ffmpeg.org/releases/ffmpeg-$FFMPEG_VERSION.tar.xz" "ffmpeg-$FFMPEG_VERSION.tar.xz"
FF="$BUILD/ffmpeg-$FFMPEG_VERSION"
if [ ! -d "$FF" ]; then
    tar xf "ffmpeg-$FFMPEG_VERSION.tar.xz"
fi

echo "== configuring FFmpeg $FFMPEG_VERSION"
cd "$FF"
./configure \
    --prefix="$PREFIX" \
    --target-os=android \
    --arch=aarch64 \
    --cpu=armv8-a \
    --enable-cross-compile \
    --cc="$CC" \
    --cxx="$CXX" \
    --ar="$AR" \
    --ranlib="$RANLIB" \
    --strip="$STRIP" \
    --nm="$NM" \
    --sysroot="$TC/sysroot" \
    --extra-cflags="$TARGET_FLAGS -O2 -fPIC -DANDROID -I$PREFIX/include" \
    --extra-ldflags="$TARGET_FLAGS -pie -L$PREFIX/lib" \
    --disable-shared --enable-static \
    --disable-autodetect \
    --disable-doc --disable-debug \
    --disable-network \
    --disable-programs --enable-ffmpeg --disable-ffplay --disable-ffprobe \
    --disable-everything \
    --enable-avcodec --enable-avformat --enable-avutil \
    --enable-swresample --enable-avfilter \
    --pkg-config-flags="--static" \
    --enable-libmp3lame \
    --enable-libopus \
    --enable-protocol=file \
    --enable-protocol=pipe \
    --enable-decoder=aac,aac_latm,mp3,flac,opus,vorbis,alac,pcm_s16le,pcm_s24le,pcm_s32le,pcm_f32le,pcm_u8 \
    --enable-encoder=aac,flac,alac,libmp3lame,libopus,pcm_s16le,pcm_s24le,pcm_s32le,pcm_f32le \
    --enable-demuxer=mp3,aac,flac,ogg,matroska,mov,wav,aiff,caf \
    --enable-muxer=mp3,adts,flac,ogg,opus,ipod,mov,wav \
    --enable-parser=aac,aac_latm,flac,mpegaudio,opus,vorbis \
    --enable-filter=aresample,aformat,anull,volume,atrim,asetpts \
    --enable-bsf=null

echo "== building FFmpeg"
make -j"$JOBS"

echo "== stripping"
"$STRIP" --strip-unneeded ffmpeg

mkdir -p "$(dirname "$OUT")"
cp ffmpeg "$OUT"
chmod 0755 "$OUT"

echo "== done"
ls -lh "$OUT"
"$OUT" -hide_banner -version | head -4 || true
