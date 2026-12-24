package io.github.dazfasta.prayertimes;

import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;

/**
 * The Hijri calendar (Umm al-Qura). Ramadan and Eid are never guessed: they begin the day after the new moon was sighted, which moon.txt tells,
 * or when it is certain anyway: a day after the calendar, because some countries began the month before a day later, and Eid after 30 days. Days are epoch days, 0 = not known.
 */
final class Hijri {
    int move; long start, end;

    private LocalDate first(int year, int month) { return LocalDate.from(HijrahDate.of(year, month, 1)).minusDays(move); }
    private int year(LocalDate d) { return HijrahDate.from(d.plusDays(move)).get(ChronoField.YEAR); }
    private boolean knowsStart(int year) { return start != 0 && Math.abs(start - first(year, 9).toEpochDay()) <= 4; }
    private boolean knowsEnd(int year) { return end != 0 && Math.abs(end - first(year, 10).toEpochDay()) <= 4 && end > start(year).toEpochDay(); }
    /** The first day of the fast, and Eid. */
    LocalDate start(int year) { return knowsStart(year) ? LocalDate.ofEpochDay(start) : first(year, 9).plusDays(1); }
    LocalDate end(int year) { return knowsEnd(year) ? LocalDate.ofEpochDay(end) : start(year).plusDays(30); }

    /** The first day of any month, for the calendar: worked out, but with what the moon has decided. */
    LocalDate begin(int year, int month) {
        LocalDate d = first(year, month);
        if (month == 9 && knowsStart(year)) return start(year);
        if (month == 10 && knowsEnd(year)) return end(year);
        return d;
    }

    /** The days everyone marks: month, day. */
    static final int[][] FEASTS = {{1, 1}, {1, 10}, {9, 1}, {10, 1}, {12, 9}, {12, 10}};
    static final String[] FEAST = {"Islamic new year", "Ashura", "Ramadan", "Eid al-Fitr", "Day of Arafah", "Eid al-Adha"};

    /** {day, month, year} */
    int[] of(LocalDate d) {
        HijrahDate h = HijrahDate.from(d.plusDays(move)); int y = h.get(ChronoField.YEAR), m = h.get(ChronoField.MONTH_OF_YEAR);
        if (m < 8 || m > 10) return new int[]{h.get(ChronoField.DAY_OF_MONTH), m, y};
        LocalDate s = start(y), e = end(y), from = d.isBefore(s) ? first(y, 8) : d.isBefore(e) ? s : e;
        return new int[]{(int) Math.min(30, d.toEpochDay() - from.toEpochDay() + 1), d.isBefore(s) ? 8 : d.isBefore(e) ? 9 : 10, y};
    }
    boolean ramadan(LocalDate d) { return of(d)[1] == 9; }
    /** The moon was sighted the evening before this day: 1 it is the first of Ramadan, 2 it is Eid, 0 neither. */
    int sighted(LocalDate d) { int y = year(d); return knowsStart(y) && d.equals(start(y)) ? 1 : knowsEnd(y) && d.equals(end(y)) ? 2 : 0; }
    /** Could this day be the first of the month, with nothing heard yet? */
    boolean waiting(LocalDate d) {
        int y = year(d);
        return !knowsStart(y) && !d.isBefore(first(y, 8).plusDays(29)) && !d.isAfter(start(y)) || !knowsEnd(y) && !d.isBefore(eid(y)) && !d.isAfter(end(y));
    }
    /** The first day that can be Eid: after 29 days, one less if nobody said when the fast began. */
    private LocalDate eid(int year) { return start(year).plusDays(knowsStart(year) ? 29 : 28); }
    /** The lines of moon.txt: month, first day, countries. The last one for this country counts. True if something is new. */
    boolean read(String text, String country) {
        long s = start, e = end;
        for (String l : text.split("\n")) try {
            String[] p = l.trim().split("\\s+"); if (l.startsWith("#") || p.length < 3) continue;
            if (!p[2].equals("*") && !java.util.Arrays.asList(p[2].split(",")).contains(country)) continue;
            long d = LocalDate.parse(p[1]).toEpochDay(); if (p[0].equals("9")) s = d; else if (p[0].equals("10")) e = d;
        } catch (RuntimeException x) { }                            // a line it does not understand
        boolean news = s != start || e != end; start = s; end = e; return news;
    }
    /** Today is another date where you live. */
    void shift(int days) { if (Math.abs(move + days) > 3) return; move += days; if (start != 0) start -= days; if (end != 0) end -= days; }
}
