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
        System.out.println(n + " checked, " + wrong + " wrong, " + cities + " cities");
        if (n != 3000 || wrong > 0) System.exit(1);
    }
}
