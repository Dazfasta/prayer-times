<p align="center"><img src="mac/icon.iconset/icon_128x128@2x.png" width="104" alt=""></p>
<h1 align="center">Prayer Times</h1>
<p align="center"><b>The next prayer, always in sight.</b><br>A small, calm app for your computer and your phone.</p>
<p align="center">Free &nbsp;·&nbsp; No ads &nbsp;·&nbsp; No account &nbsp;·&nbsp; No GPS &nbsp;·&nbsp; Works offline</p>

<p align="center"><a href="docs/demo.mp4"><img src="docs/demo.webp" alt="Prayer Times on the computer and on an Android phone: the countdown, light and dark, the Hijri calendar, the Qibla and the notifications"></a></p>

<p align="center">
<a href="https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.exe"><img src="docs/get-windows.png" width="200" alt="Download for Windows 10 and 11"></a>
<a href="https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.apk"><img src="docs/get-android.png" width="200" alt="Download for Android 8 or newer"></a>
<a href="https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.dmg"><img src="docs/get-mac.png" width="200" alt="Download for macOS 13 or newer"></a>
<a href="https://github.com/Dazfasta/prayer-times/releases/latest"><img src="docs/get-linux.png" width="200" alt="Download for Linux"></a>
</p>
<p align="center"><a href="#installing">How to install it</a></p>

## What it is

Choose your country and your city once. After that Prayer Times shows today's prayers, marks the next one and counts down to it, second by second. It stays small and out of the way.

| What you get | |
|:--|:--|
| ⏳ **Countdown** | Today's times, and the time left to the next prayer. |
| 🌍 **Over 32,000 cities** | In 246 countries and territories, each with its own local time. |
| 🧭 **Your method** | The usual one for your country is chosen for you. Pick another of the 19 whenever you like, and later Asr (Hanafi). |
| 🔔 **Quiet notifications** | When a prayer begins, or some minutes before. Off until you turn them on. |
| 🗣️ **22 languages** | With Arabic, Persian and Urdu from right to left. |
| 🔒 **Private** | You choose the city yourself, so it never asks where you are. It goes online only to look for a new version, and on Android for word that the moon of Ramadan or Eid has been sighted. |

## On your phone

<p align="center"><img src="docs/android.png" alt="On Android: the times in dark and light, the Hijri calendar, the Qibla, the notifications"></p>

The Android app also has a **Hijri calendar** with Ramadan, Eid and other special days, a **Qibla compass**, light and dark, and a widget for the home screen. You choose which prayers to be told about.

## On your computer

<p align="center"><img src="docs/windows.png" width="49%" alt="On the Windows desktop"> <img src="docs/mac.png" width="49%" alt="On Mac"></p>

On **Windows** it lies on the desktop, on **Mac** it lives in the menu bar, and on **Linux** it is a little window. It folds up to just the countdown when you want even less.

## In your language

<p align="center"><img src="docs/languages.png" alt="The app in Arabic, Turkish, Indonesian and French"></p>

Albanian, Arabic, Bengali, Bosnian, Chinese, Dutch, English, French, German, Hindi, Indonesian, Italian, Malay, Persian, Polish, Portuguese, Russian, Somali, Spanish, Swedish, Turkish and Urdu.

## Where the times come from

The times are **calculated** from the position of the sun in your city, with the published angles of the authorities that Muslims already use.

| Where | Method |
|:--|:--|
| Most countries, for example in Europe | Muslim World League |
| Saudi Arabia | Umm al-Qura, Makkah |
| Türkiye | Diyanet |
| Egypt | Egyptian General Authority |
| Pakistan, India, Bangladesh | University of Islamic Sciences, Karachi |
| North America | ISNA |
| Malaysia | JAKIM |

There are 19 in all. The one in use is shown in the settings, and you can change it there.

> [!NOTE]
> **No calculation is 100 % exact for everyone.** Methods differ, mostly for Fajr and Isha, and your mosque may use its own timetable that differs by some minutes. If it does, follow your mosque. The dates in the Hijri calendar are calculated too, and the moon decides.

Is your city wrong? Please [tell me](https://github.com/Dazfasta/prayer-times/issues), and by how much.

<details>
<summary><b>Light nights, midnight sun and polar night</b></summary>
<br>

- **Light nights:** where the sky never gets dark enough, Fajr and Isha are at most a part of the night from sunrise and sunset (the angle divided by 60).
- **Midnight sun and polar night:** the times follow the nearest latitude where the sun rises and sets that day. The app tells you when it does this.

</details>

## Installing

The app is free and not signed, so Windows and Mac ask you the first time.

| System | What to do |
|:--|:--|
| **Windows 10 / 11** | Open [PrayerTimes.exe](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.exe). It is one file, nothing to install. If it says "Windows protected your PC", press *More info*, then *Run anyway*. |
| **Android 8 or newer** | Open [PrayerTimes.apk](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.apk) on the phone and allow the browser to install it. |
| **macOS 13 or newer** | Open [PrayerTimes.dmg](https://github.com/Dazfasta/prayer-times/releases/latest/download/PrayerTimes.dmg) and drag the app to Applications. Open it once, then go to *System Settings → Privacy & Security* and press *Open Anyway*. Apple silicon and Intel. |
| **Ubuntu 24.04+, Debian 13+, Mint 22+** | The `.deb` on the [release page](https://github.com/Dazfasta/prayer-times/releases/latest). |
| **Fedora, openSUSE** | The `.rpm` on the [release page](https://github.com/Dazfasta/prayer-times/releases/latest). |
| **Arch and others** | `git clone https://github.com/Dazfasta/prayer-times && ./prayer-times/install.sh` |

## How it is made

The ideas, the design choices and the testing are mine. The code is written with AI (Claude): Python and GTK 4 on Linux, C# on Windows, Swift on Mac and Java on Android. All four are checked against the same 3,000 times.

The translations are made with AI too, and have not been read by a native speaker of every language. If something sounds wrong, please [say so](https://github.com/Dazfasta/prayer-times/issues); all the words are in [one file](tools/words.txt).

The city list comes from [GeoNames](https://www.geonames.org) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)), shortened and with some names changed.

## Support

If it is useful to you: <a href="https://ko-fi.com/dazfasta">a gift on Ko-fi</a>, or a ⭐ so that others find it.

Also from me: [Hypermouse](https://github.com/Dazfasta/hypermouse) (mouse buttons) and [Dayscape](https://github.com/Dazfasta/dayscape) (wallpapers that follow the sun, like the one in the pictures).

Licensed under the [GPL-3.0-or-later](LICENSE).
