package io.github.dazfasta.prayertimes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import java.util.List;

/** Nothing runs between the prayers: Android wakes this for a moment when a time has come, and it asks for the next one. */
public final class Events extends BroadcastReceiver {
    private static final String TELL = "tell", DRAW = "draw", MOON = "moon", CHANNEL = "prayer";

    @Override public void onReceive(Context c, Intent i) {
        if (Update.DONE.equals(i.getAction())) {
            int r = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE); MainActivity m = MainActivity.now();
            if (r == PackageInstaller.STATUS_PENDING_USER_ACTION && m != null) { Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT); if (ask != null) m.startActivity(ask); }
            else if (r != PackageInstaller.STATUS_SUCCESS && m != null) m.failed();
            return;
        }
        Store s = new Store(c); long now = System.currentTimeMillis() / 1000;
        if (TELL.equals(i.getAction())) {
            for (Store.Tell t : s.tells(Math.max(s.p.getLong("told", 0), now - 900))) if (t.when <= now) show(s, t);
        }
        update(s);
        if (MOON.equals(i.getAction()) && s.waiting(now)) {
            PendingResult wait = goAsync();
            new Thread(() -> { try { if (s.fetchMoon()) { sighted(s); update(s); } } finally { wait.finish(); } }).start();
        }
    }
    private static void sighted(Store s) {
        int what = s.sighted(System.currentTimeMillis() / 1000);
        if (what > 0) show(s, 2, s.w.t("The new moon has been sighted"), s.w.t(what == 1 ? "Ramadan begins tomorrow" : "It is Eid tomorrow"));
    }

    /** Call after every change: draws the widgets and sets the two alarms. */
    static void update(Store s) {
        long now = System.currentTimeMillis() / 1000;
        s.p.edit().putLong("told", now).commit();
        AlarmManager a = s.c.getSystemService(AlarmManager.class);
        List<Store.Tell> next = s.tells(now);
        PendingIntent tell = intent(s.c, TELL), draw = intent(s.c, DRAW);
        if (next.isEmpty()) a.cancel(tell); else set(a, AlarmManager.RTC_WAKEUP, next.get(0).when, tell);
        long look = s.look(now); PendingIntent moon = intent(s.c, MOON);
        if (look == 0) a.cancel(moon); else set(a, AlarmManager.RTC_WAKEUP, look, moon);
        // the widgets: only while the phone is awake anyway
        if (s.hasCity() && Widget.draw(s)) { Store.Now n = s.now(now); set(a, AlarmManager.RTC, Math.min(n.at, n.midnight), draw); } else a.cancel(draw);
    }
    private static PendingIntent intent(Context c, String what) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, Events.class).setAction(what), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void set(AlarmManager a, int type, long when, PendingIntent p) {
        boolean exact = Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms();
        if (type == AlarmManager.RTC) { if (exact) a.setExact(type, when * 1000, p); else a.set(type, when * 1000, p); }
        else if (exact) a.setExactAndAllowWhileIdle(type, when * 1000, p); else a.setAndAllowWhileIdle(type, when * 1000, p);
    }

    /** The same thing said in a few ways. */
    static final String[] BEGINS = {"It is time for {0}", "{0} has begun", "The time for {0} has come", "It is now {0}", "The time for {0} has begun"}, BEFORE = {"{0} in {1} min", "{0} begins in {1} minutes", "{1} minutes left until {0}"};
    static void show(Store s, Store.Tell t) {
        String name = s.w.t(Times.NAMES[t.prayer]);
        String[] ways = t.before == 0 ? BEGINS : BEFORE; int last = s.p.getInt("said" + ways.length, -1), i = t.before == 1 ? 0 : new java.util.Random().nextInt(ways.length);
        if (i == last && t.before != 1) i = (i + 1) % ways.length;      // never the same twice in a row
        s.p.edit().putInt("said" + ways.length, i).apply();
        show(s, s.w.t(ways[i], name, t.before), t.before == 0 ? s.city() : s.city() + ", " + s.clock(t.at));
    }
    static void show(Store s, String title, String text) { show(s, 1, title, text); }
    private static void show(Store s, int id, String title, String text) {
        NotificationManager m = s.c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, s.w.t("Notification"), NotificationManager.IMPORTANCE_HIGH));
        m.notify(id, new Notification.Builder(s.c, CHANNEL).setSmallIcon(R.drawable.moon).setColor(0xFF2EA06E).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setShowWhen(true).setContentIntent(open(s.c)).build());
    }
    static PendingIntent open(Context c) { return PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE); }
}
