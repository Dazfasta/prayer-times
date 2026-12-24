package io.github.dazfasta.prayertimes;

import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** On the computer: the same numbers as tests/reference.txt, and every language with all its words and names. */
final class Check {
    /** Without answers it is the plain calendar; with them the month follows the answers. */
    private static int moon() {
        int bad = 0; Hijri h = new Hijri();
        for (LocalDate d = LocalDate.of(2026, 1, 1); d.getYear() < 2046; d = d.plusDays(1)) {
            java.time.chrono.HijrahDate x = java.time.chrono.HijrahDate.from(d); int[] o = h.of(d);
            if (o[0] != x.get(java.time.temporal.ChronoField.DAY_OF_MONTH) || o[1] != x.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)) { if (bad++ < 5) System.out.println("hijri " + d); }
        }
        LocalDate s = h.start(1448); System.out.println("Ramadan 1448 begins " + s + ", Eid " + h.end(1448));
        for (int no = 0; no < 3; no++) for (int eid = 0; eid < 2; eid++) for (int undo = 0; undo < 2; undo++) {      // how many evenings without a moon, and 29 or 30 days
            h = new Hijri(); LocalDate b = s.plusDays(no), e = b.plusDays(29 + eid);
            for (LocalDate d = s.minusDays(20); d.isBefore(e.plusDays(20)); d = d.plusDays(1)) {
                int q = h.question(d), want = !d.isBefore(s) && !d.isAfter(b) && d.isBefore(s.plusDays(2)) ? 1 : d.equals(b.plusDays(29)) ? 2 : 0;
                if (q != want) { bad++; System.out.println("question " + no + eid + " " + d + " " + q + " " + want); }
                if (q > 0) { boolean yes = q == 1 ? d.equals(b) : eid == 0; if (undo == 1) { h.answer(d, !yes); h.undo(d); if (h.question(d) != q) { bad++; System.out.println("undo " + d); } } h.answer(d, yes); }
                if (h.ramadan(d) != (!d.isBefore(b) && d.isBefore(e))) { bad++; System.out.println("ramadan " + no + eid + " " + d); }
            }
            LocalDate next = new Hijri().start(1449); if (!h.start(1449).equals(next) || h.question(next) != 1) { bad++; System.out.println("next year"); }
        }
        h = new Hijri(); h.answer(s, true); h.shift(-1); if (!h.start(1448).equals(s.plusDays(1))) { bad++; System.out.println("shift"); }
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
