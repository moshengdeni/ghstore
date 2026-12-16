#!/bin/bash
# 纯命令行构建 APK：aapt2 -> javac -> d8 -> zipalign -> apksigner
set -e
set -o pipefail
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
ZIPALIGN=( "$BT/zipalign" )
if [ "$(uname -m)" = "aarch64" ] && command -v qemu-x86_64 >/dev/null 2>&1; then
  ZIPALIGN=( qemu-x86_64 "$BT/zipalign" )
fi
cd "$(dirname "$0")"
FLAVOR="${1:-user}"
if [ ! -d "flavor_$FLAVOR" ]; then echo "unknown flavor: $FLAVOR"; exit 1; fi

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/6] aapt2 compile"
$BT/aapt2 compile --dir res -o build/res.zip

echo "[2/6] aapt2 link"
$BT/aapt2 link -o build/base.apk -I "$JAR" \
  --manifest AndroidManifest.xml --java build/gen -R build/res.zip --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 34

echo "[3/6] javac"
find src build/gen flavor_$FLAVOR -name '*.java' > build/sources.txt
javac -source 8 -target 8 -bootclasspath "$JAR" -encoding UTF-8 \
  -d build/classes @build/sources.txt > build/javac.log 2>&1 || { grep -v "^Note:" build/javac.log; echo "javac failed"; exit 1; }
grep -v "^Note:" build/javac.log || true

echo "[4/6] d8"
$BT/d8 --lib "$JAR" --min-api 21 --release --output build/dex \
  $(find build/classes -name '*.class' | tr '\n' ' ')

echo "[5/6] package"
cp build/base.apk build/unsigned.apk
python3 - <<'PY'
import zipfile
z = zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED)
z.write('build/dex/classes.dex', 'classes.dex')
z.close()
PY
"${ZIPALIGN[@]}" -f 4 build/unsigned.apk build/aligned.apk

echo "[6/6] sign"
# 签名信息只从环境变量读取，不把 keystore / 密码写进仓库
KS="${GHSTORE_KEYSTORE:-keystore.jks}"
ALIAS="${GHSTORE_KEY_ALIAS:-ghstore}"
KS_PASS="${GHSTORE_KEYSTORE_PASS:-}"
KEY_PASS="${GHSTORE_KEY_PASS:-$KS_PASS}"
if [ -z "$KS_PASS" ]; then
  echo "请先导出签名密码：export GHSTORE_KEYSTORE_PASS=***"
  echo "（可选：GHSTORE_KEYSTORE / GHSTORE_KEY_ALIAS / GHSTORE_KEY_PASS）"
  exit 1
fi
if [ ! -f "$KS" ]; then
  echo "找不到签名文件：$KS"
  exit 1
fi
$BT/apksigner sign --ks "$KS" --ks-key-alias "$ALIAS" --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KEY_PASS" --out build/ghstore.apk build/aligned.apk

cp build/ghstore.apk "build/ghstore-$FLAVOR.apk"
echo "== done ($FLAVOR) =="
ls -lh build/ghstore-$FLAVOR.apk
$BT/apksigner verify --print-certs build/ghstore.apk | head -5
