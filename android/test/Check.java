package io.github.dazfasta.prayertimes;

import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** On the computer: the same numbers as tests/reference.txt, and every language with all its words and names. */
final class Check {
    /** Nothing heard: 30 days, never sooner. Something heard: exactly that. */
    private static int moon() {
        int bad = 0; Hijri h = new Hijri();
        for (LocalDate d = LocalDate.of(2026, 1, 1); d.getYear() < 2046; d = d.plusDays(1)) {
            java.time.chrono.HijrahDate x = java.time.chrono.HijrahDate.from(d); int[] o = h.of(d); int m = x.get(java.time.temporal.ChronoField.MONTH_OF_YEAR);
            if ((m < 8 || m > 10) && (o[0] != x.get(java.time.temporal.ChronoField.DAY_OF_MONTH) || o[1] != m) || o[1] == 9 && m == 8) { if (bad++ < 5) System.out.println("hijri " + d); }
        }
        for (int y = 1447; y < 1468; y++) for (int m = 1; m <= 12; m++) {
            long n = (m == 12 ? h.begin(y + 1, 1) : h.begin(y, m + 1)).toEpochDay() - h.begin(y, m).toEpochDay(); if (n < 29 || n > 30) { bad++; System.out.println("calendar " + y + " " + m); }
        }
        LocalDate sure = h.start(1448); System.out.println("Ramadan 1448 without a word " + sure + " to " + h.end(1448));
        for (int early = 0; early < 3; early++) for (int days = 29; days < 31; days++) {
            h = new Hijri(); LocalDate b = sure.minusDays(early), e = b.plusDays(days);
            if (!h.waiting(sure.minusDays(1)) || h.waiting(sure.minusDays(3)) || !h.waiting(sure) || h.ramadan(sure.minusDays(1))) { bad++; System.out.println("waiting for Ramadan"); }
            if (h.read("# x\n9 " + b + " NO\nrubbish\n9 2027-99-99 SE", "SE") || !h.read("9 " + b + " NO,SE", "SE") || h.read("9 " + b + " *", "SE")) { bad++; System.out.println("read"); }
            if (h.sighted(b) != 1 || h.waiting(b) || !h.ramadan(b) || h.ramadan(b.minusDays(1)) || h.waiting(b.plusDays(28)) || !h.waiting(b.plusDays(29))) { bad++; System.out.println("start " + b); }
            h.read("9 " + b + " SE\n10 " + e + " SE", "SE");
            if (h.sighted(e) != 2 || h.ramadan(e) || !h.ramadan(e.minusDays(1)) || h.waiting(e) || h.of(e)[0] != 1 || h.of(e)[1] != 10 || h.of(e.minusDays(1))[0] != days) { bad++; System.out.println("Eid " + e); }
            if (!h.start(1449).equals(new Hijri().start(1449)) || !h.waiting(h.start(1449))) { bad++; System.out.println("next year"); }
        }
        return bad;
    }
    public static void main(String[] a) throws Exception {
        int n = 0, wrong = 0;
        for (String line : Files.readAllLines(Paths.get(a[0], "tests/reference.txt"))) {
            String[] p = line.trim().split(" "); if (p.length != 13) continue;
            Times.Day d = Times.day(LocalDate.parse(p[3]), Double.parseDouble(p[0]), Double.parseDouble(p[1]), Times.zone(p[2]), Times.method(p[4]), p[5].equals("1"));
            StringBuilder b = new StringBuilder(); for (long t : d.t) b.append(t / 60).append(' '); b.append(d.near ? 1 : 0); n++;
            if (!b.toString().equals(String.join(" ", Arrays.copyOfRange(p, 6, 13)))) { if (wrong++ < 5) System.out.println(line + " -> " + b); }
        }
        World.Files f = x -> Files.newInputStream(Paths.get(a[0], "data", x)); int cities = 0;
        for (String[] l : World.languages(f)) {
            World.Lang w = World.lang(f, l[0]); List<World.Country> all = World.countries(f, w); int c = 0; for (World.Country x : all) c += x.cities.size();
            if (cities == 0) cities = c;
            if (c != cities || !l[0].equals("en") && w.t("When it begins").equals("When it begins") || World.search(all, null, "stockholm").isEmpty()) { wrong++; System.out.println("language " + l[0]); }
            if ("sv en ar".contains(l[0])) System.out.println(w.date(LocalDate.of(2026, 12, 23)) + " | " + w.clock(17, 5, true) + " | " + w.t("Next: {0} at {1}", w.t("Asr"), "12:43") + " | " + World.search(all, null, "goteb").get(0).name);
        }
        double[][] q = {{40.7128, -74.006, 58.48}, {51.5074, -0.1278, 118.99}, {-6.2088, 106.8456, 295.15}};       // New York, London, Jakarta
        for (double[] x : q) if (Math.abs(Times.qibla(x[0], x[1]) - x[2]) > 0.1) { wrong++; System.out.println("qibla " + Times.qibla(x[0], x[1])); }
        wrong += moon();
        System.out.println("Stockholm qibla " + Times.qibla(59.33, 18.07));
        System.out.println(n + " checked, " + wrong + " wrong, " + cities + " cities");
        if (n != 3000 || wrong > 0) System.exit(1);
    }
}
