"""Writes tests/reference.txt: times all three versions (Python, C#, Swift) must agree on.
Each line: lat lon zone date method hanafi, then the six times as UTC minutes and 1 if a nearer latitude was used."""
import datetime, os, random, sys
HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
sys.path.insert(0, os.path.join(HERE, "src"))
import core, times
random.seed(7)
lands, zones = core.countries()
out = []
for i in range(3000):
    l = random.choice(lands)
    c = core.city(l, random.choice(l["cities"]), zones, "", "en")
    d = datetime.date(2026, 1, 1) + datetime.timedelta(random.randrange(7000))
    m, h = random.choice(list(times.METHODS)), random.random() < .5
    six, near = times.day(d, c["lat"], c["lon"], times.zone(c["tz"]), m, h)
    out.append(" ".join(map(str, [c["lat"], c["lon"], c["tz"], d, m, int(h)] + [t // 60 for t in six] + [int(near)])))
os.makedirs(os.path.join(HERE, "tests"), exist_ok=True)
open(os.path.join(HERE, "tests/reference.txt"), "w").write("\n".join(out) + "\n")
