#!/usr/bin/env python3
"""Makes data/cities.txt and windows/zones.txt from GeoNames cities1000.txt (CC BY 4.0, https://www.geonames.org).
   python3 tools/make_data.py PATH/TO/cities1000.txt        (needs python-babel)"""
import collections, datetime, math, os, re, sys, unicodedata, zoneinfo
from babel import Locale
HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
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
    rows[cc].append(dict(name=RENAME.get((cc, r[1]), r[1]), asc=r[2], alt=r[3], lat=float(r[4]), lon=float(r[5]), pop=pop, tz=r[17]))
for cc in EN:                                                     # tiny countries: their largest places
    if len(cc) == 2 and cc not in rows: rows[cc] = []
for line in open(sys.argv[1], encoding="utf-8"):
    r = line.rstrip("\n").split("\t")
    if r[8] in rows and r[17] and r[7] not in SKIP and len(rows[r[8]]) < 3 and int(r[14] or 0) < 15000 and all(c["name"] != r[1] for c in rows[r[8]]):
        rows[r[8]].append(dict(name=r[1], asc=r[2], alt="", lat=float(r[4]), lon=float(r[5]), pop=int(r[14] or 0), tz=r[17]))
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
            if near: c["label"] = f'{c["name"]} (near {min(near, key=lambda o: km(c, o))["name"]})'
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
    for c in sorted(rows[cc], key=lambda c: plain(c["name"])):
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
