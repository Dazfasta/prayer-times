package io.github.dazfasta.prayertimes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The words and the city list, from the same files as on the computer. No Android here, so Check.java can test it. */
final class World {
    interface Files { InputStream open(String name) throws IOException; }

    static String read(Files files, String name) {
        try (InputStream in = files.open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) { throw new RuntimeException(e); }
    }

    static final class Lang {
        String code; boolean rtl;
        private String[] head; private final Map<String, String> words = new HashMap<>();

        String t(String s, Object... a) {
            String w = words.get(s); if (w == null) w = s;
            for (int i = 0; i < a.length; i++) w = w.replace("{" + i + "}", String.valueOf(a[i]));
            return w;
        }
        String date(LocalDate d) {
            return head[5].replace("{0}", head[6].split(",")[d.getDayOfWeek().getValue() - 1]).replace("{1}", "" + d.getDayOfMonth()).replace("{2}", head[7].split(",")[d.getMonthValue() - 1]);
        }
        String weekday(LocalDate d) { return head[6].split(",")[d.getDayOfWeek().getValue() - 1]; }
        String clock(int h, int m, boolean h12) {
            if (!h12) return (h < 10 ? "0" : "") + h + (m < 10 ? ":0" : ":") + m;
            String half = head[h < 12 ? 3 : 4], t = (h + 11) % 12 + 1 + (m < 10 ? ":0" : ":") + m;
            return code.equals("zh") ? half + t : t + " " + half;
        }
    }

    /** {code, name} of each language */
    static List<String[]> languages(Files f) {
        List<String[]> out = new ArrayList<>();
        for (String b : read(f, "lang.txt").substring(1).split("\n@")) out.add(b.split("\\|", 3));
        return out;
    }

    static Lang lang(Files f, String want) {
        String en = null, mine = null;
        for (String b : read(f, "lang.txt").substring(1).split("\n@")) {
            if (b.startsWith("en|")) en = b;
            if (b.startsWith(want + "|")) mine = b;
        }
        if (mine == null) mine = en;
        String[] a = en.split("\n"), b = mine.split("\n");
        Lang l = new Lang();
        l.head = b[0].split("\\|"); l.code = l.head[0]; l.rtl = l.head[2].equals("rtl");
        for (int i = 1; i < a.length && i < b.length; i++) l.words.put(a[i], b[i]);
        return l;
    }

    static final class Country { String code, en, name, method; boolean hanafi; final List<City> cities = new ArrayList<>(); }
    static final class City { Country land; String name, find, lat, lon, tz; }

    /** All countries, sorted, with their cities, sorted, named in this language. */
    static List<Country> countries(Files f, Lang l) {
        Map<String, Map<Integer, String>> names = new HashMap<>();
        if (!l.code.equals("en")) {
            Map<Integer, String> land = null;
            for (String line : read(f, "names/" + l.code + ".txt").split("\n")) {
                if (line.startsWith("#")) {
                    int i = line.indexOf('|');
                    names.put(line.substring(1, i), land = new HashMap<>()); land.put(-1, line.substring(i + 1));
                } else if (!line.isEmpty()) {
                    int i = line.indexOf(';');
                    land.put(Integer.parseInt(line.substring(0, i)), line.substring(i + 1));
                }
            }
        }
        List<Country> out = new ArrayList<>(); String[] zones = {}; Country c = null; Map<Integer, String> own = null;
        Map<String, String> by = new HashMap<>(); List<Object[]> near = new ArrayList<>();
        for (String line : (read(f, "cities.txt") + "\n#").split("\n")) {
            if (line.startsWith("@")) zones = line.substring(1).split(",");
            else if (line.startsWith("#")) {
                for (Object[] n : near) {                       // "Name (near Town)": the town in this language too
                    String town = by.get((String) n[1]);
                    ((City) n[0]).name = l.t("{0} (near {1})", ((City) n[0]).name, town == null ? n[1] : town);
                }
                near.clear(); by.clear();
                if (line.length() == 1) break;
                String[] p = line.substring(1).split("\\|");
                c = new Country(); c.code = p[0]; c.en = p[1]; c.method = p[3]; c.hanafi = p[4].equals("1");
                own = names.get(c.code); if (own == null) own = new HashMap<>();
                c.name = own.containsKey(-1) ? own.get(-1) : c.en;
                out.add(c);
            } else if (!line.isEmpty()) {
                String[] p = line.split(";");
                City x = new City(); x.land = c; x.lat = p[1]; x.lon = p[2]; x.tz = zones[Integer.parseInt(p[3])];
                int i = p[0].indexOf(" (near "); String base = i < 0 ? p[0] : p[0].substring(0, i), mine = own.get(c.cities.size());
                x.name = mine == null ? base : mine;
                x.find = (mine == null ? "" : key(mine) + " ") + plain(p[0]) + (p.length > 4 ? " " + p[4] : "");
                if (i >= 0) near.add(new Object[]{x, p[0].substring(i + 7, p[0].length() - 1)});
                if (!by.containsKey(base)) by.put(base, x.name);
                c.cities.add(x);
            }
        }
        out.sort((a, b) -> order(a.name, l.code).compareTo(order(b.name, l.code)));
        return out;
    }

    static List<City> sorted(Country c, String lang) {
        Map<City, String> k = new HashMap<>();
        for (City x : c.cities) k.put(x, order(x.name, lang));
        List<City> out = new ArrayList<>(c.cities);
        out.sort((a, b) -> k.get(a).compareTo(k.get(b)));
        return out;
    }

    /** Cities that match, the closest match first, at most 80. */
    static List<City> search(List<Country> all, Country only, String text) {
        String q = plain(text.trim()); List<List<City>> hit = new ArrayList<>();
        for (int i = 0; i < 3; i++) hit.add(new ArrayList<>());
        for (Country c : all) if (only == null || only == c) for (City x : c.cities) {
            int i = x.find.indexOf(q);
            if (i >= 0) hit.get(i == 0 ? 0 : x.find.contains(" " + q) ? 1 : 2).add(x);
        }
        List<City> out = new ArrayList<>();
        for (List<City> h : hit) { Collections.sort(h, (a, b) -> a.find.length() - b.find.length()); out.addAll(h); }
        return out.size() > 80 ? out.subList(0, 80) : out;
    }

    private static final String FROM = "øłđıæß‘’ʻ'`ىیکةہۃـ\u200c";
    private static final String[] TO = {"o", "l", "d", "i", "ae", "ss", "", "", "", "", "", "ي", "ي", "ك", "ه", "ه", "ه", "", " "};

    static String plain(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length() && ascii; i++) ascii = s.charAt(i) < 128 && s.charAt(i) != '\'' && s.charAt(i) != '`';
        if (ascii) return s.toLowerCase(Locale.ROOT);
        s = Normalizer.normalize(s, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i); int k = FROM.indexOf(c);
            if (k >= 0) b.append(TO[k]); else if (Character.getType(c) != Character.NON_SPACING_MARK) b.append(c);
        }
        return b.toString();
    }
    /** Arabic names can be found with and without the article */
    private static String key(String name) {
        String p = plain(name); StringBuilder b = new StringBuilder(p);
        if (p.contains("ال")) for (String w : p.split(" ")) if (w.startsWith("ال") && w.length() > 4) b.append(' ').append(w.substring(2));
        return b.toString();
    }
    private static String order(String s, String lang) {
        if ("ar fa ur ru hi bn zh".contains(lang) && !s.isEmpty() && s.charAt(0) < '\u0370') return "\uffff" + plain(s);
        if (lang.equals("sv")) s = s.toLowerCase(Locale.ROOT).replace("å", "z~1").replace("ä", "z~2").replace("ö", "z~3");
        return plain(s);
    }
}
