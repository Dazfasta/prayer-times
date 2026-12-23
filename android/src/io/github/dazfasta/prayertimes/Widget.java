package io.github.dazfasta.prayertimes;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

/** The home screen widget. The countdown is Android's own, drawn by the home screen while you look at it: the app itself does not run. */
public class Widget extends AppWidgetProvider {
    private static final int[] ROW = {R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5}, NAME = {R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4, R.id.n5},
        TIME = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { Events.update(new Store(c)); }

    /** Draws them all; false if there are none. */
    static boolean draw(Store s) {
        AppWidgetManager m = AppWidgetManager.getInstance(s.c);
        if (m == null) return false;
        ComponentName big = new ComponentName(s.c, Widget.class), small = new ComponentName(s.c, WidgetSmall.class);
        boolean a = m.getAppWidgetIds(big).length > 0, b = m.getAppWidgetIds(small).length > 0;
        if (a) m.updateAppWidget(big, views(s, false));
        if (b) m.updateAppWidget(small, views(s, true));
        return a || b;
    }

    /** When it follows the system, the home screen itself changes the colour together with the phone. */
    private static void paint(RemoteViews v, Store s, int id, int color) {
        if (s.look().equals("auto") && Build.VERSION.SDK_INT >= 31) v.setColor(id, "setTextColor", color);
        else v.setTextColor(id, Store.look(s.c, s.look()).getColor(color));
    }

    static RemoteViews views(Store s, boolean small) {
        RemoteViews v = new RemoteViews(s.c.getPackageName(), small ? R.layout.widget_small : R.layout.widget);
        v.setOnClickPendingIntent(R.id.card, Events.open(s.c));
        v.setInt(R.id.card, "setLayoutDirection", s.w.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        long ms = System.currentTimeMillis(); Store.Now n = s.now(ms / 1000);
        v.setTextViewText(R.id.city, s.city());
        v.setInt(R.id.card, "setBackgroundResource", s.look().equals("light") ? R.drawable.card_light : s.look().equals("dark") ? R.drawable.card_dark : R.drawable.card);
        paint(v, s, R.id.city, small ? R.color.soft : R.color.text); paint(v, s, R.id.next, small ? R.color.text : R.color.soft); paint(v, s, R.id.watch, R.color.text); paint(v, s, R.id.left, R.color.accent);
        v.setTextViewText(R.id.next, s.w.t(Times.NAMES[n.next]) + " " + s.clock(n.at));
        v.setChronometer(R.id.left, SystemClock.elapsedRealtime() + n.at * 1000 - ms, null, true);
        v.setChronometerCountDown(R.id.left, true);
        v.setViewVisibility(R.id.watch, s.watch() ? View.VISIBLE : View.GONE);
        if (s.watch()) { String f = s.h12() ? "h:mm" : "HH:mm"; v.setString(R.id.watch, "setTimeZone", s.tz().getId()); v.setCharSequence(R.id.watch, "setFormat24Hour", f); v.setCharSequence(R.id.watch, "setFormat12Hour", f); }
        if (!small) for (int i = 0; i < 6; i++) {
            boolean next = !n.tomorrow && i == n.next; int color = next ? R.color.white : n.six[i] * 1000 > ms ? R.color.text : R.color.past;
            v.setInt(ROW[i], "setBackgroundResource", next ? R.drawable.next_small : 0);
            v.setTextViewText(NAME[i], s.w.t(Times.NAMES[i])); paint(v, s, NAME[i], color);
            v.setTextViewText(TIME[i], s.clock(n.six[i])); paint(v, s, TIME[i], color);
        }
        return v;
    }
}
