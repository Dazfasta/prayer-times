"""Uses the app the way a person does, on a pretend phone, and takes pictures."""
import datetime, re, subprocess, sys, time, os
OUT = "pictures"; os.makedirs(OUT, exist_ok=True); PKG = "io.github.dazfasta.prayertimes"
def sh(*a): return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, timeout=60).stdout
def shot(n): open(f"{OUT}/{n}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)
def nodes():
    for _ in range(4):
        sh("rm", "-f", "/sdcard/u.xml"); sh("uiautomator", "dump", "/sdcard/u.xml"); x = sh("cat", "/sdcard/u.xml")
        if "<node" in x: return [(m[1], m[2], *map(int, m.groups()[2:])) for m in re.finditer(r'<node[^>]*? text="([^"]*)"[^>]*? content-desc="([^"]*)"[^>]*? bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)]
        time.sleep(1)
    return []
def at(t):                                                      # MMDDhhmmYYYY.ss, Swedish winter time, whatever zone the phone thinks it is in
    d = datetime.datetime.strptime(t, "%m%d%H%M%Y.%S").replace(tzinfo=datetime.timezone(datetime.timedelta(hours=1))); sh("date", "@%d" % d.timestamp())
where = {}
def tap(t, wait=1.5):
    if t == "Inställningar" and t in where: sh("input", "tap", *where[t]); time.sleep(wait); return True      # the page ticks, so it cannot always be read
    for a, b, x, y, x2, y2 in nodes():
        if t == "Notis" and b == t: where["Inställningar"] = (str(x2 + (x2 - x) // 2), str((y + y2) // 2))
        if t in (a, b): sh("input", "tap", str((x + x2) // 2), str((y + y2) // 2)); time.sleep(wait); return True
    print("NOT FOUND:", t, [n[0] or n[1] for n in nodes()]); bad.append(t); return False
bad = []
print(subprocess.run(["adb", "install", "-r", "android/build/PrayerTimes.apk"], capture_output=True, text=True).stdout)
sh("settings", "put", "global", "auto_time", "0"); sh("settings", "put", "global", "auto_time_zone", "0"); sh("settings", "put", "global", "hide_error_dialogs", "1"); 
for _ in range(20):                                             # a phone that has just started does not always listen
    sh("cmd", "alarm", "set-timezone", "Europe/Stockholm")
    if "Stockholm" in sh("getprop", "persist.sys.timezone"): break
    time.sleep(2)
else: sys.exit("the time zone could not be set")
sh("settings", "put", "system", "time_12_24", "24")
at("122312052026.00"); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET")
sh("cmd", "locale", "set-app-locales", PKG, "--locales", "sv-SE")
print(sh("am", "start", "-W", "-n", PKG + "/.MainActivity")); time.sleep(4); shot("1-land")
tap("Sök stad"); sh("input", "text", "stockh"); time.sleep(2); shot("2-sok"); tap("Stockholm", 2); shot("3-appen")
tap("Notis"); shot("4-notis-av")
sw = [n for n in nodes() if n[1] == "Notis"]
sh("input", "tap", str((sw[-1][2] + sw[-1][4]) // 2), str((sw[-1][3] + sw[-1][5]) // 2)); time.sleep(2); shot("5-fraga")
for t in ("Allow", "Tillåt"):
    if any(t == n[0] for n in nodes()): tap(t, 1.2); break
shot("6-notis"); tap("10 minuter innan"); time.sleep(1); shot("7-val"); tap("Egen tid", 2); sh("input", "text", "7"); shot("7-val2"); sh("input", "keyevent", "66"); time.sleep(2); shot("7-val3"); tap("7 minuter innan"); sh("input", "keyevent", "4"); time.sleep(1)
tap("Inställningar"); shot("8-meny"); tap("Visa klockan"); sh("input", "keyevent", "4"); time.sleep(1); shot("8-klocka")
for t in ("Add to home screen", "Add automatically", "Add"):
    if any(t == n[0] for n in nodes()): tap(t, 2); break
print([n[0] or n[1] for n in nodes()]); sh("input", "keyevent", "3"); time.sleep(4); shot("10-hem"); sh("input", "swipe", "900", "1000", "100", "1000", "200"); time.sleep(3); shot("10-hem2")
w = sh("dumpsys", "appwidget"); print("widget placed:", "Widget" in w.split("Widgets:")[-1].split("Hosts:")[0])
a = sh("dumpsys", "alarm"); print("\n".join(l for l in a.split("\n") if PKG in l)[:1500])
sh("cmd", "notification", "cancel_all"); sh("service", "call", "notification", "1")
at("122312322026.57"); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(6); shot("11-tio-innan")
print("10 before:", re.findall(r"android.title=String \((.*?)\)", sh("dumpsys", "notification", "--noredact")))
at("122312422026.57"); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(7); shot("12-gar-in")
n = re.findall(r"android.title=String \((.*?)\)", sh("dumpsys", "notification", "--noredact")); print("begins:", n)
if not any("dags" in x for x in n): bad.append("notification")
time.sleep(20)
pid = sh("pidof", PKG).strip(); print("pid", pid)
if pid:
    stat = lambda: sum(map(int, sh("cat", f"/proc/{pid}/stat").rsplit(")", 1)[1].split()[11:13]))
    x = stat(); time.sleep(30); print("CPU in the background, 30 s:", stat() - x, "ticks of 3000"); print(sh("dumpsys", "meminfo", PKG)[-900:])
print(sh("logcat", "-d", "-b", "crash")[:3000])
sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(2)
sh("wm", "size", "2076x2152"); sh("wm", "density", "390"); time.sleep(5); shot("20-fold-appen")       # unfolded while the app is open
W = 2076; k = 390 / 160
sh("input", "tap", str(int(W - (14 + 72) * k)), str(int(66 * k))); time.sleep(2); shot("21-fold-notis"); sh("input", "keyevent", "4"); time.sleep(1)
sh("input", "keyevent", "3"); time.sleep(4); shot("22-fold-hem"); sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(2)
sh("wm", "size", "1080x2424"); sh("wm", "density", "420"); time.sleep(4); shot("23-hopfalld")
sh("wm", "size", "reset"); sh("wm", "density", "reset"); time.sleep(4); 
sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(2); sh("cmd", "uimode", "night", "no"); time.sleep(3); shot("50-ljust")
sh("input", "keyevent", "3"); time.sleep(3); shot("51-ljust-hem"); sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(2)
sh("wm", "size", "1080x2400"); time.sleep(2)
subprocess.run(["adb", "emu", "sensor", "set", "acceleration", "0:0:9.81"]); subprocess.run(["adb", "emu", "sensor", "set", "magnetic-field", "0:22:-43"])
where["Inställningar"] = ("978", where["Inställningar"][1]); shot("52-huvud")
rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "6", "/sdcard/r.mp4"]); time.sleep(2.5); sh("input", "tap", "540", "1660"); rec.wait(); time.sleep(1)
subprocess.run(["adb", "pull", "/sdcard/r.mp4", OUT + "/tryck.mp4"], capture_output=True); shot("54-tillbaka")
sh("input", "tap", "540", str(2400 - 63 - 90)); time.sleep(3); shot("55-qibla")
print("compass on:", PKG in sh("dumpsys", "sensorservice"))
subprocess.run(["adb", "emu", "sensor", "set", "magnetic-field", "-13:-17:-43"]); time.sleep(3); shot("56-qibla-vriden"); sh("input", "keyevent", "4"); time.sleep(1)
sh("cmd", "uimode", "night", "yes"); time.sleep(3); sh("input", "tap", "540", str(2400 - 63 - 90)); time.sleep(3); shot("57-qibla-mork")
sh("input", "tap", "900", str(2400 - 63 - 90)); time.sleep(2); shot("58-donera"); sh("input", "keyevent", "4"); time.sleep(1); shot("62-idag")
tap("Notis"); sh("input", "tap", *next((str((n[2] + n[4]) // 2), str((n[3] + n[5]) // 2)) for n in nodes() if n[0] == "Asr")); time.sleep(1); shot("63-val"); sh("input", "keyevent", "4"); time.sleep(1)
tap("Inställningar"); tap("Hijri-datum"); shot("64-hijri"); sh("input", "keyevent", "4"); time.sleep(1)
def day(d, n): at(d); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(1); sh("input", "keyevent", "3"); time.sleep(2); sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(3); shot(n)
def press(t, n):                                                # the page ticks, so it takes a few tries to read it
    for _ in range(6):
        for a, b, x, y, x2, y2 in nodes():
            if a.startswith(t): sh("input", "tap", str((x + x2) // 2), str((y + y2) // 2)); time.sleep(1.5); shot(n); return
    print("NOT FOUND:", t); bad.append(t)
day("020716492027.57", "70-kvall"); time.sleep(6); n = re.findall(r"android.title=String \((.*?)\)", sh("dumpsys", "notification", "--noredact")); print("moon:", n)
if not any("Ramadan" in x for x in n): bad.append("moon")
sh("cmd", "statusbar", "expand-notifications"); time.sleep(2); shot("70-notis"); sh("cmd", "statusbar", "collapse"); time.sleep(1)
day("020720002027.00", "71-fraga"); press("Nej", "72-nej"); day("020820002027.00", "73-igen"); press("Ja", "74-ja")
day("030920002027.00", "75-eid"); press("Nej", "76-eid-nej"); press("Fastan", "77-eid-igen"); press("Ja", "78-eid-ja")
for d, n in (("021012002027.00", "65-ramadan-iftar"), ("021020002027.00", "66-ramadan-kvall")):
    at(d); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(1); sh("input", "keyevent", "3"); time.sleep(2); sh("am", "start", "-n", PKG + "/.MainActivity"); time.sleep(3); shot(n)
sh("wm", "size", "2076x2152"); sh("wm", "density", "390"); time.sleep(5); shot("67-ramadan-fold"); sh("wm", "size", "1080x2400"); sh("wm", "density", "420"); time.sleep(4)
tap("Inställningar"); tap("Språk"); time.sleep(1); tap("العربية", 4); shot("13-arabiska"); sh("input", "keyevent", "3"); time.sleep(3); shot("14-hem-arabiska")
print(sh("logcat", "-d", "-b", "crash")[:3000]); print("bad:", bad); sys.exit(bool(bad))
