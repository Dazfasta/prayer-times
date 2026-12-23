@echo off
rem Builds PrayerTimes.exe with the compiler that comes with Windows.
cd /d "%~dp0"
set F=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319
setlocal enabledelayedexpansion
set N=
for %%f in (..\data\names\*.txt) do set N=!N! /resource:%%f,%%~nxf
"%F%\csc.exe" /nologo /target:winexe /optimize+ /platform:anycpu /codepage:65001 /win32icon:icon.ico /out:PrayerTimes.exe /resource:..\data\cities.txt,cities.txt /resource:zones.txt,zones.txt /resource:..\data\lang.txt,lang.txt /resource:..\data\alarm.wav,alarm.wav %N% /r:"%F%\WPF\PresentationFramework.dll" /r:"%F%\WPF\PresentationCore.dll" /r:"%F%\WPF\WindowsBase.dll" /r:"%F%\System.Xaml.dll" PrayerTimes.cs Times.cs
