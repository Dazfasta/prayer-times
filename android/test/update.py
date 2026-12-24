"""Updates the app the way a person does, on the pretend phone, from this computer. The key and the versions are only for the test."""
import http.server, os, re, shutil, subprocess, sys, threading, time
sys.argv = ["x"]; src = open("android/test/phone.py").read().split("bad = []")[0]; bad = []; exec(src)
os.makedirs("serve", exist_ok=True)
def build(v):
    e = {**os.environ, "V": v, "SITE": "http://10.0.2.2:8900/"}; e.pop("KEY", None); r = subprocess.run(["bash", "android/build.sh"], env=e, capture_output=True, text=True)
    if r.returncode: print(r.stdout[-800:], r.stderr[-1500:]); sys.exit(1)
    os.makedirs("serve/" + v, exist_ok=True)
    for f in ("PrayerTimes.apk", "android.txt"): shutil.copy("android/build/" + f, "serve/" + v)
def offer(v): [shutil.copy(f"serve/{v}/{f}", "serve/" + f) for f in ("PrayerTimes.apk", "android.txt")]
def version(): return re.search(r"versionName=(\S+)", sh("dumpsys", "package", PKG))[1]
for v in ("0.0.1", "0.0.2", "0.0.3"): build(v)
class H(http.server.SimpleHTTPRequestHandler):
    def __init__(s, *a, **k): super().__init__(*a, directory="serve", **k)
threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0", 8900), H).serve_forever, daemon=True).start()
at("122312052026.00"); sh("am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(2)
offer("0.0.1"); print(subprocess.run(["adb", "install", "serve/0.0.1/PrayerTimes.apk"], capture_output=True, text=True).stdout)
sh("cmd", "locale", "set-app-locales", PKG, "--locales", "sv-SE")
go = lambda: (sh("am", "start", "-W", "-n", PKG + "/.MainActivity"), time.sleep(5))
go(); tap("Sök stad"); sh("input", "text", "stockh"); time.sleep(2); tap("Stockholm", 2); shot("30-inget-nytt")
tap("Notis", 1); sh("input", "keyevent", "4"); time.sleep(1); tap("Inställningar"); tap("Sök efter uppdateringar", 3); shot("31-senaste"); sh("input", "keyevent", "4"); sh("input", "keyevent", "3"); time.sleep(6)
offer("0.0.2"); go(); shot("32-popup"); u = [n for n in nodes() if n[0] == "Uppdatera"]; print("button:", u); button = (str((u[0][2] + u[0][4]) // 2), str((u[0][3] + u[0][5]) // 2)) if u else ("920", "330"); sh("input", "tap", *button); time.sleep(3); shot("33-tillat")
for n in nodes(): print("page:", n) if n[0] or n[1] else None
tap("Allow from this source", 2) if any(n[0] == "Allow from this source" for n in nodes()) else sh("appops", "set", PKG, "REQUEST_INSTALL_PACKAGES", "allow")
shot("34-tillatet"); sh("input", "keyevent", "4"); time.sleep(1); shot("35-laddar"); time.sleep(12); shot("36-efter"); print("first update:", version())
if version() != "0.0.2":
    for t in ("Update", "Uppdatera"):
        if any(n[0] == t for n in nodes()): tap(t, 10); print("after Android's own question:", version()); break
if version() != "0.0.2": bad.append("first update")
offer("0.0.3"); go(); shot("37-popup2"); sh("wm", "size", "2076x2152"); sh("wm", "density", "390"); time.sleep(5); shot("40-fold-uppdatera"); sh("wm", "size", "reset"); sh("wm", "density", "reset"); time.sleep(4); sh("input", "tap", *button); time.sleep(12); shot("38-efter2"); print("second update:", version())
if version() != "0.0.3": bad.append("second update")
go(); shot("39-klar"); print(sh("logcat", "-d", "-b", "crash")[:3000]); print("bad:", bad); sys.exit(bool(bad))
