"""Screenshots of the real window on an invisible screen: tools/headless.sh python3 tools/shot.py OUTDIR"""
import os, sys, tempfile
os.environ["XDG_CONFIG_HOME"] = tempfile.mkdtemp()                 # never touches real settings
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src"))
import app, core
from gi.repository import GLib, Graphene, Gtk
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
app.start_helper = lambda: None
A = app.App()
A.set_flags(A.get_flags() | app.Gio.ApplicationFlags.NON_UNIQUE)


def shot(name):
    w = A.props.active_window
    d = getattr(w, "dlg", None)
    if d and d.get_root() and name.split("-")[-1] in ("countries", "cities", "search", "none", "settings"):
        w = d.get_root()
    W, H = w.get_width(), w.get_height()
    s = Gtk.Snapshot()
    Gtk.WidgetPaintable(widget=w).snapshot(s, W, H)
    w.get_renderer().render_texture(s.to_node(), Graphene.Rect().init(0, 0, W, H)).save_to_png(f"{out}/{name}.png")


def city(land, name):
    w = A.props.active_window
    l = core.lang(w.c)
    lands, zones = core.countries(l)
    land = next(x for x in lands if x["code"] == land)
    n, _f, line = next(x for x in core.cities(land, w.w) if x[2].startswith(name + ";"))
    w.c["city"] = core.city(land, line, zones, n, l)
    w.put("small", False)


def lang(l):
    w = A.props.active_window
    w.put("lang", l); w.speak(); w.build(); w.show_now(app.time.time())


def steps():
    w = lambda: A.props.active_window
    yield "countries"
    w().pick_land(next(l for l in w().lands if l["code"] == "SA")); yield "cities"
    nav = w().dlg.get_child(); nav.get_visible_page().search.set_text("mec"); yield "search"
    nav.get_visible_page().search.set_text("zzzz"); yield "none"
    nav.get_visible_page().search.set_text("mec"); yield None
    nav.get_visible_page().search.emit("activate"); yield "makkah"
    city("SE", "Stockholm"); yield "stockholm"
    w().settings(); yield "settings"
    w().dlg.close(); city("SE", "Kiruna"); yield "kiruna"
    w().set_small(True); yield "small"
    w().set_small(False); w().put("h12", True); lang("sv"); yield "sv12"
    lang("ar"); city("SA", "Makkah"); yield "ar"
    w().choose(); yield "ar-countries"
    w().pick_land(next(l for l in w().lands if l["code"] == "SA")); yield "ar-cities"
    w().dlg.get_child().get_visible_page().search.set_text("رياض"); yield "ar-search"
    w().dlg.close(); w().settings(); yield "ar-settings"
    w().dlg.close(); w().put("h12", False)
    for l in core.languages():
        lang(l); yield "l-" + l


g = steps()


def go():
    try:
        name = next(g)
    except StopIteration:
        A.quit()
        return False
    GLib.timeout_add(700, lambda: (name and shot(name), GLib.idle_add(go), False)[-1])
    return False


A.connect("activate", lambda *_a: GLib.timeout_add(1000, go))
A.run([])
