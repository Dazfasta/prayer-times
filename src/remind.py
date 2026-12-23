#!/usr/bin/env python3
"""The reminder: sleeps until the next prayer, shows a notification, sleeps again. No window and no GTK."""
import os, shutil, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import core, times
from gi.repository import Gio, GLib


class Reminder(Gio.Application):
    def __init__(self):
        super().__init__(application_id=core.APP_ID + ".Reminder", flags=Gio.ApplicationFlags.DEFAULT_FLAGS)
        self.timer = self.bus = None
        self.looked = time.time() - 86400 + 300 # five minutes after the start, then once a day
        self.done = time.time()                 # everything up to here has been told

    def do_activate(self):
        if self.bus:
            return
        self.hold()
        self.bus = Gio.bus_get_sync(Gio.BusType.SESSION)
        try:                                    # wake up right after the computer has been asleep
            self.system = Gio.bus_get_sync(Gio.BusType.SYSTEM)
            self.system.signal_subscribe("org.freedesktop.login1", "org.freedesktop.login1.Manager", "PrepareForSleep",
                                         None, None, Gio.DBusSignalFlags.NONE, lambda *_a: self.plan())
        except GLib.Error:
            pass
        os.makedirs(core.CONF_DIR, exist_ok=True)
        self.mon = Gio.File.new_for_path(core.CONF).monitor_file(Gio.FileMonitorFlags.WATCH_MOVES, None)
        self.mon.connect("changed", lambda *_a: self.changed())
        self.plan()

    def changed(self):
        self.done = time.time()                 # another city: never tell about times that have passed
        self.plan()

    def plan(self):
        if self.timer:
            GLib.source_remove(self.timer)
            self.timer = None
        c, now = core.load(), time.time()
        if not c["remind"] or not c["city"]:
            self.quit()
            return
        n = core.Now(c, now)
        for i, t in enumerate(n.six):
            if i != 1 and self.done < t <= now and now - t < 120:
                self.tell(c, n, i, t)
        early = sorted((t - b * 60, i, b) for i, t in n.coming for b in c["before"])
        for at, i, b in early:
            if self.done < at <= now and now - at < 120:
                w = core.words(c)
                self.show(w("{0} in {1} min", w(times.NAMES[i]), b), f"{c['city']['name']}, {n.clock(at + b * 60, c)}", w)
        self.done = now
        soon = min([at for at, _i, _b in early if at > now] + [n.next_at])
        if now - self.looked >= 86400:
            self.looked = now
            self.look()
        # at most half an hour at a time, in case somebody changes the clock
        self.timer = GLib.timeout_add(int(max(0.2, min(soon - now + 0.2, self.looked + 86400 - now, 1800)) * 1000), self.wake)

    def wake(self):
        self.timer = None
        self.plan()
        return False

    def look(self):
        """Asks GitHub for a new version in a process of its own, so this one stays small."""
        try:
            p = Gio.Subprocess.new([sys.executable, "-I", os.path.join(core.SRC, "updater.py"), core.VERSION],
                                   Gio.SubprocessFlags.STDOUT_PIPE | Gio.SubprocessFlags.STDERR_SILENCE)
        except GLib.Error:
            return

        def answer(p, res):
            v = (p.communicate_utf8_finish(res)[1] or "").strip()
            c = core.load()
            if v and c["told"] != v:            # once for every version
                c["told"] = v
                core.save(c)
                w = core.words(c)
                self.show(w("Version {0} is ready", v), w("Open Prayer Times to update."), w)
        p.communicate_utf8_async(None, None, answer)

    def tell(self, c, n, i, t):
        w = core.words(c)
        body = f"{c['city']['name']}, {n.clock(t, c)}"
        self.show(w("It is time for {0}", w(times.NAMES[i])), body, w, silent=True)       # the alarm is a choice of its own
        if c["sound"]:
            self.alarm()

    def alarm(self):
        f = os.path.join(os.path.dirname(core.SRC), "data", "alarm.wav")
        for cmd in (["pw-play", f], ["paplay", f], ["aplay", "-q", f]):
            if shutil.which(cmd[0]):
                try:
                    Gio.Subprocess.new(cmd, Gio.SubprocessFlags.STDOUT_SILENCE | Gio.SubprocessFlags.STDERR_SILENCE).wait_async(None, None)
                    return
                except GLib.Error:
                    pass

    def show(self, title, body, w, silent=False):
        hints = {"desktop-entry": GLib.Variant("s", core.APP_ID)}
        hints.update({"suppress-sound": GLib.Variant("b", True)} if silent else {"sound-name": GLib.Variant("s", "message-new-instant")})
        self.bus.call("org.freedesktop.Notifications", "/org/freedesktop/Notifications", "org.freedesktop.Notifications", "Notify",
                      GLib.Variant("(susssasa{sv}i)", (w("Prayer Times"), 0, core.APP_ID, title, body, [], hints, -1)),
                      None, Gio.DBusCallFlags.NONE, -1, None, None)


if __name__ == "__main__":
    Reminder().run([])
