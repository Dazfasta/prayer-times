package io.github.dazfasta.prayertimes;

import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;

/** The Hijri calendar (Umm al-Qura), and what your mosque said: Ramadan begins when the new moon is seen, so the app asks. Days are epoch days, 0 = not known. */
final class Hijri {
    int move; long start, end, answered; boolean sure;

    private LocalDate first(int year, int month) { return LocalDate.from(HijrahDate.of(year, month, 1)).minusDays(move); }
    private int year(LocalDate d) { return HijrahDate.from(d.plusDays(move)).get(ChronoField.YEAR); }
    private boolean mine(int year) { return start != 0 && Math.abs(start - first(year, 9).toEpochDay()) <= 4; }
    /** The first day of the fast, and Eid. */
    LocalDate start(int year) { return mine(year) ? LocalDate.ofEpochDay(start) : first(year, 9); }
    private boolean knowsEnd(int year) { long n = end - start(year).toEpochDay(); return end != 0 && (n == 29 || n == 30); }
    LocalDate end(int year) { return knowsEnd(year) ? LocalDate.ofEpochDay(end) : start(year).plusDays(first(year, 10).toEpochDay() - first(year, 9).toEpochDay()); }

    /** {day, month, year} */
    int[] of(LocalDate d) {
        HijrahDate h = HijrahDate.from(d.plusDays(move)); int y = h.get(ChronoField.YEAR), m = h.get(ChronoField.MONTH_OF_YEAR); LocalDate s = start(y), e = end(y);
        if (m < 8 || m > 10) return new int[]{h.get(ChronoField.DAY_OF_MONTH), m, y};
        LocalDate from = d.isBefore(s) ? first(y, 8) : d.isBefore(e) ? s : e;
        return new int[]{(int) Math.min(30, d.toEpochDay() - from.toEpochDay() + 1), d.isBefore(s) ? 8 : d.isBefore(e) ? 9 : 10, y};
    }
    boolean ramadan(LocalDate d) { return of(d)[1] == 9; }

    /** What to ask about a day: 1 does Ramadan begin then, 2 is it Eid, 0 nothing. */
    int question(LocalDate d) {
        int y = year(d); LocalDate s = start(y);
        if (d.equals(s) && !(sure && mine(y)) && !s.isAfter(first(y, 9).plusDays(1))) return 1;
        return d.equals(s.plusDays(29)) && !knowsEnd(y) ? 2 : 0;
    }
    void answer(LocalDate d, boolean yes) {
        int q = question(d); long x = d.toEpochDay(); if (q == 0) return;
        if (q == 1) { start = yes ? x : x + 1; sure = yes; end = 0; } else end = yes ? x : x + 1;      // no moon after 29 days: the month has 30
        answered = x;
    }
    /** Pressed the wrong one: ask again. */
    boolean canUndo(LocalDate d) { return answered != 0 && answered == d.toEpochDay(); }
    void undo(LocalDate d) {
        if (!canUndo(d)) return;
        if (end != 0) end = 0; else { start = answered; sure = false; }
        answered = 0;
    }
    /** The week before, as long as nobody has seen the moon: when it probably begins. Otherwise null. */
    LocalDate soon(LocalDate d) { int y = year(d); LocalDate s = start(y); return d.isBefore(s) && !d.isBefore(s.minusDays(7)) && !(sure && mine(y)) ? s : null; }
    /** Today is another date where you live. */
    void shift(int days) { if (Math.abs(move + days) > 3) return; move += days; if (start != 0) start -= days; if (end != 0) end -= days; answered = 0; }
}
