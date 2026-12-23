// Prayer times worked out on the computer. The same code as src/times.py; tests/reference.txt keeps them equal.
using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Text;

class Method
{
    public string Id, Name; public double Fajr, Isha, Maghrib; public int IshaMin; public int[] Add;
    public Method(string id, string name, double f, double i, int min, double m, params int[] add)
    { Id = id; Name = name; Fajr = f; Isha = i; IshaMin = min; Maghrib = m; Add = add.Length == 6 ? add : new int[6]; }
}

class DayTimes { public DateTime Date; public long[] T; public bool Near; }

// .NET Framework does not know names such as Europe/Stockholm, so zones.txt holds every clock change until 2046.
class Zone
{
    readonly List<long> from = new List<long>(); readonly List<int> off = new List<int>();
    public Zone(string line)
    {
        var p = line.Split(' ');
        from.Add(long.MinValue); off.Add(int.Parse(p[0], CultureInfo.InvariantCulture));
        foreach (var x in p.Skip(1))
        {
            var q = x.Split(':');
            from.Add(long.Parse(q[0], CultureInfo.InvariantCulture) * 60); off.Add(int.Parse(q[1], CultureInfo.InvariantCulture));
        }
    }
    public DateTime Local(double ts)
    {
        int i = from.Count - 1;
        while (i > 0 && from[i] > ts) i--;
        return Times.Epoch.AddSeconds(Math.Floor(ts) + off[i] * 60);
    }
}

static class Times
{
    public static readonly DateTime Epoch = new DateTime(1970, 1, 1);
    public static readonly string[] Names = { "Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha" };
    public static readonly Method[] Methods = {
        new Method("mwl", "Muslim World League", 18, 17, 0, 0),
        new Method("makkah", "Umm al-Qura, Makkah", 18.5, 0, 90, 0),
        new Method("egypt", "Egyptian General Authority", 19.5, 17.5, 0, 0),
        new Method("karachi", "University of Islamic Sciences, Karachi", 18, 18, 0, 0),
        new Method("isna", "ISNA, North America", 15, 15, 0, 0),
        new Method("turkey", "Diyanet, Türkiye", 18, 17, 0, 0, 0, -7, 5, 4, 7, 0),
        new Method("france", "Musulmans de France (12°)", 12, 12, 0, 0),
        new Method("russia", "Russia", 16, 15, 0, 0),
        new Method("singapore", "Singapore / Indonesia (20°)", 20, 18, 0, 0),
        new Method("jakim", "JAKIM, Malaysia", 18, 18, 0, 0),
        new Method("dubai", "Dubai", 18.2, 18.2, 0, 0, 0, -3, 3, 3, 3, 0),
        new Method("kuwait", "Kuwait", 18, 17.5, 0, 0),
        new Method("qatar", "Qatar", 18, 0, 90, 0),
        new Method("morocco", "Morocco", 19, 17, 0, 0, 0, 0, 5, 0, 5, 0),
        new Method("algeria", "Algeria", 18, 17, 0, 0),
        new Method("tunisia", "Tunisia", 18, 18, 0, 0),
        new Method("jordan", "Jordan", 18, 18, 0, 0, 0, 0, 0, 0, 5, 0),
        new Method("tehran", "Tehran", 17.7, 14, 0, 4.5),
        new Method("jafari", "Shia Ithna-Ashari (Jafari)", 16, 14, 0, 4)
    };
    public static Method Find(string id) { return Methods.FirstOrDefault(m => m.Id == id) ?? Methods[0]; }

    static double Rad(double d) { return d * Math.PI / 180; }
    static double Deg(double r) { return r * 180 / Math.PI; }

    static void Sun(double ts, out double dec, out double eq)
    {
        double t = (ts / 86400 + 2440587.5 - 2451545) / 36525;
        double l = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360; if (l < 0) l += 360;
        double m = 357.52911 + t * (35999.05029 - 0.0001537 * t);
        double e = 0.016708634 - t * 0.000042037;
        double c = Math.Sin(Rad(m)) * (1.914602 - t * 0.004817) + Math.Sin(Rad(2 * m)) * (0.019993 - 0.000101 * t) + Math.Sin(Rad(3 * m)) * 0.000289;
        double om = Rad(125.04 - 1934.136 * t);
        double lam = Rad(l + c - 0.00569 - 0.00478 * Math.Sin(om));
        double ob = Rad(23 + 26.0 / 60 + 21.448 / 3600 - t * 46.815 / 3600 + 0.00256 * Math.Cos(om));
        double y = Math.Tan(ob / 2) * Math.Tan(ob / 2);
        eq = 4 * Deg(y * Math.Sin(2 * Rad(l)) - 2 * e * Math.Sin(Rad(m)) + 4 * e * y * Math.Sin(Rad(m)) * Math.Cos(2 * Rad(l))
            - 0.5 * y * y * Math.Sin(4 * Rad(l)) - 1.25 * e * e * Math.Sin(2 * Rad(m)));
        dec = Deg(Math.Asin(Math.Sin(ob) * Math.Sin(lam)));
    }

    // NaN when the sun never is at this height that day
    static double At(double noon, double lat, double height, int side)
    {
        double t = noon;
        for (int i = 0; i < 5; i++)
        {
            double d, q; Sun(t, out d, out q);
            double x = (Math.Sin(Rad(height)) - Math.Sin(Rad(lat)) * Math.Sin(Rad(d))) / (Math.Cos(Rad(lat)) * Math.Cos(Rad(d)));
            if (!(x >= -1 && x <= 1)) return double.NaN;
            t = noon + side * Deg(Math.Acos(x)) * 240;
        }
        return t;
    }

    public static DayTimes Day(DateTime date, double lat, double lon, Zone tz, Method me, bool hanafi)
    {
        double start = (date.Date - Epoch).TotalSeconds + 43200 - lon * 240, noon = 0, d, q;
        foreach (var k in new[] { 0, -1, 1 })
        {
            noon = start + k * 86400.0;
            for (int i = 0; i < 2; i++) { Sun(noon, out d, out q); noon = start + k * 86400.0 - q * 60; }
            if (tz.Local(noon).Date == date.Date) break;
        }
        bool near = false; double rise, set, next;
        while (true)
        {
            rise = At(noon, lat, -0.833, -1); set = At(noon, lat, -0.833, 1); next = At(noon + 86400, lat, -0.833, -1);
            if (next - set > 600 && set - rise > 600) break;            // false for NaN
            near = true; lat -= lat < 0 ? -0.25 : 0.25;
        }
        double night = next - set;
        double fajr = At(noon, lat, -me.Fajr, -1);
        if (!(rise - fajr <= night * me.Fajr / 60)) fajr = rise - night * me.Fajr / 60;
        double asr = noon;
        for (int i = 0; i < 4; i++)
        {
            Sun(asr, out d, out q);
            asr = At(noon, lat, Deg(Math.Atan(1 / ((hanafi ? 2 : 1) + Math.Tan(Rad(Math.Abs(lat - d)))))), 1);
            if (double.IsNaN(asr)) asr = (noon + set) / 2;
        }
        double maghrib = me.Maghrib > 0 ? At(noon, lat, -me.Maghrib, 1) : set;
        if (!(maghrib - set <= night * me.Maghrib / 60)) maghrib = set + night * me.Maghrib / 60;
        double isha;
        if (me.IshaMin > 0) isha = maghrib + me.IshaMin * 60;
        else
        {
            isha = At(noon, lat, -me.Isha, 1);
            if (!(isha - set <= night * me.Isha / 60)) isha = set + night * me.Isha / 60;
        }
        var six = new[] { fajr, rise, noon, asr, maghrib, isha };
        return new DayTimes { Date = date.Date, Near = near, T = six.Select((t, i) => (long)Math.Floor((t + me.Add[i] * 60) / 60 + 0.5) * 60).ToArray() };
    }
}

class City { public string Label = "", Find = ""; public double Lat, Lon; public int Zone; }
class Country { public string Code, En, Sv, Method, Find; public bool Hanafi; public List<City> Cities = new List<City>(); }

// The list is only read when somebody chooses a city, or once at the start for the clock changes.
static class World
{
    public static string[] ZoneNames = new string[0];
    static string Text(string name)
    {
        using (var r = new StreamReader(Assembly.GetExecutingAssembly().GetManifestResourceStream(name), Encoding.UTF8)) return r.ReadToEnd();
    }
    public static Zone Zone(string name)
    {
        string head;
        using (var r = new StreamReader(Assembly.GetExecutingAssembly().GetManifestResourceStream("cities.txt"), Encoding.UTF8)) head = r.ReadLine();
        int i = Array.IndexOf(head.Substring(1).Split(','), name);
        return i < 0 ? null : new Zone(Text("zones.txt").Split('\n')[i].Trim());
    }
    public static string Plain(string s)
    {
        var b = new StringBuilder();
        foreach (var c in s.Normalize(NormalizationForm.FormKD))
        {
            if (CharUnicodeInfo.GetUnicodeCategory(c) == UnicodeCategory.NonSpacingMark || "‘’ʻ'`".IndexOf(c) >= 0) continue;
            var l = char.ToLowerInvariant(c);
            b.Append(l == 'ø' ? "o" : l == 'ł' ? "l" : l == 'đ' ? "d" : l == 'ı' ? "i" : l == 'æ' ? "ae" : l == 'ß' ? "ss" : l.ToString());
        }
        return b.ToString();
    }
    public static List<Country> Load()
    {
        var all = new List<Country>();
        foreach (var line in Text("cities.txt").Split('\n'))
        {
            if (line.StartsWith("@", StringComparison.Ordinal)) ZoneNames = line.Substring(1).Trim().Split(',');
            else if (line.StartsWith("#", StringComparison.Ordinal))
            {
                var p = line.Substring(1).Trim().Split('|');
                all.Add(new Country { Code = p[0], En = p[1], Sv = p[2], Method = p[3], Hanafi = p[4] == "1", Find = Plain(p[1] + " " + p[2]) + " " + p[0].ToLowerInvariant() });
            }
            else if (line.Length > 3)
            {
                var p = line.Trim().Split(';');
                all[all.Count - 1].Cities.Add(new City
                {
                    Label = p[0], Lat = double.Parse(p[1], CultureInfo.InvariantCulture), Lon = double.Parse(p[2], CultureInfo.InvariantCulture),
                    Zone = int.Parse(p[3], CultureInfo.InvariantCulture), Find = Plain(p[0]) + (p.Length > 4 ? " " + p[4] : "")
                });
            }
        }
        return all;
    }
    public static bool Match(string find, string q)
    {
        return q == "" || find.StartsWith(q, StringComparison.Ordinal) || find.Contains(" " + q) || find.Contains("(" + q) || find.Contains("-" + q);
    }
}
