#!/bin/sh
# Builds prayer-times_<ver>_all.deb and prayer-times-<ver>-1.noarch.rpm into OUT (default: dist/).
# Needs dpkg-deb and rpmbuild. Used by .github/workflows/build.yml.
set -e
HERE=$(cd "$(dirname "$0")/.." && pwd)
OUT=$(mkdir -p "${1:-$HERE/dist}" && cd "${1:-$HERE/dist}" && pwd)
APP=io.github.dazfasta.PrayerTimes
VER=$(sed -n 's/^VERSION = "\(.*\)"/\1/p' "$HERE/src/core.py")
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
R="$TMP/root"
mkdir -p "$R/usr/share/prayer-times/data" "$R/usr/bin" "$R/usr/share/applications" "$R/usr/share/icons/hicolor/256x256/apps" "$R/usr/share/metainfo"
cp -r "$HERE/src" "$R/usr/share/prayer-times/"
cp -r "$HERE/data/cities.txt" "$HERE/data/lang.txt" "$HERE/data/alarm.wav" "$HERE/data/names" "$R/usr/share/prayer-times/data/"
find "$R" -name __pycache__ -prune -exec rm -rf {} +
printf '#!/bin/sh\nexec python3 -I /usr/share/prayer-times/src/app.py "$@"\n' > "$R/usr/bin/prayer-times"
cp "$HERE/data/$APP.desktop" "$R/usr/share/applications/"
cp "$HERE/data/icons/$APP.png" "$R/usr/share/icons/hicolor/256x256/apps/"
sed "s|@VERSION@|$VER|" "$HERE/packaging/$APP.metainfo.xml" > "$R/usr/share/metainfo/$APP.metainfo.xml"
chmod -R u=rwX,go=rX "$R"; chmod 755 "$R/usr/bin/prayer-times"
SUMMARY="Prayer times for cities all over the world"
DESC="Choose a country, then a city, and see the day's prayer times with a countdown to the next one. Everything is worked out on your computer, so it works without internet."

D="$TMP/deb"; cp -a "$R" "$D"; mkdir -p "$D/DEBIAN"
cat > "$D/DEBIAN/control" <<CTL
Package: prayer-times
Version: $VER
Architecture: all
Maintainer: Dazfasta <Dazfasta@users.noreply.github.com>
Depends: python3 (>= 3.10), ca-certificates, tzdata, python3-gi, gir1.2-gtk-4.0 (>= 4.12), gir1.2-adw-1 (>= 1.5)
Section: utils
Priority: optional
Homepage: https://github.com/Dazfasta/prayer-times
Installed-Size: $(du -sk "$R" | cut -f1)
Description: $SUMMARY
 $DESC
CTL
dpkg-deb --root-owner-group --build "$D" "$OUT/prayer-times_${VER}_all.deb" >/dev/null

S="$TMP/rpm"; mkdir -p "$S/SPECS"
cat > "$S/SPECS/prayer-times.spec" <<SPEC
%global __requires_exclude_from ^/usr/share/prayer-times/.*$
Name:      prayer-times
Version:   $VER
Release:   1
Summary:   $SUMMARY
License:   GPL-3.0-or-later
URL:       https://github.com/Dazfasta/prayer-times
BuildArch: noarch
Requires:  python3 >= 3.10
Requires:  python3-gobject
Requires: (tzdata or timezone)
Requires: (typelib-1_0-Gtk-4_0 if openSUSE-release)
Requires: (gtk4 or openSUSE-release)
Requires: (typelib-1_0-Adw-1 if openSUSE-release)
Requires: (libadwaita or openSUSE-release)

%description
$DESC

%install
cp -a $R/. %{buildroot}/

%files
/usr/bin/prayer-times
/usr/share/prayer-times
/usr/share/applications/$APP.desktop
/usr/share/icons/hicolor/256x256/apps/$APP.png
/usr/share/metainfo/$APP.metainfo.xml
SPEC
rpmbuild --quiet -bb --define "_topdir $S" --define "_rpmdir $OUT" --define "_build_name_fmt %%{NAME}-%%{VERSION}-%%{RELEASE}.%%{ARCH}.rpm" \
    --define "__brp_mangle_shebangs %{nil}" --define "debug_package %{nil}" "$S/SPECS/prayer-times.spec"
ls -l "$OUT"
