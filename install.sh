#!/bin/sh
# Prayer Times installer – installs for the current user only.
#   ./install.sh            install or update
#   ./install.sh uninstall  remove it again
set -e
APP=io.github.dazfasta.PrayerTimes
HERE=$(cd "$(dirname "$0")" && pwd)
DEST="$HOME/.local/lib/prayer-times"
BIN="$HOME/.local/bin/prayer-times"
DESKTOP="$HOME/.local/share/applications/$APP.desktop"
ICON="$HOME/.local/share/icons/hicolor/256x256/apps/$APP.png"

if [ "$1" = "uninstall" ]; then
    pkill -f "prayer-times/src/remind.py" 2>/dev/null || true
    rm -rf "$DEST" "$BIN" "$DESKTOP" "$ICON" "${XDG_CONFIG_HOME:-$HOME/.config}/autostart/$APP.Reminder.desktop"
    echo "Prayer Times is removed. Your settings are in ~/.config/prayer-times (delete them if you like)."
    exit 0
fi

if ! python3 -c 'import gi; gi.require_version("Gtk","4.0"); gi.require_version("Adw","1"); from gi.repository import Adw' 2>/dev/null; then
    . /etc/os-release
    case " $ID $ID_LIKE " in
        *" arch "*)   CMD="pacman -S --needed --noconfirm python-gobject gtk4 libadwaita" ;;
        *" debian "*|*" ubuntu "*) CMD="apt-get install -y python3-gi gir1.2-gtk-4.0 gir1.2-adw-1" ;;
        *" fedora "*) CMD="dnf install -y python3-gobject gtk4 libadwaita" ;;
        *suse*)       CMD="zypper --non-interactive install python3-gobject typelib-1_0-Gtk-4_0 typelib-1_0-Adw-1" ;;
        *) echo "Please install: Python GObject, GTK 4 and libadwaita"; exit 1 ;;
    esac
    echo "Installing what Prayer Times needs (asks for your password)…"
    if command -v pkexec >/dev/null; then pkexec $CMD; else sudo $CMD; fi
fi

rm -rf "$DEST"
mkdir -p "$DEST/data" "$(dirname "$BIN")" "$(dirname "$DESKTOP")" "$(dirname "$ICON")"
cp -r "$HERE/src" "$DEST/"
cp -r "$HERE/data/cities.txt" "$HERE/data/lang.txt" "$HERE/data/alarm.wav" "$HERE/data/names" "$DEST/data/"
find "$DEST" -name __pycache__ -prune -exec rm -rf {} +
printf '#!/bin/sh\nexec python3 -I "%s/src/app.py" "$@"\n' "$DEST" > "$BIN"
chmod +x "$BIN"
sed "s|^Exec=.*|Exec=$BIN|" "$HERE/data/$APP.desktop" > "$DESKTOP"
cp "$HERE/data/icons/$APP.png" "$ICON"
update-desktop-database "$(dirname "$DESKTOP")" 2>/dev/null || true
gtk-update-icon-cache -f -t "$HOME/.local/share/icons/hicolor" 2>/dev/null || true
echo "Prayer Times is installed – find it in your app menu."
