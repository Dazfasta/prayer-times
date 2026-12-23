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
    if d and d.get_root() and name in ("countries", "cities", "search", "none", "settings"):
        w = d.get_root()
    W, H = w.get_width(), w.get_height()
    s = Gtk.Snapshot()
    Gtk.WidgetPaintable(widget=w).snapshot(s, W, H)
    w.get_renderer().render_texture(s.to_node(), Graphene.Rect().init(0, 0, W, H)).save_to_png(f"{out}/{name}.png")


def city(land, name):
    w = A.props.active_window
    lands, zones = core.countries()
    l = next(l for l in lands if l["code"] == land)
    w.c["city"] = core.city(l, next(x for x in l["cities"] if x.startswith(name + ";")), zones)
    w.put("small", False)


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
    w().set_small(False); w().put("h12", True); w().put("lang", "sv"); w().w = core.words(w().c); w().build(); w().show_now(app.time.time()); yield "sv12"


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
