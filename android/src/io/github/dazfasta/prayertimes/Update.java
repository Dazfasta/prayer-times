package io.github.dazfasta.prayertimes;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

/** The only thing that uses the internet: is there a newer version, and fetch it when you say so; and, two evenings a year, has the new moon been sighted. Android checks that it is signed with the same key. */
final class Update {
    static final String SITE = "https://github.com/Dazfasta/prayer-times/releases/latest/download/", DONE = "installed", MOON = "https://raw.githubusercontent.com/Dazfasta/prayer-times/main/moon.txt";
    interface Step { void to(int percent); }

    private static HttpURLConnection open(String file) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(SITE + file).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(20000); c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new IOException("answer " + c.getResponseCode());
        return c;
    }
    static String moon() throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(MOON).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(8000); h.setUseCaches(false);
        try (InputStream in = h.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0 && out.size() < 100000; ) out.write(b, 0, n);
            return out.toString("UTF-8");
        } finally { h.disconnect(); }
    }
    /** The name of the newer version, or null if this is the latest. */
    static String look(Context c) throws IOException {
        HttpURLConnection h = open("android.txt");
        try (Scanner in = new Scanner(h.getInputStream(), "UTF-8")) {
            int code = in.nextInt(); String name = in.next();
            return code > c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode ? name : null;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) { throw new IOException(e); } finally { h.disconnect(); }
    }
    static void install(Context c, Step step) throws IOException {
        PackageInstaller p = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams o = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        o.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) o.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);      // you have already said yes in the app
        for (PackageInstaller.SessionInfo old : p.getMySessions()) try { p.abandonSession(old.getSessionId()); } catch (RuntimeException e) { }
        int id = p.createSession(o);
        HttpURLConnection h = open("PrayerTimes.apk");
        try (PackageInstaller.Session s = p.openSession(id)) {
            try (InputStream in = h.getInputStream(); OutputStream out = s.openWrite("app", 0, h.getContentLengthLong())) {
                long all = h.getContentLengthLong(), got = 0; byte[] b = new byte[1 << 16]; int last = -1;
                for (int n; (n = in.read(b)) > 0; ) {
                    out.write(b, 0, n); got += n; int pc = all > 0 ? (int) (got * 100 / all) : 0;
                    if (pc != last) step.to(last = pc);
                }
                if (all > 0 && got != all) throw new IOException("cut short");
                s.fsync(out);
            } catch (IOException | RuntimeException e) { s.abandon(); throw e; }
            s.commit(PendingIntent.getBroadcast(c, 2, new Intent(c, Events.class).setAction(DONE), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        } finally { h.disconnect(); }
    }
}
