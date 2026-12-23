package io.github.dazfasta.prayertimes;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.text.format.DateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The choices, and what to show right now. */
final class Store {
    final Context c; final SharedPreferences p; final World.Files files; final World.Lang w;

    Store(Context c) {
        this.c = c; p = c.getSharedPreferences("settings", Context.MODE_PRIVATE); files = c.getAssets()::open;
        w = World.lang(files, langCode());
    }
    private String langCode() {
        String l = p.getString("lang", "auto");
        if (!l.equals("auto")) return l;
        LocaleList all = c.getResources().getConfiguration().getLocales();
        l = all.isEmpty() ? "en" : all.get(0).getLanguage();
        return l.equals("hr") ? "bs" : l.equals("in") ? "id" : l;
    }
    boolean hasCity() { return p.contains("lat"); }
    String city() { return p.getString("name", ""); }
    ZoneId tz() { return Times.zone(p.getString("tz", "UTC")); }
    boolean h12() { return p.contains("h12") ? p.getBoolean("h12", false) : !DateFormat.is24HourFormat(c); }
    boolean hanafi() { return p.contains("hanafi") ? p.getBoolean("hanafi", false) : p.getBoolean("land_hanafi", false); }
    Times.Method landMethod() { return Times.method(p.getString("land_method", "mwl")); }
    Times.Method method() { String m = p.getString("method", "auto"); return m.equals("auto") ? landMethod() : Times.method(m); }
    boolean watch() { return p.getBoolean("watch", false); }
    /** This phone's colours, or the light or dark ones that were chosen. */
    static Context look(Context c, String look) {
        if (look.equals("auto")) return c;
        Configuration k = new Configuration(c.getResources().getConfiguration());
        k.uiMode = k.uiMode & ~Configuration.UI_MODE_NIGHT_MASK | (look.equals("dark") ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return c.createConfigurationContext(k);
    }
    String look() { return p.getString("look", "auto"); }
    double qibla() { return Times.qibla(Double.parseDouble(p.getString("lat", "0")), Double.parseDouble(p.getString("lon", "0"))); }
    boolean remind() { return p.getBoolean("remind", false); }
    boolean start() { return p.getBoolean("start", true); }
    TreeSet<Integer> before() {
        TreeSet<Integer> out = new TreeSet<>();
        for (String s : p.getString("before", "").split(" ")) if (!s.isEmpty()) out.add(Integer.parseInt(s));
        return out;
    }
    void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    void set(String k, String v) { p.edit().putString(k, v).apply(); }
    void city(World.City x) {
        p.edit().putString("name", x.name).putString("lat", x.lat).putString("lon", x.lon).putString("tz", x.tz).putString("country", x.land.code)
            .putString("land_method", x.land.method).putBoolean("land_hanafi", x.land.hanafi).apply();
    }

    Times.Day day(LocalDate d) {
        return Times.day(d, Double.parseDouble(p.getString("lat", "0")), Double.parseDouble(p.getString("lon", "0")), tz(), method(), hanafi());
    }
    String clock(long t) { ZonedDateTime d = Instant.ofEpochSecond(t).atZone(tz()); return w.clock(d.getHour(), d.getMinute(), h12()); }

    static final class Now {
        LocalDate date; long[] six; boolean near, tomorrow; int next; long at, midnight;
    }
    Now now(long now) {
        Now n = new Now(); ZoneId tz = tz();
        LocalDate here = Instant.ofEpochSecond(now).atZone(tz).toLocalDate();
        n.midnight = here.plusDays(1).atStartOfDay(tz).toEpochSecond();
        Times.Day d = day(here.minusDays(1));
        if (now < d.t[5]) here = here.minusDays(1); else d = day(here);     // light nights: Isha can be after midnight
        n.date = here; n.six = d.t; n.near = d.near; n.next = -1;
        for (int i = 0; i < 6 && n.next < 0; i++) if (d.t[i] > now) n.next = i;
        n.tomorrow = n.next < 0;
        if (n.tomorrow) { n.next = 0; n.at = day(here.plusDays(1)).t[0]; } else n.at = d.t[n.next];
        return n;
    }
    String next(Now n) { return w.t(n.tomorrow ? "Next: {0} tomorrow at {1}" : "Next: {0} at {1}", w.t(Times.NAMES[n.next]), clock(n.at)); }

    /** One notification: when, which prayer, and how many minutes before it. */
    static final class Tell { long when, at; int prayer, before; }
    /** Those after one moment, until the day after tomorrow, in order. */
    List<Tell> tells(long after) {
        List<Tell> out = new ArrayList<>();
        if (!hasCity() || !remind()) return out;
        TreeSet<Integer> min = before(); if (start()) min.add(0);
        LocalDate d = Instant.ofEpochSecond(after).atZone(tz()).toLocalDate();
        for (int k = -1; k < 3; k++) {
            long[] six = day(d.plusDays(k)).t;
            for (int i = 0; i < 6; i++) if (i != 1) for (int m : min) if (six[i] - m * 60L > after) {
                Tell t = new Tell(); t.at = six[i]; t.when = t.at - m * 60L; t.prayer = i; t.before = m; out.add(t);
            }
        }
        out.sort((a, b) -> Long.compare(a.when, b.when));
        return out;
    }
}
