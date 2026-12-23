package io.github.dazfasta.prayertimes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Where the sun is, and the rules each method uses. The same as src/times.py; Check.java compares with tests/reference.txt. */
final class Times {
    static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};

    static final class Method {
        final String id, name; final double fajr, isha, after, maghrib; final int[] add;
        Method(String id, String name, double fajr, double isha, double after, double maghrib, int[] add) {
            this.id = id; this.name = name; this.fajr = fajr; this.isha = isha; this.after = after; this.maghrib = maghrib; this.add = add;
        }
    }
    static final Method[] METHODS = {
        new Method("mwl", "Muslim World League", 18, 17, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("makkah", "Umm al-Qura, Makkah", 18.5, 0, 90, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("egypt", "Egyptian General Authority", 19.5, 17.5, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("karachi", "University of Islamic Sciences, Karachi", 18, 18, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("isna", "ISNA, North America", 15, 15, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("turkey", "Diyanet, Türkiye", 18, 17, 0, 0, new int[]{0, -7, 5, 4, 7, 0}),
        new Method("france", "Musulmans de France (12°)", 12, 12, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("russia", "Russia", 16, 15, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("singapore", "Singapore / Indonesia (20°)", 20, 18, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("jakim", "JAKIM, Malaysia", 18, 18, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("dubai", "Dubai", 18.2, 18.2, 0, 0, new int[]{0, -3, 3, 3, 3, 0}),
        new Method("kuwait", "Kuwait", 18, 17.5, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("qatar", "Qatar", 18, 0, 90, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("morocco", "Morocco", 19, 17, 0, 0, new int[]{0, 0, 5, 0, 5, 0}),
        new Method("algeria", "Algeria", 18, 17, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("tunisia", "Tunisia", 18, 18, 0, 0, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("jordan", "Jordan", 18, 18, 0, 0, new int[]{0, 0, 0, 0, 5, 0}),
        new Method("tehran", "Tehran", 17.7, 14, 0, 4.5, new int[]{0, 0, 0, 0, 0, 0}),
        new Method("jafari", "Shia Ithna-Ashari (Jafari)", 16, 14, 0, 4, new int[]{0, 0, 0, 0, 0, 0})
    };
    static Method method(String id) { for (Method m : METHODS) if (m.id.equals(id)) return m; return METHODS[0]; }

    static final class Day { final long[] t = new long[6]; boolean near; }

    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }

    /** the sun's declination in degrees and the equation of time in minutes (Meeus / NOAA) */
    private static double[] sun(double ts) {
        double t = (ts / 86400 + 2440587.5 - 2451545) / 36525;
        double l = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360; if (l < 0) l += 360;
        double m = 357.52911 + t * (35999.05029 - 0.0001537 * t), e = 0.016708634 - t * 0.000042037;
        double c = sin(m) * (1.914602 - t * 0.004817) + sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289;
        double om = 125.04 - 1934.136 * t, lam = l + c - 0.00569 - 0.00478 * sin(om);
        double ob = 23 + 26 / 60.0 + 21.448 / 3600 - t * 46.815 / 3600 + 0.00256 * cos(om), y = Math.pow(Math.tan(Math.toRadians(ob) / 2), 2);
        double eq = 4 * Math.toDegrees(y * sin(2 * l) - 2 * e * sin(m) + 4 * e * y * sin(m) * cos(2 * l) - 0.5 * y * y * sin(4 * l) - 1.25 * e * e * sin(2 * m));
        return new double[]{Math.toDegrees(Math.asin(sin(ob) * sin(lam))), eq};
    }

    /** when the sun is at this height before (-1) or after (+1) noon; NaN if it never is that day */
    private static double at(double noon, double lat, double height, int side) {
        double t = noon;
        for (int i = 0; i < 5; i++) {
            double d = sun(t)[0], x = (sin(height) - sin(lat) * sin(d)) / (cos(lat) * cos(d));
            if (!(x >= -1 && x <= 1)) return Double.NaN;
            t = noon + side * Math.toDegrees(Math.acos(x)) * 240;
        }
        return t;
    }

    /** the six times for a date in the city, in seconds since 1970 */
    static Day day(LocalDate date, double lat, double lon, ZoneId tz, Method m, boolean hanafi) {
        double base = date.atTime(12, 0).toEpochSecond(ZoneOffset.UTC) - lon * 240, noon = base;
        for (int k : new int[]{0, -1, 1}) {
            noon = base + k * 86400;
            for (int i = 0; i < 2; i++) noon = base + k * 86400 - sun(noon)[1] * 60;
            if (Instant.ofEpochSecond((long) Math.floor(noon)).atZone(tz).toLocalDate().equals(date)) break;
        }
        Day out = new Day(); double rise, set, nxt;
        while (true) {                                      // midnight sun or polar night: the nearest latitude that has a sunrise
            rise = at(noon, lat, -0.833, -1); set = at(noon, lat, -0.833, 1); nxt = at(noon + 86400, lat, -0.833, -1);
            if (nxt - set > 600 && set - rise > 600) break;
            out.near = true; lat -= Math.copySign(0.25, lat);
        }
        double night = nxt - set, fajr = at(noon, lat, -m.fajr, -1);
        if (!(rise - fajr <= night * m.fajr / 60)) fajr = rise - night * m.fajr / 60;       // light nights
        double asr = noon;
        for (int i = 0; i < 4; i++) {
            double d = sun(asr)[0];
            asr = at(noon, lat, Math.toDegrees(Math.atan(1 / ((hanafi ? 2 : 1) + Math.tan(Math.toRadians(Math.abs(lat - d)))))), 1);
            if (Double.isNaN(asr)) asr = (noon + set) / 2;
        }
        double maghrib = m.maghrib > 0 ? at(noon, lat, -m.maghrib, 1) : set;
        if (!(maghrib - set <= night * m.maghrib / 60)) maghrib = set + night * m.maghrib / 60;
        double isha = m.after > 0 ? maghrib + m.after * 60 : at(noon, lat, -m.isha, 1);
        if (m.after == 0 && !(isha - set <= night * m.isha / 60)) isha = set + night * m.isha / 60;
        double[] six = {fajr, rise, noon, asr, maghrib, isha};
        for (int i = 0; i < 6; i++) out.t[i] = (long) Math.floor((six[i] + m.add[i] * 60) / 60 + 0.5) * 60;
        return out;
    }

    /** The direction to the Kaaba, in degrees from true north. */
    static double qibla(double lat, double lon) {
        double d = 39.8262 - lon, a = Math.toDegrees(Math.atan2(sin(d), cos(lat) * Math.tan(Math.toRadians(21.4225)) - sin(lat) * cos(d)));
        return (a + 360) % 360;
    }

    static ZoneId zone(String name) { try { return ZoneId.of(name); } catch (Exception e) { return ZoneOffset.UTC; } }
}
