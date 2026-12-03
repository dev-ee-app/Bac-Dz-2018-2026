#!/data/data/com.termux/files/usr/bin/bash
# ============================================================
#  بناء APK داخل Termux مباشرة (بدون Android SDK / بدون Gradle)
#  الموضوعات والحلول — بكالوريا الجزائر
# ============================================================
set -e
cd "$(dirname "$0")"

OUT_NAME="BacAlgerie-v1.0.0.apk"

# ---------- 1) تبعيات Termux ----------
echo "==> [1/6] تثبيت تبعيات البناء (openjdk-17, kotlin, aapt, d8, apksigner)"
pkg install -y openjdk-17 kotlin aapt d8 apksigner python wget 2>/dev/null || true

# ---------- 2) android.jar من Google ----------
AJAR="$HOME/android-jar"
if [ ! -f "$AJAR/android.jar" ]; then
    echo "==> [2/6] تنزيل android.jar (API 36) من dl.google.com — مرة واحدة فقط"
    mkdir -p "$AJAR"
    wget -q --show-progress -O "$AJAR/platform36.zip" \
        "https://dl.google.com/android/repository/platform-36_r01.zip"
    ( cd "$AJAR" && python3 -c "
import zipfile
z = zipfile.ZipFile('platform36.zip')
for n in z.namelist():
    if n.endswith('android.jar'):
        open('android.jar','wb').write(z.read(n))
        print('extracted:', n)
        break
" && rm -f "$AJAR/platform36.zip" )
fi
if [ ! -f "$AJAR/android.jar" ]; then
    echo "!! فشل استخراج android.jar"; exit 1
fi

# ---------- 3) تجميع الموارد ----------
echo "==> [3/6] aapt: تجميع الموارد + الأصول"
rm -rf build && mkdir -p build
aapt package -f \
    -M app/src/main/AndroidManifest.xml \
    -S app/src/main/res \
    -A app/src/main/assets \
    -I "$AJAR/android.jar" \
    --min-sdk-version 24 --target-sdk-version 36 \
    -F build/base.apk

# ---------- 4) ترجمة Kotlin ----------
echo "==> [4/6] kotlinc: ترجمة الكود (قد يستغرق دقائق على الهاتف)"
kotlinc app/src/main/java/dz/bacprep/app/*.kt \
    -cp "$AJAR/android.jar" \
    -include-runtime -jvm-target 17 \
    -d build/classes.jar

echo "==> d8: تحويل إلى DEX"
d8 --release --min-api 24 --lib "$AJAR/android.jar" --output build build/classes.jar

# إضافة classes.dex إلى APK
( cd build && aapt add base.apk classes.dex )

# ---------- 5) المحاذاة ----------
echo "==> [5/6] محاذاة الـ APK (بديل zipalign)"
python3 tools/align_apk.py build/base.apk build/aligned.apk

# ---------- 6) التوقيع ----------
echo "==> [6/6] توليد مفتاح التوقيع والتوقيع"
KEYSTORE="$HOME/bac-release.jks"
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -alias backey -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass bacalgerie123 -keypass bacalgerie123 \
        -dname "CN=BacAlgerie, OU=Bac, O=BacAlgerie, L=Alger, ST=Alger, C=DZ"
    echo "   ملاحظة: احتفظ بنسخة من $KEYSTORE — ستحتاجه لتحديثات Play"
fi
apksigner sign --ks "$KEYSTORE" \
    --ks-pass pass:bacalgerie123 --key-pass pass:bacalgerie123 \
    --ks-key-alias backey \
    --out "$OUT_NAME" build/aligned.apk
apksigner verify --print-certs "$OUT_NAME" || true

echo ""
echo "✅ تم البناء بنجاح: $(pwd)/$OUT_NAME"
echo "   للتثبيت: termux-open $OUT_NAME  (ثم اسمح بتثبيت التطبيقات من المصدر)"
