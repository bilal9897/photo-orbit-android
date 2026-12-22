#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
ASSETS=app/src/main/assets
mkdir -p "$ASSETS"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
curl --fail --location --retry 2 https://storage.googleapis.com/download.tensorflow.org/models/tflite/mobilenet_v1_1.0_224_quant_and_labels.zip -o "$TMP/mobilenet.zip"
echo "2f8054076cf655e1a73778a49bd8fd0306d32b290b7e576dda9574f00f186c0f  $TMP/mobilenet.zip" | sha256sum -c -
unzip -jo "$TMP/mobilenet.zip" mobilenet_v1_1.0_224_quant.tflite labels_mobilenet_quant_v1_224.txt -d "$ASSETS"
curl --fail --location --retry 2 https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/eng.traineddata -o "$TMP/eng.traineddata"
echo "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2  $TMP/eng.traineddata" | sha256sum -c -
cp "$TMP/eng.traineddata" "$ASSETS/"
