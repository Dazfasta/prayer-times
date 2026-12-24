<p align="center"><img src="mac/icon.iconset/icon_128x128.png" width="96" alt=""></p>
<h1 align="center">Prayer Times</h1>
<p align="center">Prayer times for over 32,000 cities all over the world, with a countdown to the next prayer.<br>Free and open source, for Windows, Mac, Linux and Android. Works without internet.</p>

<p align="center"><a href="docs/demo.mp4"><img src="docs/demo.webp" alt="Prayer Times on the computer and on an Android phone: the countdown, light and dark, the Hijri calendar, the Qibla and the notifications"></a></p>
<p align="center"><b>Free. No ads, no account, no tracking.</b></p>

## Download

| | |
|---|---|
| **Windows 10 / 11** | [PrayerTimes.exe](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.exe) – one file, nothing to install |
| **Android 8 or newer** | [PrayerTimes.apk](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.apk) – open it on the phone and allow the browser to install it |
| **macOS 13 or newer** (Apple silicon and Intel) | [PrayerTimes.dmg](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.dmg) – open it and drag the app to Applications |
| **Ubuntu 24.04+, Debian 13+, Mint 22+** | the `.deb` on the [release page](https://github.com/Dazfasta/prayer-times/releases/latest) |
| **Fedora, openSUSE** | the `.rpm` on the [release page](https://github.com/Dazfasta/prayer-times/releases/latest) |
| **Arch and others** | `git clone https://github.com/Dazfasta/prayer-times && ./prayer-times/install.sh` |

The app is not signed, so the first time:
**Windows** says "Windows protected your PC": press *More info*, then *Run anyway*.
**Mac**: open it once, then go to *System Settings → Privacy & Security* and press *Open Anyway*.

## What it does

- **Country first, then city**, with search. 246 countries and territories.
- **The city's own time**, summer time included. If you follow a city far away, its clock is shown too.
- **The usual method for each country** is chosen for you: Umm al-Qura, Diyanet, Karachi, Egypt, ISNA, Muslim World League and more. You can pick another one, and later Asr (Hanafi).
- **A notification** when it is time to pray, or a while before, for example 10 and 5 minutes. You choose with the bell.
- **On Android** also a Hijri calendar with Ramadan and Eid, and a compass to the Qibla.
- **Small**: a widget on the desktop in Windows, the menu bar on Mac, a little window on Linux that folds to just the countdown.
- **Private**: no account, no ads, no tracking. It only goes online to ask GitHub for a new version.
- **22 languages**, with the names of countries and larger cities too: Arabic, Bengali, Bosnian, Chinese, Dutch, English, French, German, Hindi, Indonesian, Italian, Malay, Persian, Polish, Portuguese, Russian, Somali, Spanish, Swedish, Turkish, Albanian and Urdu. Arabic, Persian and Urdu are shown from right to left.

<p align="center"><img src="docs/languages.png" alt="The app in Arabic, Turkish, Russian and French"></p>

<p align="center"><img src="docs/windows.png" width="46%" alt="On the Windows desktop"> <img src="docs/mac.png" width="46%" alt="On Mac"></p>
<p align="center"><img src="docs/android.png" alt="On Android: the times in dark and light, the Hijri calendar, the Qibla, the notifications"></p>
<p align="center"><img src="docs/linux.png" alt="On Linux: choose a country, choose a city, and see the times"></p>

## About the times

The times are **calculated** from the position of the sun. Your mosque may use its own timetable and differ by some minutes. If it does, follow your mosque.

- **Where they come from:** the published angles of the authorities and organisations that Muslims already use: Umm al-Qura (Makkah), Muslim World League, Diyanet (Türkiye), the Egyptian General Authority, the University of Islamic Sciences in Karachi, ISNA (North America), JAKIM (Malaysia) and more, 19 methods in all.
- **Automatic** picks the one that is usual in the country you choose, and its name is shown in the settings. You can always choose another one, and later Asr (Hanafi).
- **Not 100 % exact:** methods differ, mostly for Fajr and Isha, and the times have not been compared with an official timetable in every country. **Please [tell me](https://github.com/Dazfasta/prayer-times/issues) if your city is wrong**, and by how much.
- **Light nights:** where the sky never gets dark enough, Fajr and Isha are at most a part of the night from sunrise and sunset (the angle divided by 60).
- **Midnight sun and polar night:** the times follow the nearest latitude where the sun rises and sets that day. The app tells you when it does this.

## How it is made

The ideas, the design choices and the testing are mine. The code is written with AI (Claude): Python and GTK 4 on Linux, C# on Windows, Swift on Mac. The three versions are checked against the same 3,000 times at every change.

The city list comes from [GeoNames](https://www.geonames.org) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)), shortened and with some names changed.

The translations are made with AI too, and have not been read by a native speaker of every language. If something sounds wrong, please [say so](https://github.com/Dazfasta/prayer-times/issues); all the words are in [one file](tools/words.txt).

## Support

If it is useful to you: <a href="https://ko-fi.com/dazfasta">Ko-fi</a>, or a ⭐ so that others find it.

Also by me: [Hypermouse](https://github.com/Dazfasta/hypermouse) (mouse buttons) and [Dayscape](https://github.com/Dazfasta/dayscape) (wallpapers that follow the sun).

## License

[GPL-3.0-or-later](LICENSE)
