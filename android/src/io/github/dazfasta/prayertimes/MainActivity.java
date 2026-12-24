package io.github.dazfasta.prayertimes;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

public final class MainActivity extends Activity {
    private int TEXT, SOFT, PAST, ACCENT;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private Store s; private Store.Now now;
    private TextView left, watch; private ImageView bell; private Switch remind; private Dialog open;

    @Override protected void attachBaseContext(Context b) {               // light, dark, or as the phone
        super.attachBaseContext(b); String look = b.getSharedPreferences("settings", MODE_PRIVATE).getString("look", "auto");
        if (look.equals("auto")) return;
        android.content.res.Configuration k = new android.content.res.Configuration(); k.fontScale = 0;
        k.uiMode = look.equals("dark") ? android.content.res.Configuration.UI_MODE_NIGHT_YES : android.content.res.Configuration.UI_MODE_NIGHT_NO; applyOverrideConfiguration(k);
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        TEXT = getColor(R.color.text); SOFT = getColor(R.color.soft); PAST = getColor(R.color.past); ACCENT = getColor(R.color.accent);
        s = new Store(this);
        if (!s.hasCity()) cities();
    }
    // ---------------------------------------------------------------- a new version
    private static java.lang.ref.WeakReference<MainActivity> me = new java.lang.ref.WeakReference<>(null);
    static MainActivity now() { return me.get(); }
    private boolean waiting; private TextView step, button;               // waiting: at Android's page for allowing it
    @Override protected void onStart() { super.onStart(); month = null; me = new java.lang.ref.WeakReference<>(this); }
    @Override protected void onStop() { super.onStop(); if (me.get() == this) me.clear(); }

    /** Every time the app is opened, and from the menu (where it also says that there is nothing new). */
    private void look(TextView say) {
        if (say != null) say.setText(s.w.t("Looking…"));
        new Thread(() -> {
            String name = null; boolean ok = true;
            try { name = Update.look(this); } catch (java.io.IOException e) { ok = false; }
            String n = name; boolean k = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (n != null) { if (say != null && open != null) open.dismiss(); newer = n; draw(); }
                else if (say != null) say.setText(s.w.t(k ? "You have the latest version" : "No answer. Check your internet."));
            });
        }).start();
    }
    /** The line at the top of the page. */
    private void line(LinearLayout page) {
        LinearLayout r = row(); r.setBackgroundResource(R.drawable.field); r.setPaddingRelative(dp(16), dp(6), dp(6), dp(6));
        step = text(busy ? told : s.w.t("Version {0} is ready", newer), 16, TEXT, false); r.addView(step, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(s.w.t("Update"), 16, getColor(R.color.on_accent), true); b.setGravity(Gravity.CENTER); b.setPadding(dp(18), 0, dp(18), 0); b.setMinHeight(dp(44));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(ACCENT); g.setCornerRadius(dp(12)); b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), g, null));
        b.setAlpha(busy ? 0.45f : 1); button = b;
        b.setOnClickListener(v -> { if (busy) return; if (getPackageManager().canRequestPackageInstalls()) fetch(); else { waiting = true; startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); } });
        r.addView(b, new LinearLayout.LayoutParams(-2, dp(44)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(sheetWidth(), -2); p.gravity = Gravity.CENTER_HORIZONTAL; p.topMargin = dp(10); page.addView(r, p);
    }
    private String newer, told = "";
    private boolean busy;
    private void fetch() {
        if (busy) return;
        busy = true; if (button != null) button.setAlpha(0.45f); tell(s.w.t("Downloading… {0} %", 0));
        new Thread(() -> {
            try { Update.install(getApplicationContext(), pc -> runOnUiThread(() -> tell(pc < 100 ? s.w.t("Downloading… {0} %", pc) : s.w.t("Installing…")))); }
            catch (java.io.IOException | RuntimeException e) { runOnUiThread(this::failed); }
        }).start();
    }
    void failed() { busy = false; if (button != null) button.setAlpha(1); tell(s.w.t("The update failed. Nothing was changed.")); }
    private void tell(String t) { told = t; if (step != null) step.setText(t); }

    @Override protected void onResume() {
        super.onResume(); changed(); long t = android.os.SystemClock.elapsedRealtime();
        if (waiting) { waiting = false; if (getPackageManager().canRequestPackageInstalls()) fetch(); }
        else if (newer == null && t - looked > 5000) { looked = t; look(null); moon(); }
    }
    private long looked = -5000;
    @Override protected void onPause() { super.onPause(); clock.removeCallbacks(tick); }

    /** After every change, and each time the app is opened. */
    private void changed() { s = new Store(this); Events.update(s); draw(); }

    private void tick() {                                       // once a second, only while the app is on the screen
        long ms = System.currentTimeMillis(), rest = now.at - ms / 1000;
        if (rest <= 0 || ms / 1000 >= now.midnight) { draw(); return; }
        left.setText(String.format(Locale.ROOT, "%02d:%02d:%02d", rest / 3600, rest / 60 % 60, rest % 60));
        if (watch != null) { java.time.LocalTime t = java.time.Instant.ofEpochMilli(ms).atZone(s.tz()).toLocalTime(); watch.setText(s.w.clock(t.getHour(), t.getMinute(), s.h12())); }
        clock.postDelayed(tick, 1000 - ms % 1000);
    }

    // ---------------------------------------------------------------- the page
    private void draw() {
        clock.removeCallbacks(tick);
        LinearLayout page = column(); page.setPadding(dp(14), dp(12), dp(14), dp(24));
        LinearLayout head = row(); head.setPaddingRelative(dp(12), 0, 0, 0);
        TextView city = text(s.hasCity() ? s.city() : s.w.t("Choose a city"), 24, TEXT, true); city.setMaxLines(1); city.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout pick = row(); pick.addView(city, new LinearLayout.LayoutParams(0, -2, 0) {{ width = -2; }}); pick.addView(icon(R.drawable.down, 20), size(28, 28));
        pick.setMinimumHeight(dp(48)); pick.setContentDescription(s.w.t("Choose a city")); press(pick, v -> cities());
        boolean wide = wide(); city.setMaxWidth(dp(getResources().getConfiguration().screenWidthDp - 190));
        FrameLayout grow = new FrameLayout(this); grow.addView(pick, new FrameLayout.LayoutParams(-2, -2)); head.addView(grow, new LinearLayout.LayoutParams(0, -2, 1));
        bell = button(R.drawable.bell, "Notification", v -> bell()); head.addView(bell, size(48, 48));
        head.addView(button(R.drawable.dots, "Settings", v -> menu()), size(48, 48));
        if (tab < 3) page.addView(head);
        if (newer != null) line(page);
        paintBell();
        if (s.hasCity()) now = s.now(System.currentTimeMillis() / 1000);
        if (tab == 1 && s.hasCity()) calendar(page);
        else if (tab == 2 && s.hasCity()) qibla(page);
        else if (tab == 3) donate(page);
        else if (s.hasCity()) {
            now = s.now(System.currentTimeMillis() / 1000);
            LinearLayout top = column(); top.setPadding(dp(12), dp(26), dp(12), dp(20));
            top.addView(text(s.w.date(now.date), 16, SOFT, false)); String h = s.hijri(now.date); if (!h.isEmpty()) { TextView x = text(h, 14, SOFT, false); x.setPadding(0, dp(2), 0, 0); top.addView(x); }
            watch = null;
            if (s.watch()) { watch = big(TEXT); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(76)); p.topMargin = dp(6); top.addView(watch, p); }
            TextView next = text(s.next(now), 18, TEXT, false); next.setPadding(0, dp(s.watch() ? 4 : 18), 0, 0); top.addView(next);
            left = big(ACCENT);
            top.addView(left, new LinearLayout.LayoutParams(-1, dp(76)));
            sighted(top);
            LinearLayout list = page;
            if (wide) {                                         // an unfolded phone, a tablet, or on its side: two halves with the fold between them
                LinearLayout both = row(); list = column(); top.setPaddingRelative(dp(12), 0, dp(20), 0); list.setPaddingRelative(dp(20), 0, 0, 0); both.setBaselineAligned(false);
                both.addView(top, new LinearLayout.LayoutParams(0, -2, 1)); both.addView(list, new LinearLayout.LayoutParams(0, -2, 1)); page.addView(both, new LinearLayout.LayoutParams(-1, 0, 1));
            } else page.addView(top);
            long t = System.currentTimeMillis() / 1000;
            for (int i = 0; i < 6; i++) {
                boolean on = !now.tomorrow && i == now.next, past = now.six[i] <= t; int color = on ? Color.WHITE : past ? PAST : TEXT;
                LinearLayout r = row(); r.setMinimumHeight(dp(56)); r.setPadding(dp(16), 0, dp(16), 0);
                r.addView(text(s.w.t(Times.NAMES[i]), 19, color, on), new LinearLayout.LayoutParams(0, -2, 1));
                TextView at = text(s.clock(now.six[i]), 19, color, true); at.setFontFeatureSettings("tnum"); r.addView(at);
                r.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.field)), on ? getDrawable(R.drawable.next) : null, getDrawable(R.drawable.next)));
                int which = i; r.setOnClickListener(v -> left(at, now.six[which], which));
                list.addView(r);
            }
            if (now.near) { TextView x = text(s.w.t("The sun does not rise or set there today, so the times follow the nearest place where it does."), 13, SOFT, false); x.setPadding(dp(16), dp(16), dp(16), 0); list.addView(x); }
        }
        LinearLayout all = column(); side(all); ScrollView v = new ScrollView(this); v.setFillViewport(true); v.setVerticalScrollBarEnabled(false); v.addView(page);
        all.addView(v, new LinearLayout.LayoutParams(-1, 0, 1)); all.addView(tabs(), new LinearLayout.LayoutParams(-1, dp(68)));
        all.setOnApplyWindowInsetsListener((x, i) -> { inset(x, i); return i; }); setContentView(all);
        if (s.hasCity() && tab == 0) tick();
    }
    /** The evening the new moon was sighted: what begins tomorrow, and the date. The rest of the year nothing. */
    private void sighted(LinearLayout top) {
        long now = System.currentTimeMillis() / 1000; int what = s.sighted(now); if (what == 0) return;
        LinearLayout r = row(); r.setPaddingRelative(dp(14), dp(10), dp(16), dp(10)); r.setMinimumHeight(dp(56)); r.setBackgroundResource(R.drawable.field); r.addView(icon(R.drawable.moon, 22), size(30, 30));
        LinearLayout n = column(); n.setPaddingRelative(dp(10), 0, 0, 0); r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        n.addView(text(s.w.t(what == 1 ? "Ramadan begins tomorrow" : "It is Eid tomorrow"), 17, TEXT, true)); n.addView(text(s.w.date(s.moonDay(now)), 15, TEXT, false)); n.addView(text(s.w.t("The new moon has been sighted"), 14, SOFT, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(12); top.addView(r, p);
    }
    private void moon() {                                       // opened an evening the moon is looked for: has it been sighted?
        if (s.waiting(System.currentTimeMillis() / 1000)) new Thread(() -> { if (new Store(getApplicationContext()).fetchMoon()) runOnUiThread(this::changed); }).start();
    }
    private boolean wide() { return getResources().getConfiguration().screenWidthDp >= 600; }
    private int sheetWidth() { return wide() ? dp(480) : -1; }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {     // folded, unfolded or turned while open
        super.onConfigurationChanged(c);
        if (open != null && open.isShowing()) open.getWindow().setLayout(sheetWidth(), -2);
        changed();
    }
    private TextView big(int color) {
        TextView v = text("", 60, color, true); v.setFontFeatureSettings("tnum"); v.setMaxLines(1); v.setIncludeFontPadding(false);
        v.setAutoSizeTextTypeUniformWithConfiguration(24, 60, 1, android.util.TypedValue.COMPLEX_UNIT_SP); v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); return v;
    }
    // ---------------------------------------------------------------- the tabs
    private int tab;
    private View tabs() {
        LinearLayout bar = row(); bar.setGravity(Gravity.CENTER); int[] icon = {R.drawable.moon, R.drawable.calendar, R.drawable.compass, R.drawable.heart}; String[] name = {"Prayer Times", "Calendar", "Qibla", "Donate"};
        for (int i = 0; i < 4; i++) {
            int which = i; boolean on = i == tab; LinearLayout t = column(); t.setGravity(Gravity.CENTER);
            ImageView v = icon(icon[i], 22); v.setImageTintList(ColorStateList.valueOf(on ? ACCENT : SOFT)); if (on) v.setBackgroundResource(R.drawable.round); t.addView(v, size(56, 30));
            TextView n = text(s.w.t(name[i]), 12, on ? ACCENT : SOFT, on); n.setMaxLines(1); n.setPadding(0, dp(3), 0, 0); n.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.addView(n);
            t.setOnClickListener(x -> { if (tab != which) { tab = which; month = null; draw(); } }); t.setSelected(on); t.setContentDescription(s.w.t(name[i])); bar.addView(t, new LinearLayout.LayoutParams(wide() ? dp(140) : 0, -1, wide() ? 0 : 1));
        }
        return bar;
    }
    @Override public void onBackPressed() { if (tab != 0) { tab = 0; draw(); } else super.onBackPressed(); }
    // ---------------------------------------------------------------- the Muslim calendar
    private int[] month; private View sheet; private float x0, y0;      // {year, month}, or null for the one it is now
    private void calendar(LinearLayout page) {
        LocalDate today = s.today(System.currentTimeMillis() / 1000); Hijri h = s.hijri(); int[] t = h.of(today); int y = month == null ? t[2] : month[0], m = month == null ? t[1] : month[1];
        LocalDate from = h.begin(y, m), to = m == 12 ? h.begin(y + 1, 1) : h.begin(y, m + 1); Locale l = new Locale(s.w.code);
        LinearLayout box = column(); LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(sheetWidth(), -2); bp.gravity = Gravity.CENTER_HORIZONTAL; bp.topMargin = dp(18); page.addView(box, bp); sheet = box;
        LinearLayout top = row(), names = column(); ImageView back = button(R.drawable.down, "Back", v -> turn(-1)), on = button(R.drawable.down, "Show more", v -> turn(1)); back.setRotation(s.w.rtl ? -90 : 90); on.setRotation(s.w.rtl ? 90 : -90);
        String name = s.month(y, m), a = from.format(java.time.format.DateTimeFormatter.ofPattern("LLLL", l)), b = to.minusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("LLLL", l));
        TextView big = text(name.substring(0, 1).toUpperCase(l) + name.substring(1), 24, TEXT, true), small = text((a.equals(b) ? a : a + (from.getYear() == to.minusDays(1).getYear() ? "" : " " + from.getYear()) + " – " + b) + " " + to.minusDays(1).getYear(), 15, SOFT, false);
        for (TextView v : new TextView[]{big, small}) { v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); names.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
        press(names, v -> { if (month != null) { month = null; draw(); } });
        top.addView(back, size(48, 48)); top.addView(names, new LinearLayout.LayoutParams(0, -2, 1)); top.addView(on, size(48, 48)); box.addView(top);
        java.time.DayOfWeek first = java.time.temporal.WeekFields.of(new Locale(s.w.code, s.p.getString("country", ""))).getFirstDayOfWeek();
        LinearLayout week = row(); week.setPadding(0, dp(18), 0, dp(4)); box.addView(week);
        for (int i = 0; i < 7; i++) { TextView v = cell(first.plus(i).getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, l), 13, SOFT, false); v.setMaxLines(1); week.addView(v, new LinearLayout.LayoutParams(0, -2, 1)); }
        LocalDate d = from.with(java.time.temporal.TemporalAdjusters.previousOrSame(first));
        while (d.isBefore(to)) {
            week = row(); box.addView(week);
            for (int i = 0; i < 7; i++, d = d.plusDays(1)) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(54), 1); p.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (d.isBefore(from) || !d.isBefore(to)) { week.addView(new View(this), p); continue; }
                boolean now = d.equals(today), feast = false; for (int[] f : Hijri.FEASTS) feast |= f[0] == m && d.equals(from.plusDays(f[1] - 1)); String big1 = "" + Math.min(30, d.toEpochDay() - from.toEpochDay() + 1), under = d.getDayOfMonth() == 1 ? "1 " + d.format(java.time.format.DateTimeFormatter.ofPattern("LLL", l)) : "" + d.getDayOfMonth();
                android.text.SpannableString x = new android.text.SpannableString(big1 + "\n" + under); int n = big1.length();
                x.setSpan(new android.text.style.RelativeSizeSpan(0.62f), n, x.length(), 0); x.setSpan(new android.text.style.ForegroundColorSpan(now ? Color.WHITE : SOFT), n, x.length(), 0); x.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), n, x.length(), 0);
                TextView v = cell("", 18, now ? Color.WHITE : feast ? ACCENT : TEXT, now || feast); v.setText(x); v.setContentDescription(big1 + " " + name + ", " + s.w.date(d)); LocalDate that = d; String its = big1 + " " + name; press(v, w -> times(that, its)); if (now || feast) v.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.round)), getDrawable(now ? R.drawable.next : R.drawable.field), null)); week.addView(v, p);
            }
        }
        View gap = new View(this); gap.setBackgroundColor(getColor(R.color.field)); LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(1)); gp.setMargins(dp(8), dp(14), dp(8), dp(6)); box.addView(gap, gp);
        for (int i = 0; i < Hijri.FEASTS.length; i++) {         // the year's special days: a press turns to the month
            int fm = Hijri.FEASTS[i][0]; LocalDate f = h.begin(y, fm).plusDays(Hijri.FEASTS[i][1] - 1); boolean here = fm == m;
            LinearLayout r = row(); r.setMinimumHeight(dp(44)); r.setPadding(dp(12), 0, dp(12), 0); r.addView(text(s.w.t(Hijri.FEAST[i]), 16, here ? ACCENT : TEXT, here), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(text(f.format(java.time.format.DateTimeFormatter.ofPattern("d MMM y", l)), 15, SOFT, false)); press(r, v -> { month = new int[]{y, fm}; draw(); }); box.addView(r);
        }
        TextView note = text(s.w.t("The dates are worked out. The moon decides, so a month can differ by a day."), 13, SOFT, false); note.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); note.setPadding(dp(16), dp(14), dp(16), 0); box.addView(note);
    }
    private void times(LocalDate d, String hijri) {                           // a day in the calendar: its prayer times
        LinearLayout box = column(); Dialog k = sheet(box); TextView a = text(s.w.date(d) + " " + d.getYear(), 20, TEXT, true), b = text(hijri, 15, SOFT, false); a.setPadding(dp(8), 0, dp(8), 0); b.setPadding(dp(8), dp(2), dp(8), dp(10)); box.addView(a); box.addView(b);
        long[] six = s.day(d).t;
        for (int i = 0; i < 6; i++) {
            LinearLayout r = row(); r.setMinimumHeight(dp(44)); r.setPadding(dp(8), 0, dp(8), 0); r.addView(text(s.w.t(Times.NAMES[i]), 18, i == 1 ? SOFT : TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView at = text(s.clock(six[i]), 18, i == 1 ? SOFT : TEXT, true); at.setFontFeatureSettings("tnum"); r.addView(at); box.addView(r);
        }
        k.show();
    }
    private TextView cell(String t, int sp, int color, boolean bold) { TextView v = text(t, sp, color, bold); v.setGravity(Gravity.CENTER); v.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); return v; }
    private void turn(int by) {
        int[] t = month != null ? month : new int[]{s.hijri().of(s.today(System.currentTimeMillis() / 1000))[2], s.hijri().of(s.today(System.currentTimeMillis() / 1000))[1]};
        int n = t[0] * 12 + t[1] - 1 + by, y = n / 12, m = n % 12 + 1;
        try { s.hijri().begin(y, m); s.hijri().begin(y + 1, 1); } catch (RuntimeException e) { return; }      // the end of the calendar
        month = new int[]{y, m}; draw(); sheet.setAlpha(0); sheet.setTranslationX((by > 0) == s.w.rtl ? -dp(40) : dp(40)); sheet.animate().alpha(1).translationX(0).setDuration(180).start();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {           // a swipe turns the page of the calendar
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getX(); y0 = e.getY(); }
        if (e.getActionMasked() == MotionEvent.ACTION_UP && tab == 1 && s.hasCity()) {
            float dx = e.getX() - x0, dy = e.getY() - y0;
            if (Math.abs(dx) > dp(56) && Math.abs(dx) > 2 * Math.abs(dy)) { MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle(); turn((dx < 0) != s.w.rtl ? 1 : -1); return true; }
        }
        return super.dispatchTouchEvent(e);
    }
    private void qibla(LinearLayout page) {
        LinearLayout box = column(); box.setGravity(Gravity.CENTER); page.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        Compass c = new Compass(this, Double.parseDouble(s.p.getString("lat", "0")), Double.parseDouble(s.p.getString("lon", "0"))); c.setKeepScreenOn(true);
        TextView q = text(s.w.t("Qibla") + "  " + Math.round(s.qibla()) + "°", 26, TEXT, true); q.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); box.addView(q);
        android.content.res.Configuration k = getResources().getConfiguration(); int w = Math.max(200, Math.min(Math.min(k.screenWidthDp - 60, k.screenHeightDp - 330), 420));
        LinearLayout.LayoutParams p = size(w, w); p.topMargin = dp(18); p.bottomMargin = dp(18); box.addView(c, p);
        TextView t = text(c.sensor == null ? "" : s.w.t("Hold the phone flat. If it points wrong, move it in an 8."), 14, SOFT, false); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setPadding(dp(20), 0, dp(20), 0); box.addView(t);
    }
    private void donate(LinearLayout page) {
        LinearLayout box = column(); box.setGravity(Gravity.CENTER); page.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        ImageView h = icon(R.drawable.heart, 24); h.setScaleType(ImageView.ScaleType.FIT_CENTER); h.setImageTintList(ColorStateList.valueOf(ACCENT)); box.addView(h, size(64, 64));
        TextView t = text(s.w.t("The app is free. A gift helps it grow."), 18, TEXT, false); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setPadding(dp(24), dp(18), dp(24), dp(26)); box.addView(t);
        TextView b = text(s.w.t("Donate"), 18, getColor(R.color.on_accent), true); b.setGravity(Gravity.CENTER); b.setPadding(dp(44), 0, dp(44), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(ACCENT); g.setCornerRadius(dp(16)); b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), g, null));
        b.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/dazfasta")))); box.addView(b, new LinearLayout.LayoutParams(-2, dp(54)));
    }
    /** A press on a prayer: how long until it, for half a second, and softly back to its time. */
    private void left(TextView v, long when, int i) {
        if (v.getTag() != null) return;
        long t = System.currentTimeMillis() / 1000, at = when > t ? when : s.day(now.date.plusDays(1)).t[i], rest = at - t; int color = v.getCurrentTextColor(); String time = v.getText().toString();
        v.setTag(time);
        slide(v, String.format(Locale.ROOT, "%02d:%02d:%02d", rest / 3600, rest / 60 % 60, rest % 60), color == Color.WHITE ? color : ACCENT, 0, () -> slide(v, time, color, 500, () -> v.setTag(null)));
    }
    private void slide(TextView v, String text, int color, int wait, Runnable then) {
        v.animate().setStartDelay(wait).setDuration(170).alpha(0).translationY(-dp(9)).withEndAction(() -> {
            v.setText(text); v.setTextColor(color); v.setTranslationY(dp(9));
            v.animate().setStartDelay(0).setDuration(220).alpha(1).translationY(0).withEndAction(then).start();
        }).start();
    }
    private void paintBell() { bell.setAlpha(!s.tells(System.currentTimeMillis() / 1000).isEmpty() ? 1f : 0.45f); }

    // ---------------------------------------------------------------- the bell
    private void bell() {
        LinearLayout box = column(); Dialog d = sheet(box);
        LinearLayout r = row(); r.setMinimumHeight(dp(56));
        ImageView play = button(R.drawable.play, "Listen", v -> { if (allowed(false)) example(); }); play.setBackground(ripple(R.drawable.round)); r.addView(play, size(40, 40));
        TextView name = text(s.w.t("Notification"), 19, TEXT, true); name.setPadding(dp(16), 0, dp(16), 0); r.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        remind = new Switch(this); remind.setChecked(s.remind()); remind.setContentDescription(s.w.t("Notification")); r.addView(remind); box.addView(r);
        View line = new View(this); line.setBackgroundColor(getColor(R.color.field)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1)); lp.setMargins(0, dp(8), 0, dp(6)); box.addView(line, lp);
        LinearLayout val = column(); val.setAlpha(s.remind() ? 1 : 0.45f); box.addView(val);
        remind.setOnCheckedChangeListener((x, on) -> {
            s.set("remind", on); val.animate().alpha(on ? 1 : 0.45f).setDuration(180); told();
            if (on && allowed(true)) example();
        });
        LinearLayout five = row(); LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, dp(40)); fp.setMargins(0, dp(6), 0, dp(6)); val.addView(five, fp);       // which prayers
        for (int i : new int[]{0, 2, 3, 4, 5}) {
            TextView t = text(s.w.t(Times.NAMES[i]), 14, TEXT, true); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); t.setMaxLines(1); t.setPadding(dp(4), 0, dp(4), 0); t.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            chip(t, s.tells(i)); t.setOnClickListener(v -> { s.tells(i, !s.tells(i)); chip(t, s.tells(i)); told(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(dp(2), 0, dp(2), 0); five.addView(t, p);
        }
        val.addView(check(s.w.t("When it begins"), s.start(), on -> { s.set("start", on); told(); }));
        TreeSet<Integer> all = s.before(); for (int m : new int[]{5, 10, 15, 30}) all.add(m);
        for (int m : all) val.addView(check(s.w.t("{0} minutes before", m), s.before().contains(m), on -> { TreeSet<Integer> x = s.before(); if (on) x.add(m); else x.remove(m); before(x); }));
        EditText own = field(s.w.t("Your own time")); own.setInputType(InputType.TYPE_CLASS_NUMBER); own.setImeOptions(EditorInfo.IME_ACTION_DONE);
        own.setOnEditorActionListener((v, a, e) -> {
            int m = 0; try { m = Integer.parseInt(own.getText().toString()); } catch (NumberFormatException x) { }
            if (m > 0 && m <= 180) { TreeSet<Integer> x = s.before(); x.add(m); before(x); d.dismiss(); bell(); }
            return true;
        });
        LinearLayout.LayoutParams o = new LinearLayout.LayoutParams(-1, dp(52)); o.topMargin = dp(8); val.addView(own, o);
        d.setOnDismissListener(x -> remind = null);
        d.show();
    }
    private void chip(TextView t, boolean on) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setCornerRadius(dp(12)); g.setColor(on ? ACCENT : getColor(R.color.field));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.round)), g, null)); t.setTextColor(on ? getColor(R.color.on_accent) : SOFT); t.setSelected(on);
    }
    private void before(TreeSet<Integer> x) { StringBuilder b = new StringBuilder(); for (int m : x) b.append(b.length() > 0 ? " " : "").append(m); s.set("before", b.toString()); told(); }
    private void told() { Events.update(s); paintBell(); }
    private void example() {
        TreeSet<Integer> b = s.before(); Store.Tell t = new Store.Tell(); Store.Now n = s.hasCity() ? s.now(System.currentTimeMillis() / 1000) : null;
        if (n == null) return;
        t.prayer = n.next == 1 ? 2 : n.next; t.at = n.next == 1 ? n.six[2] : n.at; t.before = s.start() || b.isEmpty() ? 0 : b.first();
        Events.show(s, t);
    }
    private boolean allowed(boolean ask) {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return true;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        return false;
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) { example(); return; }
        if (remind != null) remind.setChecked(false); else s.set("remind", false);
        if (r.length > 0 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))       // Android will not ask again: show its own page
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    // ---------------------------------------------------------------- the menu
    private static final String[] LOOKS = {"Follow the system", "Light", "Dark"};
    private void menu() {
        LinearLayout box = column(); Dialog d = sheet(box);
        String m = s.p.getString("method", "auto");
        box.addView(item(s.w.t("Method"), m.equals("auto") ? s.w.t("Automatic ({0})", s.landMethod().name) : s.method().name, v -> { d.dismiss(); methods(); }));
        LocalDate today = LocalDate.now(s.tz()); box.addView(item(s.w.t("Hijri date"), s.hijri(today), v -> { d.dismiss(); hijri(today); }));
        box.addView(check(s.w.t("Later Asr (Hanafi)"), s.hanafi(), on -> { s.set("hanafi", on); changed(); }));
        box.addView(check(s.w.t("Show the clock"), s.watch(), on -> { s.set("watch", on); changed(); }));
        box.addView(check(s.w.t("12-hour clock"), s.h12(), on -> { s.set("h12", on); changed(); }));
        box.addView(item(s.w.t("Appearance"), s.w.t(LOOKS[s.look().equals("light") ? 1 : s.look().equals("dark") ? 2 : 0]), v -> { d.dismiss();
            List<String[]> l = new ArrayList<>(); String[] id = {"auto", "light", "dark"}; for (int i = 0; i < 3; i++) l.add(new String[]{id[i], s.w.t(LOOKS[i])}); choose("look", l); }));
        box.addView(item(s.w.t("Language"), null, v -> { d.dismiss(); languages(); }));
        View up = item(s.w.t("Check for updates"), " ", null); up.setOnClickListener(v -> look((TextView) ((LinearLayout) v).getChildAt(1))); box.addView(up);
        String version = ""; try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { }
        TextView foot = text(s.w.t("Times are calculated. Your mosque may differ by some minutes.") + "\n" + s.w.t("City list: GeoNames (CC BY 4.0)") + "\nPrayer Times " + version, 12, SOFT, false);
        foot.setPadding(dp(4), dp(14), dp(4), 0); box.addView(foot);
        d.show();
    }
    private void hijri(LocalDate today) {                       // the month can begin a day earlier or later where you live
        LinearLayout box = column(); Dialog d = sheet(box);
        for (int i = -1; i <= 1; i++) {
            int days = i; TextView t = text(s.hijri(today.plusDays(i)), 17, i == 0 ? ACCENT : TEXT, i == 0); t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); t.setPadding(dp(8), 0, dp(8), 0);
            press(t, v -> { Hijri h = s.hijri(); h.shift(days); s.hijri(h); d.dismiss(); changed(); }); box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        d.show();
    }
    private void methods() {
        List<String[]> l = new ArrayList<>(); l.add(new String[]{"auto", s.w.t("Automatic ({0})", s.landMethod().name)});
        for (Times.Method m : Times.METHODS) l.add(new String[]{m.id, m.name});
        choose("method", l);
    }
    private void languages() {
        List<String[]> l = new ArrayList<>(); l.add(new String[]{"auto", s.w.t("Automatic")}); l.addAll(World.languages(s.files));
        choose("lang", l);
    }
    private void choose(String key, List<String[]> all) {
        LinearLayout box = column(); Dialog d = sheet(box); String mine = s.p.getString(key, "auto");
        for (String[] a : all) {
            TextView t = text(a[1], 17, a[0].equals(mine) ? ACCENT : TEXT, a[0].equals(mine)); t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); t.setPadding(dp(8), 0, dp(8), 0);
            press(t, v -> { s.set(key, a[0]); d.dismiss(); if (key.equals("look")) { recreate(); return; } changed(); if (key.equals("lang")) rename(); }); box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        d.show();
    }
    private void rename() {                                     // the city's name follows the language
        if (!s.hasCity()) return;
        Store t = s; String lat = s.p.getString("lat", ""), lon = s.p.getString("lon", ""), land = s.p.getString("country", "");
        new Thread(() -> {
            for (World.Country c : World.countries(t.files, t.w)) if (c.code.equals(land)) for (World.City x : c.cities)
                if (x.lat.equals(lat) && x.lon.equals(lon)) { runOnUiThread(() -> { t.set("name", x.name); changed(); }); return; }
        }).start();
    }

    // ---------------------------------------------------------------- the cities
    private void cities() {
        Dialog d = new Dialog(this, R.style.Full); Window win = d.getWindow();
        LinearLayout box = column(); box.setPadding(dp(16), dp(12), dp(16), 0); side(box);
        TextView title = text(s.w.t("Choose a country"), 24, TEXT, true); title.setPadding(dp(8), dp(8), dp(8), dp(12)); box.addView(title);
        EditText find = field(s.w.t("Search city")); find.setSingleLine(); find.setImeOptions(EditorInfo.IME_ACTION_SEARCH); box.addView(find, new LinearLayout.LayoutParams(-1, dp(52)));
        ListView list = new ListView(this); list.setDivider(null); list.setClipToPadding(false); list.setPadding(0, dp(8), 0, dp(24)); box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        List<Object> show = new ArrayList<>(); List<World.Country> all = new ArrayList<>(); World.Country[] in = {null}; String home = home();
        BaseAdapter a = new BaseAdapter() {
            @Override public int getCount() { return show.size(); }
            @Override public Object getItem(int i) { return show.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup g) {
                LinearLayout r = (LinearLayout) old;
                if (r == null) { r = column(); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(54)); r.setPadding(dp(8), dp(4), dp(8), dp(4)); r.addView(text("", 18, TEXT, false)); r.addView(text("", 13, SOFT, false)); }
                Object o = show.get(i); World.City x = o instanceof World.City ? (World.City) o : null;
                ((TextView) r.getChildAt(0)).setText(x != null ? x.name : o instanceof World.Country ? ((World.Country) o).name : (String) o);
                String under = x != null && in[0] == null ? x.land.name : i == 0 && o instanceof World.Country && ((World.Country) o).code.equals(home) ? s.w.t("Near you") : o instanceof String ? s.w.t("Try another spelling, or a larger town nearby.") : "";
                ((TextView) r.getChildAt(1)).setText(under); r.getChildAt(1).setVisibility(under.isEmpty() ? View.GONE : View.VISIBLE);
                return r;
            }
        };
        list.setAdapter(a);
        Runnable fill = () -> {
            show.clear(); String q = find.getText().toString().trim();
            title.setText(in[0] == null ? s.w.t("Choose a country") : in[0].name);
            if (!q.isEmpty()) {
                if (in[0] == null) for (World.Country c : all) if (World.plain(c.name).startsWith(World.plain(q)) || World.plain(c.en).startsWith(World.plain(q))) show.add(c);
                show.addAll(World.search(all, in[0], q));
                if (show.isEmpty() && !all.isEmpty()) show.add(s.w.t("Nothing found"));
            } else if (in[0] != null) show.addAll(World.sorted(in[0], s.w.code));
            else { for (World.Country c : all) if (c.code.equals(home)) show.add(c); for (World.Country c : all) if (!c.code.equals(home)) show.add(c); }
            a.notifyDataSetChanged(); list.setSelection(0);
        };
        find.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int i, int j, int k) { }
            @Override public void onTextChanged(CharSequence c, int i, int j, int k) { }
            @Override public void afterTextChanged(Editable e) { fill.run(); }
        });
        list.setOnItemClickListener((l, v, i, id) -> {
            Object o = show.get(i);
            if (o instanceof World.Country) { in[0] = (World.Country) o; if (find.length() > 0) find.setText(""); else fill.run(); }
            else if (o instanceof World.City) { s.city((World.City) o); d.dismiss(); changed(); }
        });
        d.setOnKeyListener((x, key, e) -> {                     // back: first to the countries
            if (key != android.view.KeyEvent.KEYCODE_BACK || in[0] == null) return false;
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) { in[0] = null; if (find.length() > 0) find.setText(""); else fill.run(); }
            return true;
        });
        d.setContentView(box); win.setLayout(-1, -1); win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        edges(win, box); d.show();
        Store t = s;
        new Thread(() -> { List<World.Country> c = World.countries(t.files, t.w); runOnUiThread(() -> { all.addAll(c); fill.run(); }); }).start();
    }
    private String home() {                                     // the country of the network or of the phone's language; no location needed
        String c = ""; TelephonyManager t = getSystemService(TelephonyManager.class);
        try { if (t != null) c = t.getNetworkCountryIso(); } catch (RuntimeException e) { }
        if (c == null || c.isEmpty()) c = getResources().getConfiguration().getLocales().get(0).getCountry();
        return c.toUpperCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- pieces
    private interface Set { void to(boolean on); }
    private int dp(int x) { return Math.round(x * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams size(int w, int h) { return new LinearLayout.LayoutParams(dp(w), dp(h)); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void side(View v) { v.setLayoutDirection(s.w.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR); }
    private TextView text(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(color); if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD); v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); return v;
    }
    private ImageView icon(int id, int s) { ImageView v = new ImageView(this); v.setImageResource(id); v.setScaleType(ImageView.ScaleType.CENTER); return v; }
    private ImageView button(int id, String name, View.OnClickListener on) { ImageView v = icon(id, 24); v.setContentDescription(s.w.t(name)); press(v, on); v.setBackground(ripple(0)); return v; }
    private RippleDrawable ripple(int shape) { return new RippleDrawable(ColorStateList.valueOf(getColor(R.color.round)), shape == 0 ? null : getDrawable(shape), getDrawable(shape == 0 ? R.drawable.round : shape)); }
    private void press(View v, View.OnClickListener on) { v.setOnClickListener(on); v.setBackground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.field)), null, getDrawable(R.drawable.field))); }
    private View item(String name, String under, View.OnClickListener on) {
        LinearLayout r = column(); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(54)); r.setPadding(dp(4), dp(4), dp(4), dp(4));
        r.addView(text(name, 17, TEXT, false)); if (under != null) r.addView(text(under, 13, SOFT, false)); press(r, on); return r;
    }
    private View check(String name, boolean on, Set set) {
        CheckBox c = new CheckBox(this); c.setText(name); c.setTextSize(17); c.setTextColor(TEXT); c.setChecked(on); c.setMinHeight(dp(50)); c.setPaddingRelative(dp(12), 0, 0, 0);
        c.setOnCheckedChangeListener((x, v) -> set.to(v)); c.setLayoutParams(new LinearLayout.LayoutParams(-1, -2)); return c;
    }
    private EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(17); e.setTextColor(TEXT); e.setHintTextColor(SOFT); e.setBackgroundResource(R.drawable.field); e.setPadding(dp(16), 0, dp(16), 0); e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); return e;
    }
    private Dialog sheet(LinearLayout box) {
        Dialog d = new Dialog(this, R.style.Sheet); box.setPadding(dp(22), dp(16), dp(22), dp(20));
        ScrollView v = new ScrollView(this); v.setVerticalScrollBarEnabled(false); v.addView(box); side(v);
        WindowInsets page = getWindow().getDecorView().getRootWindowInsets();
        if (Build.VERSION.SDK_INT >= 30 && page != null) box.setPadding(dp(22), dp(16), dp(22), dp(16) + page.getInsets(WindowInsets.Type.navigationBars()).bottom);
        d.setContentView(v); Window w = d.getWindow(); w.setGravity(Gravity.BOTTOM); w.setLayout(sheetWidth(), -2); open = d;
        if (Build.VERSION.SDK_INT >= 30) { w.setDecorFitsSystemWindows(false); WindowManager.LayoutParams a = w.getAttributes(); a.setFitInsetsTypes(WindowInsets.Type.ime()); w.setAttributes(a); }       // down to the edge
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        return d;
    }
    private void edges(Window w, View box) {
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false); else return;
        int l = box.getPaddingLeft(), t = box.getPaddingTop(), r = box.getPaddingRight();
        box.setOnApplyWindowInsetsListener((x, i) -> { android.graphics.Insets b = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); x.setPadding(l + b.left, t + b.top, r + b.right, b.bottom); return i; });
    }
    private static void inset(View v, WindowInsets i) {
        if (Build.VERSION.SDK_INT >= 30) { android.graphics.Insets b = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); v.setPadding(b.left, b.top, b.right, b.bottom); }
        else v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
    }
}
