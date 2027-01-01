#!/usr/bin/env bash
# Says a sentence with espeak-ng and expects the library to hear it. Needs cargo, java, espeak-ng, ffmpeg, curl.
set -euo pipefail
cd "$(dirname "$0")/.."
cargo build --release
T=$(mktemp -d)
S=https://raw.githubusercontent.com/dkaraush/tinyasr/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/models
for f in silero_vad.onnx en-ru-uk.tzf; do curl -fsSL "$S/$f.gz" | gunzip > "$T/$f"; done
javac -d "$T" check/almost/ears/Native.java
LIB=target/release/libears.so; [ -f "$LIB" ] || LIB=target/release/libears.dylib
say() { espeak-ng -v "$1" -s 140 -w "$T/a.wav" "$2"; ffmpeg -v error -y -i "$T/a.wav" -af apad=pad_dur=0.5 -ar 16000 -ac 1 -bitexact "$T/b.wav"; java -cp "$T" almost.ears.Native "$LIB" "$T/en-ru-uk.tzf" "$T/silero_vad.onnx" "$1" "$T/b.wav"; }
ru=$(say ru "Сегодня хорошая погода и мы идём на реку"); echo "ru: $ru"
# a person, not a robot: English synthesized by espeak-ng comes out as nothing (Kennedy's 1961 speech, public domain)
curl -fsSL https://raw.githubusercontent.com/ggml-org/whisper.cpp/master/samples/jfk.wav -o "$T/jfk.wav"
ffmpeg -v error -y -i "$T/jfk.wav" -af apad=pad_dur=0.5 -ar 16000 -ac 1 -bitexact "$T/k.wav"
en=$(java -cp "$T" almost.ears.Native "$LIB" "$T/en-ru-uk.tzf" "$T/silero_vad.onnx" en "$T/k.wav"); echo "en: $en"
echo "$en" | grep -qi "country"
echo "$ru" | grep -qi "сегодня"
