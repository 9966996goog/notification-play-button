#!/usr/bin/env bash
# 通知栏播放键 手写打包脚本：不用 Gradle / Android Studio / kotlinc，不下 Maven 依赖。
# 流程：aapt2 compile -> aapt2 link -> javac -> d8 -> zipalign -> apksigner
# 打包工具装一次留着复用：~/workspace/toolchain（JDK17 + Android SDK build-tools 37.0.0）
set -euo pipefail
cd "$(dirname "$0")"

TOOLCHAIN="$HOME/workspace/toolchain"
export JAVA_HOME="$TOOLCHAIN/jdk17"
BT="$TOOLCHAIN/android-sdk/build-tools/37.0.0"
ANDROID_JAR="$TOOLCHAIN/android-sdk/platforms/android-37.1/android.jar"
unset JAVA_TOOL_OPTIONS || true
export PATH="$JAVA_HOME/bin:$PATH"

VERSION="${1:-0.01}"
OUT="out"
APK="$OUT/listen-bar-v$VERSION.apk"
KEYSTORE="listen-bar.keystore"
rm -rf "$OUT/build"
mkdir -p "$OUT/build/gen" "$OUT/build/classes" "$OUT/build/dex"

echo "[1/6] aapt2 compile 资源"
"$BT/aapt2" compile --dir res -o "$OUT/build/res.zip"

echo "[2/6] aapt2 link 生成未签名 APK + R.java"
"$BT/aapt2" link -o "$OUT/build/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java "$OUT/build/gen" \
  "$OUT/build/res.zip"

echo "[3/6] javac 编译纯 Java 源码（零第三方依赖）"
find src "$OUT/build/gen" -name "*.java" > "$OUT/build/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d "$OUT/build/classes" @"$OUT/build/sources.txt"

echo "[4/6] d8 转 dex"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/build/dex" \
  $(find "$OUT/build/classes" -name "*.class")

echo "[5/6] dex 装进 APK + zipalign 对齐"
cp "$OUT/build/unsigned.apk" "$OUT/build/with-dex.apk"
(cd "$OUT/build/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/build/with-dex.apk" "$OUT/build/aligned.apk"

echo "[6/6] apksigner 签名（keystore 生成一次、以后复用，才能覆盖升级）"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -alias listen-bar \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass ${KEYSTORE_PASSWORD:-change-me} -keypass ${KEYSTORE_PASSWORD:-change-me} \
    -dname "CN=Listen Bar, O=996, C=CN" >/dev/null
  echo "已生成签名文件 $KEYSTORE（别删，删了以后新版装不上旧版）"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:${KEYSTORE_PASSWORD:-change-me} \
  --key-pass pass:${KEYSTORE_PASSWORD:-change-me} --out "$APK" "$OUT/build/aligned.apk"
"$BT/apksigner" verify "$APK"

echo "完成：$APK ($(du -h "$APK" | cut -f1))"
