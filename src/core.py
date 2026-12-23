"""Settings, the city list and the words. No GTK here, so the reminder helper stays small."""
import datetime, json, os, unicodedata
import times

VERSION = "0.1.0"
APP_ID = "io.github.dazfasta.PrayerTimes"
SRC = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(SRC, "..", "data", "cities.txt")
CONF_DIR = os.path.join(os.environ.get("XDG_CONFIG_HOME") or os.path.expanduser("~/.config"), "prayer-times")
CONF = os.path.join(CONF_DIR, "settings.json")
AUTOSTART = os.path.join(os.path.dirname(CONF_DIR), "autostart", APP_ID + ".Reminder.desktop")

SV = {
    "Prayer Times": "Bönetider", "Sunrise": "Soluppgång", "Dhuhr": "Duhur", "Isha": "Ishâ",
    "Next: {p} at {t}": "Nästa: {p} kl {t}", "Next: {p} tomorrow at {t}": "Nästa: {p} i morgon kl {t}",
    "It is time for {p}": "Det är dags för {p}", "Choose a country": "Välj land", "Choose a city": "Välj stad",
    "Search country": "Sök land", "Search city": "Sök stad", "Nothing found": "Hittade inget",
    "Try another spelling, or a larger town nearby.": "Prova en annan stavning eller en större stad i närheten.",
    "Near you": "Nära dig", "Settings": "Inställningar", "Calculation": "Beräkning",
    "Method": "Metod", "Automatic ({m})": "Automatisk ({m})", "Later Asr (Hanafi)": "Senare Asr (hanafi)",
    "When a shadow is twice as long as the object": "När skuggan är dubbelt så lång som föremålet",
    "12-hour clock": "12-timmarsklocka", "Reminder at each prayer": "Påminnelse vid varje bön",
    "Also when the window is closed, and after you log in": "Även när fönstret är stängt och efter inloggning",
    "Language": "Språk", "Automatic": "Automatiskt", "Show less": "Visa mindre", "Show more": "Visa mer",
    "Times are calculated. Your mosque may differ by some minutes.": "Tiderna är uträknade. Din moské kan skilja några minuter.",
    "The sun does not rise or set there today, so the times follow the nearest place where it does.":
        "Solen går inte upp eller ner där i dag, så tiderna följer närmaste plats där den gör det.",
    "Version {v} is ready": "Version {v} finns", "Update": "Uppdatera", "Check for updates": "Sök efter uppdateringar",
    "Prayer Times looks for new versions by itself": "Bönetider letar själv efter nya versioner",
    "Looking…": "Letar…", "You have the latest version": "Du har den senaste versionen", "No answer. Check your internet.": "Inget svar. Kolla ditt internet.",
    "Downloading… {p} %": "Laddar ner… {p} %", "Installing…": "Installerar…", "The update failed. Nothing was changed.": "Uppdateringen gick inte. Inget är ändrat.",
    "Open Prayer Times to update.": "Öppna Bönetider för att uppdatera.",
    "City list: GeoNames (CC BY 4.0)": "Stadslista: GeoNames (CC BY 4.0)",
}
DAYS = {"en": "Monday Tuesday Wednesday Thursday Friday Saturday Sunday".split(),
        "sv": "måndag tisdag onsdag torsdag fredag lördag söndag".split()}
MONTHS = {"en": "January February March April May June July August September October November December".split(),
          "sv": "januari februari mars april maj juni juli augusti september oktober november december".split()}

DEFAULTS = {"city": None, "method": "auto", "hanafi": None, "h12": False, "remind": True, "lang": "auto", "small": False, "told": ""}


def load():
    c = dict(DEFAULTS)
    try:
        with open(CONF, encoding="utf-8") as f:
            c.update({k: v for k, v in json.load(f).items() if k in DEFAULTS})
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


def lang(c):
    if c["lang"] in ("en", "sv"):
        return c["lang"]
    env = next((os.environ[k] for k in ("LC_ALL", "LC_MESSAGES", "LANG") if os.environ.get(k)), "en")
    return "sv" if env.startswith("sv") else "en"


def words(c):
    return (lambda s: SV.get(s, s)) if lang(c) == "sv" else (lambda s: s)


FOLD = str.maketrans({"ø": "o", "ł": "l", "đ": "d", "ı": "i", "æ": "ae", "ß": "ss", "‘": None, "’": None, "ʻ": None, "'": None, "`": None})


def plain(s):
    return "".join(x for x in unicodedata.normalize("NFKD", s) if not unicodedata.combining(x)).lower().translate(FOLD)


def order(s, lang):
    """Sort key: in Swedish å, ä and ö come last."""
    if lang == "sv":
        s = s.lower().replace("å", "z\x7e1").replace("ä", "z\x7e2").replace("ö", "z\x7e3")
    return plain(s)


def countries():
    """[{code, en, sv, method, hanafi, cities: [raw lines]}] and the zone names."""
    out, zones = [], []
    with open(DATA, encoding="utf-8") as f:
        for line in f.read().split("\n"):
            if line.startswith("@"):
                zones = line[1:].split(",")
            elif line.startswith("#"):
                code, en, sv, method, hanafi = line[1:].split("|")
                out.append({"code": code, "en": en, "sv": sv, "method": method, "hanafi": hanafi == "1", "cities": []})
            elif line:
                out[-1]["cities"].append(line)
    return out, zones


def city(country, line, zones):
    p = line.split(";")
    return {"name": p[0], "lat": float(p[1]), "lon": float(p[2]), "tz": zones[int(p[3])], "country": country["code"],
            "method": country["method"], "hanafi": country["hanafi"]}


def method(c):
    return c["method"] if c["method"] != "auto" else c["city"].get("method", "mwl")


def hanafi(c):
    return c["hanafi"] if c["hanafi"] is not None else c["city"].get("hanafi", False)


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

    def clock(self, t, h12=False):
        d = datetime.datetime.fromtimestamp(t, self.tz)
        return f"{(d.hour + 11) % 12 + 1}:{d.minute:02d} {'AM' if d.hour < 12 else 'PM'}" if h12 else f"{d.hour:02d}:{d.minute:02d}"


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
