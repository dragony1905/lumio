#!/bin/bash
# Yedekleme testi: Ayarlar'dan yedek al, dosya seçicide kaydet, sonra aynı dosyadan geri yükle.
set -u
OUT=${OUT:-smoke-out}; P=com.dragony.lumio
log() { echo "[yedek] $*" | tee -a $OUT/backup.txt; }
# metni (büyük/küçük harf duyarsız) içeren ilk düğümün ortasına dokun
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > $OUT/ui_last.xml
  python3 - "$1" $OUT/ui_last.xml <<'PY' > /tmp/xy.txt
import sys,re
pat=re.compile(sys.argv[1],re.I); s=open(sys.argv[2],encoding='utf-8',errors='ignore').read()
nodes=re.findall(r'<node [^>]*>',s)
def pick(attr):
    for n in nodes:
        t=re.search(' '+attr+r'="([^"]*)"',n)
        if t and pat.search(t.group(1)):
            b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
            if b:
                x1,y1,x2,y2=map(int,b.groups()); return f"{(x1+x2)//2} {(y1+y2)//2}"
# önce görünen yazı, sonra açıklama (önizleme düğmesine dokunmamak için)
r=pick('text') or pick('content-desc')
if r: print(r)
PY
  if [ -s /tmp/xy.txt ]; then adb shell input tap $(cat /tmp/xy.txt); log "dokunuldu: $1 $(cat /tmp/xy.txt)"; return 0; fi
  log "bulunamadı: $1"; return 1
}
# bir not bırak ki geri yüklemede veri olduğu görülsün
adb shell am start -W -n $P/.ui.SettingsActivity >/dev/null 2>&1; sleep 5
WH=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1); W=${WH%x*}; H=${WH#*x}
log "ekran $W x $H"
for i in 1 2 3 4; do adb shell input swipe $((W/2)) $((H*8/10)) $((W/2)) $((H*2/10)) 300; sleep 1; done
adb exec-out screencap -p > $OUT/settings_backup.png
tap_text '^(Back up all apps|Tüm uygulamaları yedekle)$' || true
sleep 5; adb exec-out screencap -p > $OUT/backup_picker.png
tap_text '^(SAVE|Save|KAYDET|Kaydet)$' || true
sleep 6; adb exec-out screencap -p > $OUT/backup_saved.png
F=$(adb shell ls /sdcard/Download 2>/dev/null | tr -d '\r' | grep lumio-yedek | head -1)
log "yedek dosyası: ${F:-YOK}"
[ -n "$F" ] && adb shell ls -l "/sdcard/Download/$F" | tee -a $OUT/backup.txt
[ -n "$F" ] && adb pull "/sdcard/Download/$F" $OUT/yedek.zip >/dev/null 2>&1 && unzip -l $OUT/yedek.zip | tail -5 | tee -a $OUT/backup.txt
# geri yükle
PID1=$(adb shell pidof $P | tr -d '\r')
tap_text '^(Restore from backup|Yedekten geri yükle)$' || true
sleep 5; adb exec-out screencap -p > $OUT/restore_picker.png
for k in 1 2 3; do
  tap_text 'lumio-yed' || true
  sleep 4
  adb shell dumpsys activity activities | grep -q "topResumedActivity.*documentsui" || break
done
sleep 1; adb exec-out screencap -p > $OUT/restore_confirm.png
tap_text '^(Restore|Geri yükle)$' || true
sleep 10; adb exec-out screencap -p > $OUT/restore_after.png
PID2=$(adb shell pidof $P | tr -d '\r')
log "süreç önce=$PID1 sonra=$PID2"
adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1 | tee -a $OUT/backup.txt
