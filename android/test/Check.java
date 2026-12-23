package io.github.dazfasta.prayertimes;

import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** On the computer: the same numbers as tests/reference.txt, and every language with all its words and names. */
final class Check {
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
        java.time.chrono.HijrahDate h = java.time.chrono.HijrahDate.from(LocalDate.of(2027, 2, 8)); System.out.println("8 Feb 2027 = " + h);
        System.out.println("Stockholm qibla " + Times.qibla(59.33, 18.07));
        System.out.println(n + " checked, " + wrong + " wrong, " + cities + " cities");
        if (n != 3000 || wrong > 0) System.exit(1);
    }
}
