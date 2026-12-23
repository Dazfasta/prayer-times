package io.github.dazfasta.prayertimes;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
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

    static RemoteViews views(Store s, boolean small) {
        RemoteViews v = new RemoteViews(s.c.getPackageName(), small ? R.layout.widget_small : R.layout.widget);
        v.setOnClickPendingIntent(R.id.card, Events.open(s.c));
        v.setInt(R.id.card, "setLayoutDirection", s.w.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        long ms = System.currentTimeMillis(); Store.Now n = s.now(ms / 1000);
        v.setTextViewText(R.id.city, s.city());
        v.setTextViewText(R.id.next, small ? s.w.t(Times.NAMES[n.next]) + " " + s.clock(n.at) : s.next(n));
        v.setChronometer(R.id.left, SystemClock.elapsedRealtime() + n.at * 1000 - ms, null, true);
        v.setChronometerCountDown(R.id.left, true);
        v.setViewVisibility(R.id.watch, s.watch() ? View.VISIBLE : View.GONE);
        if (s.watch()) { String f = s.h12() ? "h:mm" : "HH:mm"; v.setString(R.id.watch, "setTimeZone", s.tz().getId()); v.setCharSequence(R.id.watch, "setFormat24Hour", f); v.setCharSequence(R.id.watch, "setFormat12Hour", f); }
        if (!small) for (int i = 0; i < 6; i++) {
            boolean next = !n.tomorrow && i == n.next; int color = next || n.six[i] * 1000 > ms ? 0xFFFFFFFF : 0x80FFFFFF;
            v.setInt(ROW[i], "setBackgroundResource", next ? R.drawable.next_small : 0);
            v.setTextViewText(NAME[i], s.w.t(Times.NAMES[i])); v.setTextColor(NAME[i], color);
            v.setTextViewText(TIME[i], s.clock(n.six[i])); v.setTextColor(TIME[i], color);
        }
        return v;
    }
}
