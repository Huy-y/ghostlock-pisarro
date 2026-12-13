#!/system/bin/sh
# Must run inside su: adb shell su -c sh /data/local/tmp/is-root.sh
id; [ "$(id -u)" = 0 ] || { echo "[-] not root"; exit 1; }; echo "[+] root active"
