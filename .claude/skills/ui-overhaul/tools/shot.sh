#!/bin/bash
# shot.sh <nova|odin|thor|thorb> <name> [keycode ...] -> $ARGOSY_SHOTS/<name>-s.png
D=${ARGOSY_SHOTS:-/tmp/argosy-shots}
mkdir -p "$D"
dev=$1; name=$2; shift 2
case $dev in
  nova) s=51177912; disp=""; rot=270;;
  odin) s=d8b534ea; disp=""; rot=270;;
  thor) s=61e3e753; disp="-d 4630946441858561667"; rot=90;;
  thorb) s=61e3e753; disp="-d 4630946482288158084"; rot=90;;
  *) echo "unknown device $dev"; exit 1;;
esac
for k in "$@"; do adb -s $s shell input keyevent $k; sleep 0.6; done
sleep 1.2
adb -s $s exec-out screencap -p $disp > "$D/$name.png"
w=$(sips -g pixelWidth "$D/$name.png" | awk '/pixelWidth/{print $2}')
h=$(sips -g pixelHeight "$D/$name.png" | awk '/pixelHeight/{print $2}')
if [ "$w" -gt "$h" ]; then rot=0; fi
sips -r $rot -Z 1100 "$D/$name.png" --out "$D/$name-s.png" >/dev/null
echo "$D/$name-s.png"
