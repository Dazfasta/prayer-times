package io.github.dazfasta.prayertimes;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

public final class MainActivity extends Activity {
    private static final int WHITE = Color.WHITE, SOFT = 0xA8FFFFFF, GREEN = 0xFF7EE2B0;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private Store s; private Store.Now now;
    private TextView left, watch; private ImageView bell; private Switch remind; private Dialog open;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        s = new Store(this);
        if (!s.hasCity()) cities();
    }
    // ---------------------------------------------------------------- a new version
    private static java.lang.ref.WeakReference<MainActivity> me = new java.lang.ref.WeakReference<>(null);
    static MainActivity now() { return me.get(); }
    private boolean asked, waiting; private TextView step;                 // asked: "close" was pressed; waiting: at Android's page for allowing it
    @Override protected void onStart() { super.onStart(); me = new java.lang.ref.WeakReference<>(this); if (waiting) { waiting = false; if (getPackageManager().canRequestPackageInstalls()) fetch(); } else if (!asked && step == null) look(null); }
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
                if (n != null) { if (say != null && open != null) open.dismiss(); if (step == null && s.hasCity() && (say != null || open == null || !open.isShowing())) ready(n); }
                else if (say != null) say.setText(s.w.t(k ? "You have the latest version" : "No answer. Check your internet."));
            });
        }).start();
    }
    private void ready(String name) {
        LinearLayout box = column(); Dialog d = sheet(box);
        LinearLayout r = row(); r.addView(icon(R.drawable.moon, 24), size(40, 48)); TextView t = text(s.w.t("Version {0} is ready", name), 19, WHITE, true); t.setPaddingRelative(dp(10), 0, 0, 0); r.addView(t); box.addView(r);
        step = text("", 15, SOFT, false); step.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); step.setPadding(dp(4), dp(4), dp(4), dp(4)); box.addView(step, new LinearLayout.LayoutParams(-1, dp(40)));
        LinearLayout b = row();
        b.addView(wideButton(s.w.t("Close"), 0x1FFFFFFF, WHITE, v -> d.dismiss()), new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1); p.setMarginStart(dp(12)); b.addView(wideButton(s.w.t("Update"), GREEN, 0xFF0F2A1D, v -> { if (busy) return; if (getPackageManager().canRequestPackageInstalls()) fetch(); else { waiting = true; startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); } }), p);
        box.addView(b); d.setOnDismissListener(x -> { asked = true; step = null; }); d.show();
    }
    private boolean busy;
    private void fetch() {
        if (busy) return;
        busy = true; tell(s.w.t("Downloading… {0} %", 0));
        new Thread(() -> {
            try { Update.install(getApplicationContext(), pc -> runOnUiThread(() -> tell(pc < 100 ? s.w.t("Downloading… {0} %", pc) : s.w.t("Installing…")))); }
            catch (java.io.IOException | RuntimeException e) { runOnUiThread(this::failed); }
        }).start();
    }
    void failed() { busy = false; tell(s.w.t("The update failed. Nothing was changed.")); }
    private void tell(String t) { if (step != null) step.setText(t); }
    private TextView wideButton(String name, int back, int color, View.OnClickListener on) {
        TextView v = text(name, 17, color, true); v.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); v.setGravity(Gravity.CENTER); v.setOnClickListener(on);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(back); g.setCornerRadius(dp(14)); v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null)); return v;
    }

    @Override protected void onResume() { super.onResume(); changed(); }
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
        TextView city = text(s.hasCity() ? s.city() : s.w.t("Choose a city"), 24, WHITE, true); city.setMaxLines(1); city.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout pick = row(); pick.addView(city, new LinearLayout.LayoutParams(0, -2, 0) {{ width = -2; }}); pick.addView(icon(R.drawable.down, 20), size(28, 28));
        pick.setMinimumHeight(dp(48)); pick.setContentDescription(s.w.t("Choose a city")); press(pick, v -> cities());
        boolean wide = wide(); city.setMaxWidth(dp(getResources().getConfiguration().screenWidthDp - 190));
        FrameLayout grow = new FrameLayout(this); grow.addView(pick, new FrameLayout.LayoutParams(-2, -2)); head.addView(grow, new LinearLayout.LayoutParams(0, -2, 1));
        bell = button(R.drawable.bell, "Notification", v -> bell()); head.addView(bell, size(48, 48));
        head.addView(button(R.drawable.dots, "Settings", v -> menu()), size(48, 48));
        page.addView(head);
        paintBell();
        if (s.hasCity()) {
            now = s.now(System.currentTimeMillis() / 1000);
            LinearLayout top = column(); top.setPadding(dp(12), dp(26), dp(12), dp(20));
            top.addView(text(s.w.date(now.date), 16, SOFT, false));
            watch = null;
            if (s.watch()) { watch = big(WHITE); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(76)); p.topMargin = dp(6); top.addView(watch, p); }
            TextView next = text(s.next(now), 18, WHITE, false); next.setPadding(0, dp(s.watch() ? 4 : 18), 0, 0); top.addView(next);
            left = big(GREEN);
            top.addView(left, new LinearLayout.LayoutParams(-1, dp(76)));
            LinearLayout list = page;
            if (wide) {                                         // an unfolded phone, a tablet, or on its side: two halves with the fold between them
                LinearLayout both = row(); list = column(); top.setPaddingRelative(dp(12), 0, dp(20), 0); list.setPaddingRelative(dp(20), 0, 0, 0); both.setBaselineAligned(false);
                both.addView(top, new LinearLayout.LayoutParams(0, -2, 1)); both.addView(list, new LinearLayout.LayoutParams(0, -2, 1)); page.addView(both, new LinearLayout.LayoutParams(-1, 0, 1));
            } else page.addView(top);
            long t = System.currentTimeMillis() / 1000;
            for (int i = 0; i < 6; i++) {
                boolean on = !now.tomorrow && i == now.next, past = now.six[i] <= t; int color = past ? 0x70FFFFFF : WHITE;
                LinearLayout r = row(); r.setMinimumHeight(dp(56)); r.setPadding(dp(16), 0, dp(16), 0);
                r.addView(text(s.w.t(Times.NAMES[i]), 19, color, on), new LinearLayout.LayoutParams(0, -2, 1));
                TextView at = text(s.clock(now.six[i]), 19, color, true); at.setFontFeatureSettings("tnum"); r.addView(at);
                if (on) r.setBackgroundResource(R.drawable.next);
                list.addView(r);
            }
            if (now.near) { TextView x = text(s.w.t("The sun does not rise or set there today, so the times follow the nearest place where it does."), 13, SOFT, false); x.setPadding(dp(16), dp(16), dp(16), 0); list.addView(x); }
        }
        ScrollView all = scroll(page); setContentView(all);
        if (s.hasCity()) tick();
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
    private void paintBell() { bell.setAlpha(s.remind() && (s.start() || !s.before().isEmpty()) ? 1f : 0.45f); }

    // ---------------------------------------------------------------- the bell
    private void bell() {
        LinearLayout box = column(); Dialog d = sheet(box);
        LinearLayout r = row(); r.setMinimumHeight(dp(56));
        ImageView play = button(R.drawable.play, "Listen", v -> { if (allowed(false)) example(); }); play.setBackground(ripple(R.drawable.round)); r.addView(play, size(40, 40));
        TextView name = text(s.w.t("Notification"), 19, WHITE, true); name.setPadding(dp(16), 0, dp(16), 0); r.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        remind = new Switch(this); remind.setChecked(s.remind()); remind.setContentDescription(s.w.t("Notification")); r.addView(remind); box.addView(r);
        View line = new View(this); line.setBackgroundColor(0x20FFFFFF); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1)); lp.setMargins(0, dp(8), 0, dp(6)); box.addView(line, lp);
        LinearLayout val = column(); val.setAlpha(s.remind() ? 1 : 0.45f); box.addView(val);
        remind.setOnCheckedChangeListener((x, on) -> {
            s.set("remind", on); val.animate().alpha(on ? 1 : 0.45f).setDuration(180); told();
            if (on && allowed(true)) example();
        });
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
    private void menu() {
        LinearLayout box = column(); Dialog d = sheet(box);
        String m = s.p.getString("method", "auto");
        box.addView(item(s.w.t("Method"), m.equals("auto") ? s.w.t("Automatic ({0})", s.landMethod().name) : s.method().name, v -> { d.dismiss(); methods(); }));
        box.addView(check(s.w.t("Later Asr (Hanafi)"), s.hanafi(), on -> { s.set("hanafi", on); changed(); }));
        box.addView(check(s.w.t("Show the clock"), s.watch(), on -> { s.set("watch", on); changed(); }));
        box.addView(check(s.w.t("12-hour clock"), s.h12(), on -> { s.set("h12", on); changed(); }));
        box.addView(item(s.w.t("Language"), null, v -> { d.dismiss(); languages(); }));
        AppWidgetManager w = getSystemService(AppWidgetManager.class);
        if (w != null && w.isRequestPinAppWidgetSupported() && s.hasCity()) box.addView(item(s.w.t("Add widget"), null, v -> { d.dismiss(); w.requestPinAppWidget(new ComponentName(this, Widget.class), null, null); }));
        View up = item(s.w.t("Check for updates"), " ", null); up.setOnClickListener(v -> look((TextView) ((LinearLayout) v).getChildAt(1))); box.addView(up);
        box.addView(item(s.w.t("Donate") + "  ♥", s.w.t("The app is free. A gift helps it grow."), v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/dazfasta")))));
        String version = ""; try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { }
        TextView foot = text(s.w.t("Times are calculated. Your mosque may differ by some minutes.") + "\n" + s.w.t("City list: GeoNames (CC BY 4.0)") + "\nPrayer Times " + version, 12, 0x80FFFFFF, false);
        foot.setPadding(dp(4), dp(14), dp(4), 0); box.addView(foot);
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
            TextView t = text(a[1], 17, a[0].equals(mine) ? GREEN : WHITE, a[0].equals(mine)); t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); t.setPadding(dp(8), 0, dp(8), 0);
            press(t, v -> { s.set(key, a[0]); d.dismiss(); changed(); if (key.equals("lang")) rename(); }); box.addView(t, new LinearLayout.LayoutParams(-1, -2));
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
        TextView title = text(s.w.t("Choose a country"), 24, WHITE, true); title.setPadding(dp(8), dp(8), dp(8), dp(12)); box.addView(title);
        EditText find = field(s.w.t("Search city")); find.setSingleLine(); find.setImeOptions(EditorInfo.IME_ACTION_SEARCH); box.addView(find, new LinearLayout.LayoutParams(-1, dp(52)));
        ListView list = new ListView(this); list.setDivider(null); list.setClipToPadding(false); list.setPadding(0, dp(8), 0, dp(24)); box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        List<Object> show = new ArrayList<>(); List<World.Country> all = new ArrayList<>(); World.Country[] in = {null}; String home = home();
        BaseAdapter a = new BaseAdapter() {
            @Override public int getCount() { return show.size(); }
            @Override public Object getItem(int i) { return show.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup g) {
                LinearLayout r = (LinearLayout) old;
                if (r == null) { r = column(); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(54)); r.setPadding(dp(8), dp(4), dp(8), dp(4)); r.addView(text("", 18, WHITE, false)); r.addView(text("", 13, SOFT, false)); }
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
    private RippleDrawable ripple(int shape) { return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape == 0 ? null : getDrawable(shape), getDrawable(shape == 0 ? R.drawable.round : shape)); }
    private void press(View v, View.OnClickListener on) { v.setOnClickListener(on); v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null, getDrawable(R.drawable.field))); }
    private View item(String name, String under, View.OnClickListener on) {
        LinearLayout r = column(); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(54)); r.setPadding(dp(4), dp(4), dp(4), dp(4));
        r.addView(text(name, 17, WHITE, false)); if (under != null) r.addView(text(under, 13, SOFT, false)); press(r, on); return r;
    }
    private View check(String name, boolean on, Set set) {
        CheckBox c = new CheckBox(this); c.setText(name); c.setTextSize(17); c.setTextColor(WHITE); c.setChecked(on); c.setMinHeight(dp(50)); c.setPaddingRelative(dp(12), 0, 0, 0);
        c.setOnCheckedChangeListener((x, v) -> set.to(v)); c.setLayoutParams(new LinearLayout.LayoutParams(-1, -2)); return c;
    }
    private EditText field(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(17); e.setTextColor(WHITE); e.setHintTextColor(0x90FFFFFF); e.setBackgroundResource(R.drawable.field); e.setPadding(dp(16), 0, dp(16), 0); e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); return e;
    }
    private ScrollView scroll(View in) {
        ScrollView v = new ScrollView(this); v.setFillViewport(true); v.setVerticalScrollBarEnabled(false); v.setClipToPadding(false); v.addView(in); side(v);
        v.setOnApplyWindowInsetsListener((x, i) -> { inset(x, i); return i; }); return v;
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
