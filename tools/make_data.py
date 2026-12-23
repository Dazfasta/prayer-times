#!/usr/bin/env python3
"""Makes data/cities.txt, data/names/*.txt, data/lang.txt and windows/zones.txt.
Cities: GeoNames cities1000.txt and alternateNamesV2.txt (CC BY 4.0, https://www.geonames.org). Countries, days and months: CLDR.
   python3 tools/make_data.py cities1000.txt alternateNamesV2.txt        (needs python-babel)
   python3 tools/make_data.py words        only data/lang.txt, after a change in tools/words.txt"""
import collections, datetime, math, os, re, sys, unicodedata, zoneinfo
from babel import Locale
HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
WORDS = [l.rstrip("\n").split("|") for l in open(os.path.join(HERE, "tools/words.txt"), encoding="utf-8")]
LANGS = ["ar", "bn", "bs", "de", "es", "fa", "fr", "hi", "id", "it", "ms", "nl", "pl", "pt", "ru", "so", "sq", "sv", "tr", "ur", "zh"]
OWN = {"en": "English", "ar": "العربية", "bn": "বাংলা", "bs": "Bosanski", "de": "Deutsch", "es": "Español", "fa": "فارسی", "fr": "Français", "hi": "हिन्दी",
       "id": "Bahasa Indonesia", "it": "Italiano", "ms": "Bahasa Melayu", "nl": "Nederlands", "pl": "Polski", "pt": "Português", "ru": "Русский",
       "so": "Soomaali", "sq": "Shqip", "sv": "Svenska", "tr": "Türkçe", "ur": "اردو", "zh": "中文"}


def make_lang():
    """One block for each language: @code|name|direction|am|pm|date|days|months, then the words in the same order as in English."""
    out, by = [], {w[0]: w[1:] for w in WORDS}
    for l in ["en"] + LANGS:
        c = Locale("en", "GB") if l == "en" else Locale(l)
        date = c.date_formats["full"].pattern                     # the long date without the year
        date = re.sub("[,،]?\\s*('de'\\s*)?y+(\\s*'г'\\.|\\.|年)?", "", date)
        num = "MMM" not in date
        date = re.sub("'[^']*'|E+|d+|M+", lambda m: m[0][1:-1] if m[0][0] == "'" else {"E": "{0}", "d": "{1}", "M": "{2}"}[m[0][0]], date).strip()
        months = [str(i) for i in range(1, 13)] if num else [c.months["format"]["wide"][i] for i in range(1, 13)]
        ampm = c.day_periods["format"]["abbreviated"]
        out.append("@" + "|".join([l, OWN[l], "rtl" if l in ("ar", "fa", "ur") else "ltr", ampm["am"], ampm["pm"], date,
                                   ",".join(c.days["format"]["wide"][i] for i in range(7)), ",".join(months)]).replace("\u200f", ""))
        out += by["KEYS"] if l == "en" else by[l]
    open(os.path.join(HERE, "data/lang.txt"), "w", encoding="utf-8").write("\n".join(out) + "\n")


def make_desktop():
    p = os.path.join(HERE, "data/io.github.dazfasta.PrayerTimes.desktop")
    t = [l for l in open(p, encoding="utf-8").read().split("\n") if not l.startswith("Name[")]
    i = next(i for i, l in enumerate(t) if l.startswith("Name="))
    t[i + 1:i + 1] = [f"Name[{w[0]}]={w[1]}" for w in WORDS if w[0] != "KEYS"]
    open(p, "w", encoding="utf-8").write("\n".join(t))


make_lang()
make_desktop()
if sys.argv[1] == "words": sys.exit()
EN, SV = Locale("en").territories, Locale("sv").territories
NAME = {"PS": ("Palestine", "Palestina"), "MM": ("Myanmar", "Myanmar"), "HK": ("Hong Kong", "Hongkong"), "MO": ("Macao", "Macao")}
SKIP = {"PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH", "STLMT"}          # parts of a city, or places nobody lives in now
SMALL = {"SE": 3000, "NO": 3000, "DK": 5000, "FI": 5000, "IS": 1000, "FO": 1000, "GL": 1000}
RENAME = {("SE", "Gothenburg"): "Göteborg"}
# what is commonly used in each country; everything else: Muslim World League
METHOD = {"egypt": "EG SD LY SY LB", "isna": "US CA", "makkah": "SA", "karachi": "PK IN BD AF", "turkey": "TR", "jakim": "MY",
          "singapore": "SG BN ID", "dubai": "AE", "kuwait": "KW", "qatar": "QA", "morocco": "MA EH", "algeria": "DZ",
          "tunisia": "TN", "jordan": "JO", "russia": "RU", "tehran": "IR"}
METHOD = {c: m for m, cs in METHOD.items() for c in cs.split()}
HANAFI = set("PK IN BD AF UZ TJ KG KZ TM".split())

def plain(s): return "".join(c for c in unicodedata.normalize("NFKD", s) if not unicodedata.combining(c)).lower()
def latin(s): return all(ord(c) < 0x250 or c in "’‘" for c in s)

rows = collections.defaultdict(list)
for line in open(sys.argv[1], encoding="utf-8"):
    r = line.rstrip("\n").split("\t")
    cc, pop = r[8], int(r[14] or 0)
    if r[7] in SKIP or not r[17]: continue
    if pop < SMALL.get(cc, 15000) and r[7] != "PPLC": continue
    rows[cc].append(dict(id=r[0], name=RENAME.get((cc, r[1]), r[1]), asc=r[2], alt=r[3], lat=float(r[4]), lon=float(r[5]), pop=pop, tz=r[17]))
for cc in EN:                                                     # tiny countries: their largest places
    if len(cc) == 2 and cc not in rows: rows[cc] = []
for line in open(sys.argv[1], encoding="utf-8"):
    r = line.rstrip("\n").split("\t")
    if r[8] in rows and r[17] and r[7] not in SKIP and len(rows[r[8]]) < 3 and int(r[14] or 0) < 15000 and all(c["name"] != r[1] for c in rows[r[8]]):
        rows[r[8]].append(dict(id=r[0], name=r[1], asc=r[2], alt="", lat=float(r[4]), lon=float(r[5]), pop=int(r[14] or 0), tz=r[17]))
rows = {c: v for c, v in rows.items() if v}

def km(a, b):
    x = math.radians(b["lon"] - a["lon"]) * math.cos(math.radians((a["lat"] + b["lat"]) / 2))
    return 6371 * math.hypot(x, math.radians(b["lat"] - a["lat"]))
for cs in rows.values():                                          # two places with the same name: say what the smaller one is near
    seen = collections.defaultdict(list)
    for c in sorted(cs, key=lambda c: -c["pop"]): seen[c["name"]].append(c)
    for same in seen.values():
        for c in same[1:]:
            near = [o for o in cs if o["pop"] > max(c["pop"], 50000) and o["name"] != c["name"]] or [o for o in cs if o["name"] != c["name"]]
            if near: c["near"] = min(near, key=lambda o: km(c, o)); c["label"] = f'{c["name"]} (near {min(near, key=lambda o: km(c, o))["name"]})'
    labels = set()
    for c in list(cs):
        l = c.get("label", c["name"])
        if l in labels: cs.remove(c)
        labels.add(l)

zones = sorted({c["tz"] for v in rows.values() for c in v})
out = ["@" + ",".join(zones)]
for cc in sorted(rows, key=lambda c: plain(NAME.get(c, (EN.get(c, c),))[0])):
    en, sv = NAME.get(cc, (EN.get(cc, cc), SV.get(cc, cc)))
    out.append(f"#{cc}|{en}|{sv}|{METHOD.get(cc, 'mwl')}|{int(cc in HANAFI)}")
    rows[cc].sort(key=lambda c: plain(c["name"]))
    for c in rows[cc]:
        words = set() if plain(c["name"]) == c["asc"].lower() else {c["asc"].lower()}
        if c["pop"] >= 500000 or c["name"] == "Göteborg":
            words |= {plain(a) for a in c["alt"].split(",") if 3 < len(a) < 20 and latin(a)}
        words = sorted(w for w in words if plain(c["name"]) not in w and not re.search("[|;]", w))
        out.append(";".join([c.get("label", c["name"]), f'{c["lat"]:.3f}', f'{c["lon"]:.3f}', str(zones.index(c["tz"]))] + ([" ".join(words)] if words else [])))
open(os.path.join(HERE, "data/cities.txt"), "w", encoding="utf-8").write("\n".join(out) + "\n")

U, A, B = datetime.timezone.utc, 2026, 2046                       # .NET Framework does not know these zone names
lines = []
for z in zones:
    zi = zoneinfo.ZoneInfo(z)
    off = lambda t: int(datetime.datetime.fromtimestamp(t, zi).utcoffset().total_seconds()) // 60
    t, end = int(datetime.datetime(A, 1, 1, tzinfo=U).timestamp()), int(datetime.datetime(B, 1, 1, tzinfo=U).timestamp())
    o = off(t); p = [str(o)]
    while t < end:
        n = t + 5 * 86400
        if off(n) != o:
            lo, hi = t, n
            while hi - lo > 60:
                m = (lo + hi) // 120 * 60
                if off(m) == o: lo = m
                else: hi = m
            o = off(hi); p.append(f"{hi // 60}:{o}")
        t = n
    lines.append(" ".join(p))
open(os.path.join(HERE, "windows/zones.txt"), "w").write("\n".join(lines) + "\n")
print(len(rows), "countries", sum(map(len, rows.values())), "cities", len(zones), "zones")

# what the places are called in each language, where it is not the same as in cities.txt
SCRIPT = {"ar": "؀-ۿ", "fa": "؀-ۿ", "ur": "؀-ۿ", "ru": "Ѐ-ӿ", "hi": "ऀ-ॿ", "bn": "ঀ-৿", "zh": "㐀-鿿"}
ADMIN = re.compile("kommun|municip|gemeente|gmina|comune d|belediye|opština|općina|kecamatan|kabupaten|distri[kc]|landkreis|район|округ|بلدية|محافظة|قضاء|شهرستان|بخش|ضلع|تحصیل|जिला|জেলা|metropol", re.I)
want, best = {c["id"] for v in rows.values() for c in v}, {}
CODE = {"zh-Hans": "zh", "zh-CN": "zh", "hr": "bs", "sr-Latn": "bs"}
for line in open(sys.argv[2], encoding="utf-8"):
    r = line.rstrip("\n").split("\t")
    if r[1] not in want: continue
    l = CODE.get(r[2], r[2])
    if l not in LANGS or r[6] == "1" or r[7] == "1" or (len(r) > 9 and r[9]): continue
    n = " ".join(r[3].split())
    if ADMIN.search(n): continue
    if "(" in n or re.search("[|;,/]", n) or len(n) > 40: continue
    if l in SCRIPT:
        if not re.fullmatch(f"[{SCRIPT[l]} \\-–’'.\u200c·()]+", n): continue
        if l == "ar": n = "".join(c for c in n if not "\u064b" <= c <= "\u0652")
    elif not latin(n.replace("ḩ", "h")): continue
    old = False
    if l == "zh":                                               # simplified characters first
        try: n.encode("gb2312")
        except UnicodeEncodeError: old = True
    rank = (old, r[4] != "1", l != r[2] and r[2] in ("hr", "sr-Latn"), r[5] == "1", int(r[0]))
    k = (l, r[1])
    if k not in best or rank < best[k][0]: best[k] = (rank, n)
FIX = {("SA", "Makkah"): {"zh": "麦加", "bs": "Meka", "sq": "Meka", "so": "Maka", "id": "Makkah", "ms": "Makkah"},
       ("SA", "Madinah"): {"zh": "麦地那", "bs": "Medina", "sq": "Medina", "so": "Madiina", "id": "Madinah", "ms": "Madinah"},
       ("MA", "Casablanca"): {"tr": "Kazablanka"}, ("PK", "Lahore"): {"ur": "لاہور"}}
for (cc, name), f in FIX.items():
    c = next((c for c in rows[cc] if c["name"] == name), None)
    if not c: print("no", name); continue
    for l, n in f.items(): best[l, c["id"]] = (0, n)
os.makedirs(os.path.join(HERE, "data/names"), exist_ok=True)
for l in LANGS:
    T, o, n = Locale(l).territories, [], 0
    for cc in sorted(rows, key=lambda c: plain(NAME.get(c, (EN.get(c, c),))[0])):
        en = NAME.get(cc, (EN.get(cc, cc),))[0]
        nice = {"PS": {"sv": "Palestina", "ar": "فلسطين", "de": "Palästina", "es": "Palestina", "fr": "Palestine", "it": "Palestina", "nl": "Palestina", "pt": "Palestina",
                       "pl": "Palestyna", "tr": "Filistin", "id": "Palestina", "ms": "Palestin", "ur": "فلسطین", "fa": "فلسطین", "ru": "Палестина", "bn": "ফিলিস্তিন",
                       "hi": "फ़िलिस्तीन", "bs": "Palestina", "sq": "Palestina", "so": "Falastiin", "zh": "巴勒斯坦"}}.get(cc, {}).get(l)
        o.append(f"#{cc}|{nice or T.get(cc, en)}")
        used = {c["name"] for c in rows[cc]}
        for i in sorted(range(len(rows[cc])), key=lambda i: -rows[cc][i]["pop"]):
            c = rows[cc][i]; b = best.get((l, c["id"]))
            if not b or b[1] == c["name"] or (b[1] in used and "near" not in c): continue
            used.add(b[1]); n += 1; o.append(f"{i};{b[1]}")
    open(os.path.join(HERE, f"data/names/{l}.txt"), "w", encoding="utf-8").write("\n".join(o) + "\n")
    print(l, n, end="  ")
print()
