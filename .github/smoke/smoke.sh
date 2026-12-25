#!/bin/bash
# Emülatörde Lumio'yu kurar, her ekranı açar, ekran görüntüsü ve çökme kaydı toplar.
set -u
OUT=smoke-out; mkdir -p $OUT
adb root || true; sleep 4; adb wait-for-device
adb install -r -g app/build/outputs/apk/standart/debug/app-standart-debug.apk 2>&1 | tee $OUT/install.txt
adb logcat -c
P=com.dragony.lumio
screens="
home:$P/.ui.HomeActivity
settings:$P/.ui.SettingsActivity
account:$P/.ui.AccountActivity
orbit:$P/com.orbit.game.MainActivity
ilac:$P/com.dragony.ilachatirlatici.ui.MainActivity
deprem:$P/com.dragony.depremcantasi.ui.MainActivity
fatura:$P/com.dragony.faturatakibi.ui.MainActivity
buzzly:$P/com.cagri.titresim.MainActivity
booster:$P/com.dragony.sesyukseltici.MainActivity
su:$P/com.dragony.sutakibi.ui.MainActivity
alisveris:$P/com.dragony.alisverislistesi.ui.MainActivity
odak:$P/com.dragony.odakzamanlayici.ui.MainActivity
notlar:$P/com.dragony.notlar.ui.MainActivity
butce:$P/com.dragony.butcetakibi.ui.MainActivity
uyku:$P/com.dragony.uykualarm.ui.MainActivity
gunler:$P/com.dragony.onemligunler.ui.MainActivity
birim:$P/com.dragony.birimcevirici.ui.MainActivity
qr:$P/com.dragony.qrokuyucu.ui.MainActivity
gunluk:$P/com.dragony.gunluk.ui.MainActivity
habit:$P/com.dragony.aliskanliktakibi.ui.MainActivity
arac:$P/com.dragony.aracbakim.ui.MainActivity
tarif:$P/com.dragony.tarifdefteri.ui.MainActivity
bitki:$P/com.dragony.bitkibakimi.ui.MainActivity
"
for t in 0 1 2 3 4; do
  adb shell am start -W -n $P/.ui.HomeActivity --ei lumio_tab $t >/dev/null 2>&1
  sleep 6
  adb exec-out screencap -p > $OUT/tab$t.png
done
adb shell am force-stop $P; sleep 2
for s in $screens; do
  name=${s%%:*}; comp=${s#*:}
  echo "=== $name ($comp)" | tee -a $OUT/steps.txt
  adb shell am start -W -n "$comp" 2>&1 | tee -a $OUT/steps.txt
  sleep 12
  adb exec-out screencap -p > $OUT/$name.png
  adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1 | tee -a $OUT/steps.txt
  adb shell am force-stop $P
  sleep 2
done
# koyu tema: seçili segment yazısı okunuyor mu
adb shell cmd uimode night yes; sleep 3
for s in birimset:$P/com.dragony.birimcevirici.ui.SettingsActivity qrset:$P/com.dragony.qrokuyucu.ui.SettingsActivity faturaset:$P/com.dragony.faturatakibi.ui.SettingsActivity; do
  name=${s%%:*}; comp=${s#*:}
  adb shell am start -W -n "$comp" >/dev/null 2>&1; sleep 8
  adb exec-out screencap -p > $OUT/${name}_dark.png
  adb shell am force-stop $P; sleep 2
done
adb shell cmd uimode night no; sleep 2
# ana ekrandan bir karta dokunma: ilk kart (ORBİT) ve ikinci kart
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 8
adb exec-out screencap -p > $OUT/launch.png
OUT=$OUT bash .github/smoke/backup.sh || true
adb shell dumpsys alarm > $OUT/alarms.txt 2>&1 || true
echo "--- lumio alarmları: $(grep -c 'com.dragony.lumio' $OUT/alarms.txt)" | tee -a $OUT/steps.txt
adb shell dumpsys notification > $OUT/notif.txt 2>&1 || true
adb logcat -d -b crash > $OUT/crash.txt
adb logcat -d '*:E' > $OUT/errors.txt
adb logcat -d > $OUT/full.txt
echo "--- crash buffer ---"; head -150 $OUT/crash.txt
echo "--- orbit / webview / activity manager ---"
grep -iE "orbit|chromium|cr_|webview|ActivityTaskManager: (Displayed|Force|Activity)|Process .*has died|Killing|ANR" $OUT/full.txt | head -150
