#!/data/data/com.termux/files/usr/bin/bash
# tviptv kurulum (Termux). Tek komut:
#   curl -sL https://raw.githubusercontent.com/yuzay26-del/tviptv/main/install.sh | bash
set -e
REPO="https://raw.githubusercontent.com/yuzay26-del/tviptv/main"
DIR="$HOME/tviptv"
SRC="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" 2>/dev/null && pwd || echo .)"

command -v python >/dev/null || pkg install -y python
command -v curl   >/dev/null || pkg install -y curl
mkdir -p "$DIR" "$HOME/.termux/boot" "$PREFIX/bin"

for f in tviptv.py tviptv; do
  if [ -f "$SRC/$f" ]; then cp "$SRC/$f" "$DIR/$f"; else curl -fsSL "$REPO/$f" -o "$DIR/$f"; fi
  sed -i 's/\r$//' "$DIR/$f"
done
chmod +x "$DIR/tviptv" "$DIR/tviptv.py"
ln -sf "$DIR/tviptv" "$PREFIX/bin/tviptv"

# Acilista otomatik baslat (Termux:Boot uygulamasi gerekli)
cat > "$HOME/.termux/boot/30-tviptv" <<'EOF'
#!/data/data/com.termux/files/usr/bin/bash
termux-wake-lock
sleep 20
"$HOME/tviptv/tviptv" start
EOF
chmod +x "$HOME/.termux/boot/30-tviptv"

tviptv restart
echo
echo "Kuruldu. IPTV uygulamasina su adresi ekleyin:"
tviptv url
echo "Ilk liste ~1-2 dk icinde hazir olur:  tviptv log"
