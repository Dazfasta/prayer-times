#!/usr/bin/env python3
"""Prayer Times – the window."""
import os, subprocess, sys, threading, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gi
gi.require_version("Gtk", "4.0")
gi.require_version("Adw", "1")
from gi.repository import Adw, Gdk, Gio, GLib, GObject, Gtk, Pango
import core, remind, times, updater

CSS = """
window.pt { background: linear-gradient(160deg, #1b2430, #0f1218 60%); color: #fff; }
.pt headerbar { background: none; box-shadow: none; }
.pt .row { padding: 7px 12px; border-radius: 10px; font-size: 15px; }
.pt .past { opacity: .42; }
.pt .next { background: alpha(#2ea06e, .45); }
.pt .now { background: alpha(#2ea06e, .8); }
.pt .time { font-weight: bold; font-feature-settings: "tnum"; }
.pt .soft { color: alpha(#fff, .65); }
.pt .count { font-size: 38px; font-weight: 800; color: #7ee2b0; font-feature-settings: "tnum"; }
.pt .listen { min-width: 26px; min-height: 26px; padding: 0; transition: 200ms; }
.pt .listen.on { background: #7fe0a8; color: #12301f; }
.pt .told { color: #7ee2b0; font-weight: bold; }
"""


def start_helper():
    """Only one runs at a time; it leaves by itself when nothing is to be told."""
    subprocess.Popen([sys.executable, "-I", os.path.join(core.SRC, "remind.py")], start_new_session=True,
                     stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


class Item(GObject.Object):
    def __init__(self, text, find, value, sub=""):
        super().__init__()
        self.text, self.find, self.value, self.sub = text, find, value, sub


class Window(Adw.ApplicationWindow):
    def __init__(self, app):
        super().__init__(application=app, default_width=340, resizable=False, title="Prayer Times")
        self.add_css_class("pt")
        self.c = core.load()
        self.speak()
        self.key = self.state = self.timer = None
        self.new = None                         # a newer version on GitHub
        self.busy = False
        self.build()
        self.look()
        GLib.timeout_add_seconds(6 * 3600, lambda: self.look() or True)
        self.connect("map", lambda *_a: self.run(True))
        self.connect("unmap", lambda *_a: self.run(False))
        if not self.c["city"]:
            GLib.idle_add(lambda: self.choose() and False)

    def speak(self):
        """The words, the direction of the window and the name of the city in the chosen language."""
        self.w = core.words(self.c)
        Gtk.Widget.set_default_direction(Gtk.TextDirection.RTL if self.w.rtl else Gtk.TextDirection.LTR)
        core.rename_city(self.c)

    # ---------- the window ----------
    def build(self):
        _ = self.w
        self.set_title(_("Prayer Times"))
        view = Adw.ToolbarView()
        bar = Adw.HeaderBar()
        self.place = Gtk.Button(css_classes=["flat"], tooltip_text=_("Choose a city"))
        inner = Gtk.Box(spacing=6)
        self.place_l = Gtk.Label(ellipsize=Pango.EllipsizeMode.END, max_width_chars=18, css_classes=["heading"])
        inner.append(self.place_l)
        inner.append(Gtk.Image(icon_name="pan-down-symbolic"))
        self.place.set_child(inner)
        self.place.connect("clicked", lambda *_a: self.choose())
        bar.set_title_widget(self.place)
        gear = Gtk.Button(icon_name="emblem-system-symbolic", tooltip_text=_("Settings"))
        gear.connect("clicked", lambda *_a: self.settings())
        bar.pack_start(gear)
        self.fold = Gtk.Button(icon_name="pan-up-symbolic")
        self.fold.connect("clicked", lambda *_a: self.set_small(not self.c["small"]))
        bar.pack_start(self.fold)
        pop = Gtk.Popover()
        pop.connect("map", self.fill_bell)
        pop.connect("closed", lambda _p: self.playing and self.hear_alarm(None))
        self.bell = Gtk.MenuButton(popover=pop, tooltip_text=_("Alarm"))
        self.show_bell()
        bar.pack_end(self.bell)
        view.add_top_bar(bar)
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, margin_start=18, margin_end=18, margin_bottom=18)
        self.more = Gtk.Revealer(transition_type=Gtk.RevealerTransitionType.SLIDE_DOWN, transition_duration=250)
        full = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=2)
        self.date = Gtk.Label(xalign=0, css_classes=["soft"], margin_start=12, margin_bottom=8)
        full.append(self.date)
        self.rows = []
        for n in times.NAMES:
            row = Gtk.Box(css_classes=["row"])
            row.append(Gtk.Label(label=_(n), xalign=0, hexpand=True))
            t = Gtk.Label(label="--:--", css_classes=["time"])
            row.append(t)
            full.append(row)
            self.rows.append((row, t))
        self.note = Gtk.Label(xalign=0, wrap=True, max_width_chars=34, css_classes=["soft", "caption"], margin_start=12, margin_top=8, visible=False,
                              label=_("The sun does not rise or set there today, so the times follow the nearest place where it does."))
        full.append(self.note)
        self.more.set_child(full)
        box.append(self.more)
        self.told = Gtk.Label(xalign=0, css_classes=["told"], margin_start=12, margin_top=10, visible=False)
        self.nxt = Gtk.Label(xalign=0, css_classes=["soft"], margin_start=12, margin_top=10)
        self.count = Gtk.Label(xalign=0, css_classes=["count"], margin_start=12)
        for x in (self.told, self.nxt, self.count):
            box.append(x)
        self.up = Gtk.Button(css_classes=["pill", "suggested-action"], margin_top=14, visible=False)
        self.up.connect("clicked", lambda *_a: self.update())
        self.bar = Gtk.ProgressBar(margin_top=14, show_text=True, visible=False)
        box.append(self.up)
        box.append(self.bar)
        view.set_content(box)
        self.set_content(view)
        self.show_new()
        self.set_small(self.c["small"], False)
        self.key = None

    def set_small(self, small, store=True):
        self.c["small"] = small
        self.more.set_reveal_child(not small)
        self.fold.set_icon_name("pan-down-symbolic" if small else "pan-up-symbolic")
        self.fold.set_tooltip_text(self.w("Show more") if small else self.w("Show less"))
        if store:
            core.save(self.c)

    def run(self, on):
        if self.timer:
            GLib.source_remove(self.timer)
            self.timer = None
        if on:
            self.tick()

    def tick(self):
        self.timer = None
        self.show_now(time.time())
        # wake just after the next whole second
        self.timer = GLib.timeout_add(int((1.01 - time.time() % 1) * 1000), self.tick)
        return False

    def show_now(self, now):
        _, c = self.w, self.c
        self.place_l.set_label(c["city"]["name"] if c["city"] else _("Choose a city"))
        if not c["city"]:
            self.nxt.set_label("")
            self.count.set_label("--:--:--")
            return
        key = (int(now // 60), str(c))
        if key != self.key or now >= self.state.next_at:            # the sums only once a minute
            self.key, self.state = key, core.Now(c, now)
            s, here = self.state, time.localtime(now)
            text, there = _.date(s.date), s.clock(now, c)
            if there != _.clock(here.tm_hour, here.tm_min, c["h12"]):
                text += f" · {there}"                               # another time zone: show the clock there
            self.date.set_label(text)
            told = None
            for i, (row, t) in enumerate(self.rows):
                at = s.six[i]
                t.set_label(s.clock(at, c))
                now_in = i != 1 and 0 <= now - at < 600
                if now_in:
                    told = i
                row.set_css_classes(["row"] + (["now"] if now_in else ["past"] if at <= now else ["next"] if i == s.next else []))
            self.told.set_visible(told is not None)
            if told is not None:
                self.told.set_label(_("It is time for {0}", _(times.NAMES[told])))
            self.note.set_visible(s.near)
            self.nxt.set_label(_("Next: {0} tomorrow at {1}" if s.tomorrow else "Next: {0} at {1}",
                                 _(times.NAMES[s.next_i]), s.clock(s.next_at, c)))
        left = max(0, int(self.state.next_at - now))
        self.count.set_label(f"{left // 3600:02d}:{left // 60 % 60:02d}:{left % 60:02d}")

    # ---------- country, then city ----------
    def choose(self):
        _ = self.w
        lang = core.lang(self.c)
        lands, zones = core.countries(lang)
        lands.sort(key=lambda l: core.order(l["name"], lang))
        dlg = Adw.Dialog(title=_("Choose a country"), content_width=400, content_height=560)
        nav = Adw.NavigationView()
        dlg.set_child(nav)

        def pick_city(name, line, land):
            self.c["city"] = core.city(land, line, zones, name, lang)
            core.save(self.c)
            self.key = None
            self.show_now(time.time())
            self.helper()
            dlg.close()

        def pick_land(land, _x=None):
            items = [Item(name, find, (name, line)) for name, find, line in core.cities(land, _)]
            items.sort(key=lambda i: core.order(i.text, lang))
            nav.push(self.page(land["name"], _("Search city"), items, lambda it: pick_city(*it.value, land)))

        items = [Item(l["name"], core.find_key(l["name"]) + " " + core.plain(l["en"]) + " " + l["code"].lower(), l) for l in lands]
        near = self.guess(lands, zones)
        if near:
            items.insert(0, Item(near["name"], "\0", near, _("Near you")))
        nav.add(self.page(_("Choose a country"), _("Search country"), items, lambda it: pick_land(it.value)))
        dlg.present(self)
        self.dlg, self.pick_land, self.lands = dlg, pick_land, lands
        return True

    def guess(self, lands, zones):
        """The country the computer's own time zone belongs to."""
        try:
            tz = os.path.realpath("/etc/localtime").split("zoneinfo/")[1]
            n = str(zones.index(tz))
        except (IndexError, ValueError):
            return None
        best = [(sum(l.split(";")[3] == n for l in land["cities"]), land) for land in lands]
        top = max(best, key=lambda b: b[0])
        return top[1] if top[0] else None

    def page(self, title, hint, items, done):
        store = Gio.ListStore(item_type=Item)
        store.splice(0, 0, items)
        search = Gtk.SearchEntry(placeholder_text=hint, margin_start=12, margin_end=12, margin_bottom=8)
        text = [""]

        def match(it):
            q = text[0]
            return not q or it.find.startswith(q) or (" " + q) in it.find or ("(" + q) in it.find or ("-" + q) in it.find
        flt = Gtk.CustomFilter.new(match)
        model = Gtk.FilterListModel(model=store, filter=flt)
        fac = Gtk.SignalListItemFactory()

        def setup(_f, li):
            b = Gtk.Box(margin_top=10, margin_bottom=10, margin_start=8, margin_end=8)
            b.append(Gtk.Label(xalign=0, hexpand=True, ellipsize=Pango.EllipsizeMode.END))
            b.append(Gtk.Label(css_classes=["dim-label", "caption"]))
            li.set_child(b)

        def bind(_f, li):
            a = li.get_child().get_first_child()
            a.set_label(li.get_item().text)
            a.get_next_sibling().set_label(li.get_item().sub)
        fac.connect("setup", setup)
        fac.connect("bind", bind)
        lv = Gtk.ListView(model=Gtk.NoSelection(model=model), factory=fac, single_click_activate=True, css_classes=["navigation-sidebar"])
        lv.connect("activate", lambda _l, n: done(model.get_item(n)))
        stack = Gtk.Stack()
        stack.add_named(Gtk.ScrolledWindow(child=lv, vexpand=True, hscrollbar_policy=Gtk.PolicyType.NEVER), "list")
        stack.add_named(Adw.StatusPage(icon_name="system-search-symbolic", title=self.w("Nothing found"),
                                       description=self.w("Try another spelling, or a larger town nearby."), css_classes=["compact"]), "none")

        def typed(*_a):
            text[0] = core.plain(search.get_text().strip())
            flt.changed(Gtk.FilterChange.DIFFERENT)
            stack.set_visible_child_name("list" if model.get_n_items() else "none")
            if model.get_n_items():
                lv.scroll_to(0, Gtk.ListScrollFlags.NONE, None)
        search.connect("search-changed", typed)
        search.connect("activate", lambda *_a: model.get_n_items() and done(model.get_item(0)))
        v = Adw.ToolbarView()
        v.add_top_bar(Adw.HeaderBar())
        v.add_top_bar(search)
        v.set_content(stack)
        p = Adw.NavigationPage(title=title, child=v)
        p.connect("shown", lambda *_a: search.grab_focus())
        p.search, p.model = search, model
        return p

    # ---------- updates ----------
    def look(self, force=False, done=None):
        def work():
            v = updater.newer_version(core.VERSION, force)
            GLib.idle_add(answer, v, updater.answered)

        def answer(v, ok):
            self.new = v
            self.show_new()
            if done:
                done(v, ok)
        threading.Thread(target=work, daemon=True).start()

    def show_new(self):
        self.up.set_visible(bool(self.new) and not self.busy)
        if self.new:
            self.up.set_label(self.w("Version {0} is ready", self.new) + " · " + self.w("Update"))

    def update(self):
        if not updater.can_update():
            Gio.AppInfo.launch_default_for_uri(f"{updater.SITE}/{updater.REPO}/releases/latest", None)
            return
        self.busy = True
        self.show_new()
        self.bar.set_visible(True)

        def step(f, what):
            def show():
                self.bar.set_text(self.w("Installing…") if what == "install" else self.w("Downloading… {0} %", int((f or 0) * 100)))
                self.bar.set_fraction(1 if what == "install" else f or 0)
            GLib.idle_add(show)

        def work():
            ok = updater.update(self.new, step)
            GLib.idle_add(done, ok)

        def done(ok):
            if ok:
                subprocess.run(["pkill", "-f", "prayer-times/src/remind.py"], check=False)      # the new one starts with the window
                updater.restart()
                self.get_application().quit()
                return
            self.busy = False
            self.bar.set_visible(False)
            self.up.set_visible(True)
            self.up.set_label(self.w("The update failed. Nothing was changed."))
        threading.Thread(target=work, daemon=True).start()

    # ---------- settings ----------
    def settings(self):
        _, c = self.w, self.c
        dlg = Adw.PreferencesDialog(title=_("Settings"), content_width=420)
        pg = Adw.PreferencesPage()
        g = Adw.PreferencesGroup(title=_("Calculation"), description=_("Times are calculated. Your mosque may differ by some minutes."))
        ids = ["auto"] + list(times.METHODS)
        auto = times.METHODS[c["city"]["method"] if c["city"] else "mwl"][0]
        m = Adw.ComboRow(title=_("Method"), model=Gtk.StringList.new([_("Automatic ({0})", auto)] + [v[0] for v in times.METHODS.values()]))
        m.set_selected(ids.index(c["method"]))
        m.connect("notify::selected", lambda r, _p: self.put("method", ids[r.get_selected()]))
        h = Adw.SwitchRow(title=_("Later Asr (Hanafi)"), subtitle=_("When a shadow is twice as long as the object"),
                          active=core.hanafi(c) if c["city"] else bool(c["hanafi"]))
        h.connect("notify::active", lambda r, _p: self.put("hanafi", r.get_active()))
        g.add(m)
        g.add(h)
        g2 = Adw.PreferencesGroup()
        k = Adw.SwitchRow(title=_("12-hour clock"), active=c["h12"])
        k.connect("notify::active", lambda r, _p: self.put("h12", r.get_active()))
        langs = ["auto"] + list(core.languages())
        l = Adw.ComboRow(title=_("Language"), model=Gtk.StringList.new([_("Automatic")] + [x.name for x in core.languages().values()]))
        l.set_selected(langs.index(c["lang"]))

        def new_lang(row, _p):
            self.put("lang", langs[row.get_selected()])
            self.speak()
            dlg.close()
            self.build()
            self.show_now(time.time())
        l.connect("notify::selected", new_lang)
        u = Adw.ActionRow(title=f"{_('Prayer Times')} {core.VERSION}", subtitle=_("Prayer Times looks for new versions by itself"))
        ub = Gtk.Button(label=_("Check for updates"), valign=Gtk.Align.CENTER)

        def answer(v, ok):
            ub.set_sensitive(True)
            u.set_subtitle(_("Version {0} is ready", v) if v else _("You have the latest version") if ok else _("No answer. Check your internet."))
            if v:
                ub.set_label(_("Update"))

        def press(*_a):
            if self.new:
                dlg.close()
                self.update()
                return
            ub.set_sensitive(False)
            u.set_subtitle(_("Looking…"))
            self.look(True, answer)
        ub.connect("clicked", press)
        if self.new:
            answer(self.new, True)
        u.add_suffix(ub)
        d = Adw.ActionRow(title=_("Donate"), subtitle=_("The app is free. A gift helps it grow."))
        db = Gtk.Button(label="♥ " + _("Donate"), valign=Gtk.Align.CENTER, css_classes=["suggested-action"])
        db.connect("clicked", lambda *_a: Gio.AppInfo.launch_default_for_uri("https://ko-fi.com/dazfasta", None))
        d.add_suffix(db)
        g3 = Adw.PreferencesGroup(description=_("City list: GeoNames (CC BY 4.0)"))
        for x in (k, l, u, d):
            g2.add(x)
        for x in (g, g2, g3):
            pg.add(x)
        dlg.add(pg)
        dlg.present(self)
        self.dlg = dlg

    # ---------- the bell: the alarm and the reminders, the same on every system ----------
    playing = None

    def show_bell(self):
        c = self.c
        name = "alarm-symbolic" if c["sound"] else "preferences-system-notifications-symbolic" if c["remind"] or c["before"] else "notifications-disabled-symbolic"
        if not Gtk.IconTheme.get_for_display(self.get_display()).has_icon(name):
            name = "alarm-symbolic"
        self.bell.set_icon_name(name)

    def fill_bell(self, pop):
        _, c = self.w, self.c
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6, margin_start=6, margin_end=6, margin_top=6, margin_bottom=6)
        for key, name, press in (("sound", _("Alarm"), self.hear_alarm), ("remind", _("Notification"), self.hear_note)):
            row = Gtk.Box(spacing=10)
            b = Gtk.Button(icon_name="media-playback-start-symbolic", tooltip_text=_("Listen"), valign=Gtk.Align.CENTER, css_classes=["circular", "listen"])
            b.connect("clicked", press)
            row.append(b)
            row.append(Gtk.Label(label=name, xalign=0, hexpand=True))
            sw = Gtk.Switch(active=c[key], valign=Gtk.Align.CENTER)
            sw.connect("notify::active", lambda s, _p, k=key: self.put_bell(k, s.get_active()))
            row.append(sw)
            box.append(row)
        head = Gtk.Box(spacing=8, margin_top=4)
        head.append(Gtk.Label(label=_("Notify before the prayer"), css_classes=["dim-label", "caption"]))
        head.append(Gtk.Separator(hexpand=True, valign=Gtk.Align.CENTER))
        box.append(head)
        for m in sorted({5, 10, 15, 30, *c["before"]}):
            k = Gtk.CheckButton(label=_("{0} minutes before", m), active=m in c["before"])
            k.connect("toggled", lambda k, m=m: self.put_bell("before", core.minutes(" ".join(map(str, [x for x in self.c["before"] if x != m] + ([m] if k.get_active() else []))))))
            box.append(k)
        e = Gtk.Entry(placeholder_text=_("Your own time") + "…", input_purpose=Gtk.InputPurpose.DIGITS)

        def own(e):
            self.put_bell("before", core.minutes(" ".join(map(str, self.c["before"])) + " " + e.get_text()))
            self.fill_bell(pop)
        e.connect("activate", own)
        box.append(e)
        pop.set_child(box)

    def put_bell(self, key, value):
        self.put(key, value)
        self.show_bell()
        self.helper()

    def hear_alarm(self, b):
        """Plays the alarm. Press again, or close the panel, and it stops."""
        if self.playing:
            self.playing.force_exit()
            return
        p = self.playing = remind.alarm()
        if p:
            b.set_icon_name("media-playback-stop-symbolic")
            b.add_css_class("on")

            def done(p, res):
                p.wait_finish(res)
                self.playing = None
                b.set_icon_name("media-playback-start-symbolic")
                b.remove_css_class("on")
            p.wait_async(None, done)

    def hear_note(self, b):
        m = (self.c["before"] or [10])[0]
        remind.show(Gio.bus_get_sync(Gio.BusType.SESSION), self.w("{0} in {1} min", self.w("Asr"), m), self.c["city"]["name"] if self.c["city"] else "", self.w)
        b.add_css_class("on")
        GLib.timeout_add(1000, lambda: b.remove_css_class("on"))

    def put(self, key, value):
        self.c[key] = value
        core.save(self.c)
        self.key = None
        self.show_now(time.time())

    def helper(self):
        on = core.wanted(self.c)
        core.set_autostart(on)
        if on:
            start_helper()


class App(Adw.Application):
    def __init__(self):
        super().__init__(application_id=core.APP_ID)

    def do_activate(self):
        win = self.props.active_window
        if not win:
            self.get_style_manager().set_color_scheme(Adw.ColorScheme.FORCE_DARK)
            p = Gtk.CssProvider()
            p.load_from_string(CSS)
            Gtk.StyleContext.add_provider_for_display(Gdk.Display.get_default(), p, Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION)
            win = Window(self)
            win.helper() if win.c["city"] else None
        win.present()


if __name__ == "__main__":
    sys.exit(App().run(sys.argv))
