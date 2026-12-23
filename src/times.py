"""Prayer times worked out on the computer: where the sun is, and the rules each method uses. No internet.

Checked against islam.nu for Stockholm, Malmö and Luleå (see tools/check.py). The same code exists in
windows/Times.cs and mac/Times.swift; tools/check.py writes the reference numbers all three must match."""
import datetime, math, zoneinfo

NAMES = ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"]
# id: (name, fajr angle, isha angle, isha minutes after maghrib, maghrib angle, minutes added to the six times)
METHODS = {
    "mwl": ("Muslim World League", 18, 17, 0, 0, (0, 0, 0, 0, 0, 0)),
    "makkah": ("Umm al-Qura, Makkah", 18.5, 0, 90, 0, (0, 0, 0, 0, 0, 0)),
    "egypt": ("Egyptian General Authority", 19.5, 17.5, 0, 0, (0, 0, 0, 0, 0, 0)),
    "karachi": ("University of Islamic Sciences, Karachi", 18, 18, 0, 0, (0, 0, 0, 0, 0, 0)),
    "isna": ("ISNA, North America", 15, 15, 0, 0, (0, 0, 0, 0, 0, 0)),
    "turkey": ("Diyanet, Türkiye", 18, 17, 0, 0, (0, -7, 5, 4, 7, 0)),
    "france": ("Musulmans de France (12°)", 12, 12, 0, 0, (0, 0, 0, 0, 0, 0)),
    "russia": ("Russia", 16, 15, 0, 0, (0, 0, 0, 0, 0, 0)),
    "singapore": ("Singapore / Indonesia (20°)", 20, 18, 0, 0, (0, 0, 0, 0, 0, 0)),
    "jakim": ("JAKIM, Malaysia", 18, 18, 0, 0, (0, 0, 0, 0, 0, 0)),
    "dubai": ("Dubai", 18.2, 18.2, 0, 0, (0, -3, 3, 3, 3, 0)),
    "kuwait": ("Kuwait", 18, 17.5, 0, 0, (0, 0, 0, 0, 0, 0)),
    "qatar": ("Qatar", 18, 0, 90, 0, (0, 0, 0, 0, 0, 0)),
    "morocco": ("Morocco", 19, 17, 0, 0, (0, 0, 5, 0, 5, 0)),
    "algeria": ("Algeria", 18, 17, 0, 0, (0, 0, 0, 0, 0, 0)),
    "tunisia": ("Tunisia", 18, 18, 0, 0, (0, 0, 0, 0, 0, 0)),
    "jordan": ("Jordan", 18, 18, 0, 0, (0, 0, 0, 0, 5, 0)),
    "tehran": ("Tehran", 17.7, 14, 0, 4.5, (0, 0, 0, 0, 0, 0)),
    "jafari": ("Shia Ithna-Ashari (Jafari)", 16, 14, 0, 4, (0, 0, 0, 0, 0, 0)),
}
sin, cos, tan, rad, deg = math.sin, math.cos, math.tan, math.radians, math.degrees


def sun(ts):
    """The sun's declination in degrees and the equation of time in minutes (Meeus / NOAA)."""
    t = (ts / 86400 + 2440587.5 - 2451545) / 36525
    l = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360
    m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    e = 0.016708634 - t * 0.000042037
    c = sin(rad(m)) * (1.914602 - t * 0.004817) + sin(rad(2 * m)) * (0.019993 - 0.000101 * t) + sin(rad(3 * m)) * 0.000289
    om = rad(125.04 - 1934.136 * t)
    lam = rad(l + c - 0.00569 - 0.00478 * sin(om))
    ob = rad(23 + 26 / 60 + 21.448 / 3600 - t * 46.815 / 3600 + 0.00256 * cos(om))
    y = tan(ob / 2) ** 2
    eq = 4 * deg(y * sin(2 * rad(l)) - 2 * e * sin(rad(m)) + 4 * e * y * sin(rad(m)) * cos(2 * rad(l))
                 - 0.5 * y * y * sin(4 * rad(l)) - 1.25 * e * e * sin(2 * rad(m)))
    return deg(math.asin(sin(ob) * sin(lam))), eq


def at_height(noon, lat, height, side):
    """When the sun is at this height (degrees) before (-1) or after (+1) noon. None if it never is that day."""
    t = noon
    for _i in range(5):
        d = sun(t)[0]
        x = (sin(rad(height)) - sin(rad(lat)) * sin(rad(d))) / (cos(rad(lat)) * cos(rad(d)))
        if not -1 <= x <= 1:
            return None
        t = noon + side * deg(math.acos(x)) * 240
    return t


def day(date, lat, lon, tz, method="mwl", hanafi=False):
    """The six times for a date in the city, as whole-minute UTC timestamps, and True if a nearer latitude was used."""
    _n, fa, ia, imin, ma, add = METHODS[method]
    base = datetime.datetime(date.year, date.month, date.day, 12, tzinfo=datetime.timezone.utc).timestamp() - lon * 240
    for k in (0, -1, 1):                                    # the solar noon that falls on this date in the city
        noon = base + k * 86400
        for _i in range(2):
            noon = base + k * 86400 - sun(noon)[1] * 60
        if datetime.datetime.fromtimestamp(noon, tz).date() == date:
            break
    near = False
    while True:                                             # midnight sun or polar night: go to the nearest latitude that has a sunrise
        rise, sset = at_height(noon, lat, -0.833, -1), at_height(noon, lat, -0.833, 1)
        nxt = at_height(noon + 86400, lat, -0.833, -1)
        if rise and sset and nxt and nxt - sset > 600 and sset - rise > 600:
            break
        near = True
        lat -= math.copysign(0.25, lat)
    night = nxt - sset
    fajr = at_height(noon, lat, -fa, -1)
    # light nights: at most angle/60 of the night, as islam.nu does
    if fajr is None or rise - fajr > night * fa / 60:
        fajr = rise - night * fa / 60
    d = sun(noon)[0]
    asr = noon
    for _i in range(4):
        d = sun(asr)[0]
        asr = at_height(noon, lat, deg(math.atan(1 / ((2 if hanafi else 1) + tan(rad(abs(lat - d)))))), 1) or (noon + sset) / 2
    maghrib = at_height(noon, lat, -ma, 1) if ma else sset
    if maghrib is None or maghrib - sset > night * ma / 60:
        maghrib = sset + night * ma / 60
    if imin:
        isha = maghrib + imin * 60
    else:
        isha = at_height(noon, lat, -ia, 1)
        if isha is None or isha - sset > night * ia / 60:
            isha = sset + night * ia / 60
    six = (fajr, rise, noon, asr, maghrib, isha)
    return [int(math.floor((t + a * 60) / 60 + 0.5)) * 60 for t, a in zip(six, add)], near


def zone(name):
    try:
        return zoneinfo.ZoneInfo(name)
    except Exception:
        return datetime.timezone.utc
