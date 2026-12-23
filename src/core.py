"""Settings, the city list and the words. No GTK here, so the reminder helper stays small."""
import datetime, functools, json, os, re, unicodedata
import times

VERSION = "0.2.6"
APP_ID = "io.github.dazfasta.PrayerTimes"
SRC = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(SRC, "..", "data")
CONF_DIR = os.path.join(os.environ.get("XDG_CONFIG_HOME") or os.path.expanduser("~/.config"), "prayer-times")
CONF = os.path.join(CONF_DIR, "settings.json")
AUTOSTART = os.path.join(os.path.dirname(CONF_DIR), "autostart", APP_ID + ".Reminder.desktop")

DEFAULTS = {"city": None, "method": "auto", "hanafi": None, "h12": False, "remind": False, "start": True, "before": [], "lang": "auto", "small": False, "told": ""}


def load():
    c = dict(DEFAULTS)
    try:
        with open(CONF, encoding="utf-8") as f:
            old = json.load(f)
            c.update({k: v for k, v in old.items() if k in DEFAULTS})
        if "start" not in old:                  # from when the alarm and the notification were two choices
            c["start"] = bool(c["remind"] or old.get("sound") or not c["before"])
            c["remind"] = bool(c["remind"] or old.get("sound") or c["before"])
        if c["city"] is not None:
            float(c["city"]["lat"]), float(c["city"]["lon"]), c["city"]["name"], c["city"]["tz"]
        if c["method"] != "auto" and c["method"] not in times.METHODS:
            c["method"] = "auto"
    except FileNotFoundError:
        pass
    except Exception:
        return dict(DEFAULTS)
    return c


def save(c):
    os.makedirs(CONF_DIR, exist_ok=True)
    tmp = CONF + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(c, f, ensure_ascii=False, indent=1)
    os.replace(tmp, CONF)


@functools.cache
def languages():
    """{code: Lang} from data/lang.txt: a line that begins with @ for each language, then its words in the same order as in English."""
    out = {}
    with open(os.path.join(DATA, "lang.txt"), encoding="utf-8") as f:
        for block in f.read()[1:].split("\n@"):
            out[block.split("|", 1)[0]] = Lang(block)
    return out


class Lang:
    def __init__(self, block):
        self.block = block
        self.code, self.name, way = block.split("|", 3)[:3]
        self.rtl = way == "rtl"

    @functools.cached_property
    def lines(self):
        return self.block.rstrip("\n").split("\n")

    @functools.cached_property
    def words(self):
        return dict(zip(languages()["en"].lines[1:], self.lines[1:]))

    def __call__(self, s, *a):
        s = self.words.get(s, s)
        return s.format(*a) if a else s

    def date(self, d):
        way, days, months = self.lines[0].split("|")[5:8]
        return way.format(days.split(",")[d.weekday()], d.day, months.split(",")[d.month - 1])

    def clock(self, h, m, h12):
        if not h12:
            return f"{h:02d}:{m:02d}"
        half, t = self.lines[0].split("|")[3 if h < 12 else 4], f"{(h + 11) % 12 + 1}:{m:02d}"
        return half + t if self.code == "zh" else f"{t} {half}"


def lang(c):
    if c["lang"] in languages():
        return c["lang"]
    env = next((os.environ[k] for k in ("LC_ALL", "LC_MESSAGES", "LANG") if os.environ.get(k)), "en")
    env = env.split("_")[0].split(".")[0].split("@")[0]
    env = {"hr": "bs", "in": "id"}.get(env, env)
    return env if env in languages() else "en"


def words(c):
    return languages()[lang(c)]


FOLD = str.maketrans({"ø": "o", "ł": "l", "đ": "d", "ı": "i", "æ": "ae", "ß": "ss", "‘": None, "’": None, "ʻ": None, "'": None, "`": None,
                      "ى": "ي", "ی": "ي", "ک": "ك", "ة": "ه", "ہ": "ه", "ۃ": "ه", "ـ": None, "\u200c": " "})


def plain(s):
    return "".join(x for x in unicodedata.normalize("NFKD", s) if not unicodedata.combining(x)).lower().translate(FOLD)


def order(s, lang):
    """Sort key: in Swedish å, ä and ö come last, and in other alphabets the names that are only known in Latin letters."""
    if lang in ("ar", "fa", "ur", "ru", "hi", "bn", "zh") and s[:1] < "\u0370":
        return "\uffff" + plain(s)
    if lang == "sv":
        s = s.lower().replace("å", "z\x7e1").replace("ä", "z\x7e2").replace("ö", "z\x7e3")
    return plain(s)


def countries(lang="en"):
    """[{code, en, name, method, hanafi, cities: [City]}] and the zone names."""
    names, land = {}, {}
    if lang != "en":
        with open(os.path.join(DATA, "names", lang + ".txt"), encoding="utf-8") as f:
            for line in f.read().split("\n"):
                if line.startswith("#"):
                    code, name = line[1:].split("|")
                    land = names[code] = {"": name}
                elif line:
                    i, name = line.split(";")
                    land[int(i)] = name
    out, zones = [], []
    with open(os.path.join(DATA, "cities.txt"), encoding="utf-8") as f:
        for line in f.read().split("\n"):
            if line.startswith("@"):
                zones = line[1:].split(",")
            elif line.startswith("#"):
                code, en, _sv, method, hanafi = line[1:].split("|")
                own = names.get(code, {})
                out.append({"code": code, "en": en, "name": own.get("", en), "own": own, "method": method, "hanafi": hanafi == "1", "cities": []})
            elif line:
                out[-1]["cities"].append(line)
    return out, zones


def find_key(name):
    """What the search looks in: Arabic names can be found with and without the article."""
    p = plain(name)
    return p + "".join(" " + w[2:] for w in p.split() if w.startswith("ال") and len(w) > 4)


def cities(country, w):
    """[(name in this language, text to search in, raw line)]"""
    own, raw = country["own"], [l.split(";") for l in country["cities"]]
    by = {}
    for i, p in enumerate(raw):
        by.setdefault(p[0].split(" (near ")[0], own.get(i))
    out = []
    for i, p in enumerate(raw):
        name, _x, near = p[0].partition(" (near ")
        shown = own.get(i, name)
        if near:
            shown = w("{0} (near {1})", shown, by.get(near[:-1]) or near[:-1])
        out.append((shown, (find_key(shown) + " " if i in own else "") + plain(p[0]) + " " + (p + [""])[4], country["cities"][i]))
    return out


def city(country, line, zones, name, lang):
    p = line.split(";")
    return {"name": name, "lat": float(p[1]), "lon": float(p[2]), "tz": zones[int(p[3])], "country": country["code"],
            "method": country["method"], "hanafi": country["hanafi"], "lang": lang}


def rename_city(c):
    """The chosen city's name follows the language."""
    ct, l = c["city"], lang(c)
    if not ct or ct.get("lang") == l:
        return
    for land in countries(l)[0]:
        if land["code"] == ct.get("country"):
            for name, _f, line in cities(land, words(c)):
                p = line.split(";")
                if (float(p[1]), float(p[2])) == (ct["lat"], ct["lon"]):
                    ct["name"] = name
    ct["lang"] = l
    save(c)


def method(c):
    return c["method"] if c["method"] != "auto" else c["city"].get("method", "mwl")


def hanafi(c):
    return c["hanafi"] if c["hanafi"] is not None else c["city"].get("hanafi", False)


def minutes(text):
    """"10, 5" -> [10, 5]: how long before each prayer you want to be told, at most five of them. Any digits will do (١٠ too)."""
    return sorted({int(x) for x in re.findall(r"\d+", text) if len(x) < 4 and 0 < int(x) <= 180}, reverse=True)[:5]


def wanted(c):
    """Is there anything to tell when a prayer begins, or before it?"""
    return bool(c["city"] and c["remind"] and (c["start"] or c["before"]))


class Now:
    """What to show right now: the day's six times, which one is next, and when."""
    def __init__(self, c, now):
        ct = c["city"]
        self.tz = times.zone(ct["tz"])
        here = datetime.datetime.fromtimestamp(now, self.tz).date()
        get = lambda n: times.day(here + datetime.timedelta(n), ct["lat"], ct["lon"], self.tz, method(c), hanafi(c))
        before, today, after = get(-1), get(0), get(1)
        # on light nights Isha can be after midnight: stay on that day until it has begun
        if now < before[0][5]:
            today, after, here = before, today, here - datetime.timedelta(1)
        self.date, (self.six, self.near) = here, today
        self.next = next((i for i, t in enumerate(self.six) if t > now), None)
        self.tomorrow = self.next is None
        self.next_at = after[0][0] if self.tomorrow else self.six[self.next]
        self.next_i = 0 if self.tomorrow else self.next
        self.coming = [(i, t) for i, t in enumerate(self.six) if i != 1] + [(0, after[0][0])]      # sunrise is not a prayer

    def clock(self, t, c):
        d = datetime.datetime.fromtimestamp(t, self.tz)
        return words(c).clock(d.hour, d.minute, c["h12"])


def set_autostart(on):
    if not on:
        try:
            os.remove(AUTOSTART)
        except FileNotFoundError:
            pass
        return
    os.makedirs(os.path.dirname(AUTOSTART), exist_ok=True)
    with open(AUTOSTART, "w", encoding="utf-8") as f:
        f.write(f"[Desktop Entry]\nType=Application\nName=Prayer Times\nIcon={APP_ID}\nNoDisplay=true\n"
                f"Exec=python3 -I \"{os.path.join(SRC, 'remind.py')}\"\nX-GNOME-Autostart-enabled=true\n")
