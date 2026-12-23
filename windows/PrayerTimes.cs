// Prayer Times for Windows: a small widget on the desktop. Times are worked out on the computer (Times.cs).
// Built with csc.exe, which comes with Windows (.NET Framework 4.8, C# 5).
using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Documents;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Threading;
using Microsoft.Win32;

[assembly: AssemblyTitle("Prayer Times")]
[assembly: AssemblyProduct("Prayer Times")]
[assembly: AssemblyDescription("Prayer times for cities all over the world")]
[assembly: AssemblyVersion("0.2.4.0")]
[assembly: AssemblyFileVersion("0.2.4.0")]

static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        if (args.Length == 3 && args[0] == "--check") { Check(args[1], args[2]); return; }
        bool first;
        using (var mutex = new Mutex(true, "Local\\PrayerTimesWidget", out first))
        {
            if (!first && args.Contains("--wait"))              // just updated: the old copy is closing
            {
                try { first = mutex.WaitOne(20000); } catch (AbandonedMutexException) { first = true; }
            }
            if (!first) return;
            var app = new Application { ShutdownMode = ShutdownMode.OnMainWindowClose };
            app.Run(new Widget(args));
            GC.KeepAlive(mutex);
        }
    }

    // compares with tests/reference.txt, made by tools/check.py
    static void Check(string file, string result)
    {
        int n = 0, wrong = 0; var log = new StringBuilder();
        foreach (var line in File.ReadAllLines(file))
        {
            var p = line.Trim().Split(' ');
            if (p.Length != 13) continue;
            var c = CultureInfo.InvariantCulture;
            var d = Times.Day(DateTime.ParseExact(p[3], "yyyy-MM-dd", c), double.Parse(p[0], c), double.Parse(p[1], c), World.Zone(p[2]), Times.Find(p[4]), p[5] == "1");
            var got = string.Join(" ", d.T.Select(t => (t / 60).ToString(c))) + (d.Near ? " 1" : " 0");
            n++;
            if (got != string.Join(" ", p.Skip(6))) { wrong++; if (wrong < 9) log.AppendLine(line + " -> " + got); }
        }
        var all = World.Load();
        foreach (var l in L.Languages.ToList())                  // every language: all words there, all names readable
        {
            L.Use(l.Item1);
            if (L.T("Donate") == "Donate" && L.Code != "en" || World.Load().Sum(x => x.Cities.Count(y => y.Label != "")) != all.Sum(x => x.Cities.Count)) { wrong++; log.AppendLine("language " + l.Item1); }
            L.Date(DateTime.Now);
        }
        File.WriteAllText(result, n + " checked, " + wrong + " wrong, " + all.Count + " countries, " + all.Sum(x => x.Cities.Count) + " cities\r\n" + log);
    }
}

// Settings: one small text file each in %APPDATA%\PrayerTimes.
static class Store
{
    static readonly string Folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PrayerTimes");
    public static string Get(string name)
    {
        try { return File.ReadAllText(Path.Combine(Folder, name + ".ini"), Encoding.UTF8).Trim(); }
        catch (Exception) { return ""; }
    }
    public static void Set(string name, string text)
    {
        try { Directory.CreateDirectory(Folder); File.WriteAllText(Path.Combine(Folder, name + ".ini"), text, Encoding.UTF8); }
        catch (Exception) { }
    }
}

// The words come from data/lang.txt: a line that begins with @ for each language, then its words in the same order as in English.
static class L
{
    static readonly List<string[]> all = World.Text("lang.txt").Replace("\r", "").Substring(1).Split(new[] { "\n@" }, StringSplitOptions.None).Select(b => b.TrimEnd('\n').Split('\n')).ToList();
    static readonly Dictionary<string, string> words = new Dictionary<string, string>();
    static string[] head = all[0][0].Split('|');
    public static string Code { get { return head[0]; } }
    public static bool Rtl { get { return head[2] == "rtl"; } }
    public static FlowDirection Way { get { return Rtl ? FlowDirection.RightToLeft : FlowDirection.LeftToRight; } }
    public static IEnumerable<Tuple<string, string>> Languages { get { return all.Select(b => { var h = b[0].Split('|'); return Tuple.Create(h[0], h[1]); }); } }

    public static void Use(string code)
    {
        if (code == "")
        {
            code = CultureInfo.CurrentUICulture.TwoLetterISOLanguageName;
            if (code == "hr") code = "bs";
        }
        var b = all.FirstOrDefault(x => x[0].StartsWith(code + "|", StringComparison.Ordinal)) ?? all[0];
        head = b[0].Split('|');
        words.Clear();
        for (int n = 1; n < b.Length; n++) words[all[0][n]] = b[n];
    }
    public static string T(string s) { string t; return words.TryGetValue(s, out t) ? t : s; }

    public static string Date(DateTime d)
    {
        return string.Format(CultureInfo.InvariantCulture, head[5], head[6].Split(',')[((int)d.DayOfWeek + 6) % 7], d.Day, head[7].Split(',')[d.Month - 1]);
    }
    public static string Clock(DateTime d, bool h12)
    {
        if (!h12) return d.ToString("HH:mm", CultureInfo.InvariantCulture);
        var t = (d.Hour + 11) % 12 + 1 + ":" + d.Minute.ToString("00", CultureInfo.InvariantCulture);
        var half = head[d.Hour < 12 ? 3 : 4];
        return Code == "zh" ? half + t : t + " " + half;
    }
    // names that are only known in Latin letters come last in other alphabets
    public static List<T1> Sort<T1>(IEnumerable<T1> list, Func<T1, string> name)
    {
        StringComparer c;
        try { c = StringComparer.Create(new CultureInfo(Code), true); } catch (ArgumentException) { c = StringComparer.InvariantCultureIgnoreCase; }
        bool other = "ar fa ur ru hi bn zh".Split(' ').Contains(Code);
        return list.OrderBy(x => other && name(x)[0] < 0x370 ? 1 : 0).ThenBy(name, c).ToList();
    }
}

// Looks for a new version on GitHub by itself, and swaps the exe when asked to.
static class Updater
{
    const string Repo = "Dazfasta/prayer-times";
    static string Api = "https://api.github.com", Site = "https://github.com";
    public static string New;
    static DateTime asked = DateTime.MinValue;
    public static string Mine { get { var v = Assembly.GetExecutingAssembly().GetName().Version; return v.Major + "." + v.Minor + "." + v.Build; } }

    static WebClient Web()
    {
#if TEST
        Api = Site = Environment.GetEnvironmentVariable("PT_FROM") ?? Api;
#endif
        ServicePointManager.SecurityProtocol |= SecurityProtocolType.Tls12;
        var w = new WebClient();
        w.Headers[HttpRequestHeader.UserAgent] = "PrayerTimes/" + Mine;
        return w;
    }

    public static bool Due { get { return Math.Abs((DateTime.Now - asked).TotalHours) >= 6; } }

    // answer(did GitHub answer) comes on the window's own thread; New is set if there is something newer
    public static void Look(Dispatcher ui, Action<bool> answer)
    {
        asked = DateTime.Now;
        ThreadPool.QueueUserWorkItem(delegate
        {
            string v = null;
            try
            {
                using (var w = Web())
                {
                    var t = w.DownloadString(Api + "/repos/" + Repo + "/releases/latest");
                    var m = System.Text.RegularExpressions.Regex.Match(t, "\"tag_name\"\\s*:\\s*\"v?([0-9.]+)\"");
                    if (m.Success) v = m.Groups[1].Value;
                }
            }
            catch (Exception) { }
            Version a, b;
            if (v != null && Version.TryParse(v, out a) && Version.TryParse(Mine, out b) && a > b) New = v;
            ui.BeginInvoke(new Action(delegate { answer(v != null); }));
        });
    }

    public static void Install(Dispatcher ui, Action<int> step, Action<bool> done)
    {
        var v = New;
        ThreadPool.QueueUserWorkItem(delegate
        {
            string me = Assembly.GetExecutingAssembly().Location, fresh = me + ".new";
            bool ok = false;
            try
            {
                using (var w = Web())
                using (var src = w.OpenRead(Site + "/" + Repo + "/releases/download/v" + v + "/PrayerTimes.exe"))
                using (var dst = File.Create(fresh))
                {
                    long total, got = 0; int n, last = -1;
                    long.TryParse(w.ResponseHeaders[HttpResponseHeader.ContentLength] ?? "0", out total);
                    var buf = new byte[65536];
                    while ((n = src.Read(buf, 0, buf.Length)) > 0)
                    {
                        dst.Write(buf, 0, n); got += n;
                        int pc = total > 0 ? (int)(got * 100 / total) : 0;
                        if (pc != last) { last = pc; ui.BeginInvoke(new Action(delegate { step(pc); })); }
                    }
                    if (total > 0 && got != total) throw new IOException("cut short");
                }
                if (AssemblyName.GetAssemblyName(fresh).Name != "PrayerTimes") throw new IOException("not Prayer Times");
                try { File.Delete(me + ".old"); } catch (Exception) { }
                File.Move(me, me + ".old");                              // a running exe may be renamed
                try { File.Move(fresh, me); }
                catch (Exception) { File.Move(me + ".old", me); throw; }
                ok = true;
            }
            catch (Exception) { try { File.Delete(fresh); } catch (Exception) { } }
            ui.BeginInvoke(new Action(delegate { done(ok); }));
        });
    }
}

class Widget : Window
{
    const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";

    readonly Border box = new Border();
    readonly TextBlock title = Text(17.3, Brushes.White, true);
    readonly TextBlock pil = Text(13, Vit(0.75), false);
    readonly StackPanel details = new StackPanel { ClipToBounds = true };
    readonly TextBlock date = Text(12.7, Vit(0.6), false);
    readonly Border[] rows = new Border[6];
    readonly TextBlock[] names = new TextBlock[6], times = new TextBlock[6];
    readonly TextBlock nowLabel = Text(14.7, Gron, true);
    readonly TextBlock nextLabel = Text(13.3, Vit(0.7), false);
    readonly TextBlock count = Text(32, Gron, true);
    Button stangKnapp, fallKnapp, stadKnapp;
    readonly DispatcherTimer timer = new DispatcherTimer(DispatcherPriority.Normal);
    readonly long start = Nu();
    static long Nu() { return (long)(DateTime.UtcNow - Times.Epoch).TotalSeconds; }
    readonly string testAnim;

    readonly TextBlock note = Text(12, Vit(0.6), false);
    Popup meny;
    string stad = "", landMetod = "mwl", metod, zonNamn;
    double lat, lon;
    bool landHanafi, h12;
    string hanafi;
    Zone zon;
    DayTimes dag, efter;
    long raknad = -1, nastaTid;
    bool compact, raised, egenPlats, stanger;
    int aktuell = -1;
    long annonserad;
    Chooser valjare;
    readonly TextBlock nyText = Text(13.5, Brushes.White, true);
    Button nyKnapp;
    bool uppdaterar;
    IntPtr hwnd;
    WinEventProc hook;
    IntPtr hookHandle;

    static Brush Gron { get { return new SolidColorBrush(Color.FromRgb(126, 226, 176)); } }
    public static Brush Vit(double a) { return new SolidColorBrush(Color.FromArgb((byte)(a * 255), 255, 255, 255)); }
    static Brush Markering(double a) { return new SolidColorBrush(Color.FromArgb((byte)(a * 255), 46, 160, 110)); }

    public static TextBlock Text(double size, Brush b, bool bold)
    {
        return new TextBlock { FontSize = size, Foreground = b, FontWeight = bold ? FontWeights.Bold : FontWeights.Normal };
    }

    public Widget(string[] args)
    {
        Title = "Prayer Times";
        WindowStyle = WindowStyle.None;
        AllowsTransparency = true;
        Background = Brushes.Transparent;
        ResizeMode = ResizeMode.NoResize;
        ShowInTaskbar = false;
        ShowActivated = false;
        SizeToContent = SizeToContent.WidthAndHeight;
        FontFamily = new FontFamily("Segoe UI");
        WindowStartupLocation = WindowStartupLocation.Manual;
        Left = -10000; Top = 0;
        var i = Array.IndexOf(args, "--test-anim");
        testAnim = i >= 0 && i + 1 < args.Length ? args[i + 1] : null;

        var sprak = Store.Get("lang");
        L.Use(sprak);
        metod = Store.Get("method"); if (metod == "") metod = "auto";
        hanafi = Store.Get("hanafi");
        h12 = Store.Get("h12") == "1";
        LasStad();
        compact = Store.Get("small") == "1";
        Bygg();
        Sprak();
        if (compact)
        {
            details.Visibility = Visibility.Collapsed;
            count.FontSize = 26.7;
            pil.Text = "";
        }
        Loaded += delegate { Placera(); Tick(); timer.Start(); if (zon == null) Dispatcher.BeginInvoke(DispatcherPriority.ApplicationIdle, new Action(ValjStad)); };
        SizeChanged += delegate { if (!egenPlats) Placera(); };
        SystemEvents.DisplaySettingsChanged += SkarmAndrad;
        // wakes once a second, just after the clock has changed
        timer.Tick += delegate { Tick(); timer.Interval = TimeSpan.FromMilliseconds(1010 - DateTime.UtcNow.Millisecond); };
        UppdateraAutostart();
        try { File.Delete(Assembly.GetExecutingAssembly().Location + ".old"); } catch (Exception) { }      // left from an update
    }

    void Bygg()
    {
        box.Background = new SolidColorBrush(Color.FromArgb(170, 15, 18, 24));
        box.CornerRadius = new CornerRadius(18);
        box.Padding = new Thickness(18, 14, 18, 14);
        box.BorderThickness = new Thickness(2);
        box.BorderBrush = Brushes.Transparent;
        box.MinWidth = 250;
        var allt = new StackPanel();

        var head = new DockPanel { Margin = new Thickness(0, 0, 0, 2) };
        var stang = Knapp(Ikon(""), null);
        stangKnapp = stang;
        stang.Click += delegate { Avsluta(); };
        pil.FontFamily = new FontFamily("Segoe Fluent Icons, Segoe MDL2 Assets");
        pil.Text = "";
        var fall = Knapp(pil, null);
        fallKnapp = fall;
        fall.Click += delegate { Vaxla(); };
        var tb = Knapp(title, null);
        stadKnapp = tb;
        tb.HorizontalAlignment = HorizontalAlignment.Left;
        tb.Click += delegate { ValjStad(); };
        DockPanel.SetDock(stang, Dock.Right);
        DockPanel.SetDock(fall, Dock.Right);
        var bild = new Grid(); bild.Children.Add(vackare); bild.Children.Add(klocka);
        klockKnapp = Knapp(bild, null);
        klockKnapp.Click += delegate { KlockRuta(); };
        VisaKlocka();
        DockPanel.SetDock(klockKnapp, Dock.Right);
        head.Children.Add(stang); head.Children.Add(fall); head.Children.Add(klockKnapp); head.Children.Add(tb);
        allt.Children.Add(head);

        date.Margin = new Thickness(8, 0, 0, 10);
        details.Children.Add(date);
        for (int n = 0; n < 6; n++)
        {
            names[n] = Text(15.3, Brushes.White, false);
            times[n] = Text(15.3, Brushes.White, true);
            times[n].Text = "--:--";
            var rad = new DockPanel();
            DockPanel.SetDock(times[n], Dock.Right);
            rad.Children.Add(times[n]); rad.Children.Add(names[n]);
            rows[n] = new Border { Child = rad, CornerRadius = new CornerRadius(8), Padding = new Thickness(8, 3, 8, 4) };
            details.Children.Add(rows[n]);
        }
        note.Margin = new Thickness(8, 8, 0, 0); note.MaxWidth = 250; note.TextWrapping = TextWrapping.Wrap; note.Visibility = Visibility.Collapsed;
        details.Children.Add(note);
        allt.Children.Add(details);

        nowLabel.Margin = new Thickness(8, 10, 0, 0); nowLabel.Visibility = Visibility.Collapsed;
        nextLabel.Margin = new Thickness(8, 10, 0, 0);
        count.Margin = new Thickness(8, -2, 0, 0);
        // Digits of equal width, so the countdown does not jump.
        Typography.SetNumeralAlignment(count, FontNumeralAlignment.Tabular);
        allt.Children.Add(nowLabel); allt.Children.Add(nextLabel); allt.Children.Add(count);
        nyKnapp = Knapp(nyText, null);
        nyKnapp.Margin = new Thickness(0, 8, 0, 0); nyKnapp.HorizontalAlignment = HorizontalAlignment.Left; nyKnapp.Visibility = Visibility.Collapsed;
        nyKnapp.Click += delegate { Uppdatera(); };
        allt.Children.Add(nyKnapp);
        box.Child = allt;
        Content = box;

        box.MouseLeftButtonDown += delegate(object o, MouseButtonEventArgs e)
        {
            POINT p;
            if (!GetCursorPos(out p) || !box.CaptureMouse()) return;
            drar = true; dragFran = p; dragPlats = new Point(Left, Top);
        };
        box.MouseMove += delegate
        {
            POINT p;
            if (!drar || !GetCursorPos(out p)) return;
            var m = PresentationSource.FromVisual(this).CompositionTarget.TransformFromDevice;
            var d = m.Transform(new Vector(p.X - dragFran.X, p.Y - dragFran.Y));
            if (!flyttad && Math.Abs(d.X) + Math.Abs(d.Y) < 4) return;
            flyttad = egenPlats = true;
            Left = dragPlats.X + d.X; Top = dragPlats.Y + d.Y;
        };
        box.MouseLeftButtonUp += delegate { box.ReleaseMouseCapture(); };
        box.LostMouseCapture += delegate
        {
            if (drar && flyttad)
                Store.Set("place", string.Format(CultureInfo.InvariantCulture, "{0} {1}", Left, Top));
            drar = flyttad = false;
        };
        box.MouseRightButtonUp += delegate { HogerMeny(); };
    }

    public static TextBlock Ikon(string tecken)
    {
        var t = Text(13, Vit(0.75), false);
        t.FontFamily = new FontFamily("Segoe Fluent Icons, Segoe MDL2 Assets");
        t.Text = tecken;
        return t;
    }

    public static Button Knapp(UIElement innehall, string tips)
    {
        var kant = new FrameworkElementFactory(typeof(Border), "k");
        kant.SetValue(Border.CornerRadiusProperty, new CornerRadius(8));
        kant.SetValue(Border.BackgroundProperty, Brushes.Transparent);
        kant.SetValue(Border.PaddingProperty, new Thickness(8, 4, 8, 4));
        var cp = new FrameworkElementFactory(typeof(ContentPresenter));
        cp.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);
        kant.AppendChild(cp);
        var mall = new ControlTemplate(typeof(Button)) { VisualTree = kant };
        var over = new Trigger { Property = UIElement.IsMouseOverProperty, Value = true };
        over.Setters.Add(new Setter(Border.BackgroundProperty, Vit(0.15), "k"));
        mall.Triggers.Add(over);
        return new Button { Content = innehall, Template = mall, Focusable = false, ToolTip = tips };
    }

    // ---- menus ----

    void Visa(UIElement vid, IEnumerable<Tuple<string, bool, Action>> val, PlacementMode lage)
    {
        if (meny != null) meny.IsOpen = false;
        var lista = new StackPanel();
        Button vald = null;
        foreach (var v in val)
        {
            var rad = new DockPanel { MinWidth = 170 };
            var bock = Ikon(v.Item2 ? "" : "");
            bock.Width = 22; bock.VerticalAlignment = VerticalAlignment.Center;
            var t = Text(14, Brushes.White, false); t.Text = v.Item1;
            rad.Children.Add(bock); rad.Children.Add(t);
            var k = Knapp(rad, null);
            var gor = v.Item3;
            k.Click += delegate { meny.IsOpen = false; gor(); };
            lista.Children.Add(k);
            if (v.Item2) vald = k;
        }
        var rulla = new ScrollViewer { Content = lista, MaxHeight = 420, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        rulla.Resources.Add(typeof(ScrollBar), Rullist());
        VisaRuta(vid, rulla, lage, 6);
        if (vald != null) Dispatcher.BeginInvoke(DispatcherPriority.Loaded, new Action(delegate { vald.BringIntoView(); }));
    }
    void VisaRuta(UIElement vid, FrameworkElement rulla, PlacementMode lage, double luft)
    {
        if (meny != null) meny.IsOpen = false;
        meny = new Popup
        {
            PlacementTarget = vid, Placement = lage, StaysOpen = false, AllowsTransparency = true,
            PopupAnimation = PopupAnimation.Fade,
            Child = new Border
            {
                Background = new SolidColorBrush(Color.FromArgb(245, 24, 28, 36)), CornerRadius = new CornerRadius(12),
                Padding = new Thickness(luft), BorderBrush = Vit(0.12), BorderThickness = new Thickness(1), Child = rulla
            }
        };
        TextElement.SetFontFamily(meny.Child, FontFamily);
        ((FrameworkElement)meny.Child).FlowDirection = L.Way;
        meny.IsOpen = true;
        // Without focus WPF does not notice clicks outside, so look for them here.
        var egen = meny;
        GetAsyncKeyState(1); GetAsyncKeyState(2);
        var vakt = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(40) };
        vakt.Tick += delegate
        {
            if (!egen.IsOpen) { vakt.Stop(); return; }
            bool klick = (GetAsyncKeyState(1) | GetAsyncKeyState(2)) != 0;
            POINT p;
            if (!klick || !GetCursorPos(out p)) return;
            var barn = (FrameworkElement)egen.Child;
            var q = barn.PointFromScreen(new Point(p.X, p.Y));
            if (q.X < 0 || q.Y < 0 || q.X > barn.ActualWidth || q.Y > barn.ActualHeight) egen.IsOpen = false;
        };
        vakt.Start();
    }

    // A thin dark scroll bar instead of the white one.
    public static Style Rullist()
    {
        return (Style)System.Windows.Markup.XamlReader.Parse(
            "<Style xmlns='http://schemas.microsoft.com/winfx/2006/xaml/presentation' TargetType='ScrollBar'>" +
            "<Setter Property='Width' Value='8'/><Setter Property='MinWidth' Value='8'/>" +
            "<Setter Property='Template'><Setter.Value><ControlTemplate TargetType='ScrollBar'>" +
            "<Grid Background='Transparent'><Track Name='PART_Track' IsDirectionReversed='True'>" +
            "<Track.DecreaseRepeatButton><RepeatButton Command='ScrollBar.PageUpCommand' Opacity='0' Focusable='False'/></Track.DecreaseRepeatButton>" +
            "<Track.IncreaseRepeatButton><RepeatButton Command='ScrollBar.PageDownCommand' Opacity='0' Focusable='False'/></Track.IncreaseRepeatButton>" +
            "<Track.Thumb><Thumb><Thumb.Template><ControlTemplate TargetType='Thumb'>" +
            "<Border CornerRadius='3' Background='#55FFFFFF' Margin='2,0,0,0'/></ControlTemplate></Thumb.Template></Thumb></Track.Thumb>" +
            "</Track></Grid></ControlTemplate></Setter.Value></Setter></Style>");
    }

    static Tuple<string, bool, Action> Val(string text, bool pa, Action gor) { return Tuple.Create(text, pa, gor); }

    void HogerMeny()
    {
        Visa(box, new[] {
            Val(L.T("Choose a city"), false, ValjStad),
            Val(L.T("Method") + "…", false, MetodMeny),
            Val(L.T("Later Asr (Hanafi)"), Hanafi, delegate { hanafi = Hanafi ? "0" : "1"; Store.Set("hanafi", hanafi); RaknaOm(); }),
            Val(L.T("12-hour clock"), h12, delegate { h12 = !h12; Store.Set("h12", h12 ? "1" : "0"); RaknaOm(); }),
            Val(L.T("Start at login"), Autostart(), delegate { SattAutostart(!Autostart()); }),
            Val(L.T("Language") + "…", false, SprakMeny),
            Val(L.T("Check for updates") + "  (" + Updater.Mine + ")", false, delegate { Leta(true); }),
            Val(L.T("Donate") + "  ♥", false, delegate { try { System.Diagnostics.Process.Start("https://ko-fi.com/dazfasta"); } catch (Exception) { } }),
            Val(L.T("Quit"), false, Avsluta)
        }, PlacementMode.MousePoint);
    }

    // opened once the first menu has closed
    // ---- the bell: the alarm and the reminders ----
    readonly TextBlock klocka = Ikon("\uEA8F");
    readonly System.Windows.Shapes.Path vackare = new System.Windows.Shapes.Path
    {
        Data = Geometry.Parse("M8,3.4 A5.1,5.1 0 1 1 7.99,3.4 M8,5.9 L8,8.7 L10,9.8 M1.7,4.4 L4.3,2 M14.3,4.4 L11.7,2 M4.3,12.6 L3.1,14 M11.7,12.6 L12.9,14"),
        Stroke = Vit(0.8), StrokeThickness = 1.35, StrokeStartLineCap = PenLineCap.Round, StrokeEndLineCap = PenLineCap.Round, StrokeLineJoin = PenLineJoin.Round, Width = 16, Height = 16
    };
    Button klockKnapp;
    static bool Pa(string val) { return Store.Get(val) == "1"; }       // off until you turn it on
    void VisaKlocka()                                       // an alarm clock, a bell, or a faint bell
    {
        vackare.Visibility = Pa("sound") ? Visibility.Visible : Visibility.Collapsed;
        klocka.Visibility = Pa("sound") ? Visibility.Collapsed : Visibility.Visible;
        klocka.Opacity = Pa("remind") || innan.Length > 0 ? 1 : 0.45;
    }
    static Brush Farg(byte r, byte g, byte b) { return new SolidColorBrush(Color.FromRgb(r, g, b)); }

    void KlockRuta()
    {
        var allt = new StackPanel { MinWidth = 210 };
        allt.Children.Add(Reglage("Alarm", "sound", delegate(bool pa) { if (pa) Alarm(); else if (alarm != null) alarm.Stop(); }, 4500));
        allt.Children.Add(Reglage("Notification", "remind", delegate(bool pa) { if (pa) Prov(); }, 1200));
        var om = new DockPanel { Margin = new Thickness(4, 8, 4, 4) };
        var rubrik = Text(13, Vit(0.5), false); rubrik.Text = L.T("Notify before the prayer"); rubrik.Margin = new Thickness(0, 0, 8, 0);
        om.Children.Add(rubrik); om.Children.Add(new Border { Height = 1, Background = Vit(0.14), VerticalAlignment = VerticalAlignment.Center });
        allt.Children.Add(om);
        foreach (int m in new[] { 5, 10, 15, 30 }.Union(innan).OrderBy(x => x))
        {
            int min = m;
            var bock = Ikon("\uE73E"); bock.Width = 24; bock.VerticalAlignment = VerticalAlignment.Center; bock.Foreground = Brushes.White; bock.Opacity = innan.Contains(min) ? 1 : 0;
            var t = Text(14, Brushes.White, false); t.Text = string.Format(L.T("{0} minutes before"), min);
            var rad = new DockPanel(); rad.Children.Add(bock); rad.Children.Add(t);
            var k = Knapp(rad, null); k.Margin = new Thickness(-4, 1, -4, 1);
            k.Click += delegate
            {
                SattInnan(innan.Contains(min) ? innan.Where(x => x != min) : innan.Concat(new[] { min }));
                Tona(bock, OpacityProperty, innan.Contains(min) ? 1 : 0);
            };
            allt.Children.Add(k);
        }
        var egen = Text(14, Vit(0.6), false); egen.Text = L.T("Your own time") + "…";
        var ram = Knapp(new Border { Child = egen, Background = Vit(0.1), CornerRadius = new CornerRadius(7), Padding = new Thickness(10, 6, 10, 7) }, null);
        ram.Margin = new Thickness(-8, 4, -8, -4); ram.Click += delegate { meny.IsOpen = false; InnanRuta(); };
        allt.Children.Add(ram);
        VisaRuta(klockKnapp, allt, PlacementMode.Bottom, 14);
        meny.Closed += delegate { if (alarm != null) alarm.Stop(); };
    }
    void SattInnan(IEnumerable<int> val) { innan = Minuter(string.Join(",", val)); Store.Set("before", string.Join(",", innan)); VisaKlocka(); }
    void Prov() { Notice.Show(this, string.Format(L.T("{0} in {1} min"), names[3].Text, innan.Length > 0 ? innan[0] : 10), stad, true); }
    static void Tona(UIElement e, DependencyProperty vad, double till) { e.BeginAnimation(vad, new DoubleAnimation(till, TimeSpan.FromMilliseconds(150))); }

    // one row: a round button that lets you hear it, the name, and a switch
    UIElement Reglage(string namn, string val, Action<bool> spela, int ms)
    {
        var tecken = Ikon("\uF5B0"); tecken.FontSize = 11; tecken.HorizontalAlignment = HorizontalAlignment.Center; tecken.VerticalAlignment = VerticalAlignment.Center;
        var rund = new Border { Width = 26, Height = 26, CornerRadius = new CornerRadius(13), Background = Vit(0.1), Child = tecken, ToolTip = L.T("Listen"), Margin = new Thickness(0, 0, 10, 0) };
        var slut = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(ms) };
        Action<bool> lage = delegate(bool pa)
        {
            slut.Stop(); if (pa) slut.Start();
            tecken.Text = pa ? "\uEE95" : "\uF5B0"; tecken.Foreground = pa ? Farg(18, 48, 31) : Vit(0.85); rund.Background = pa ? Farg(127, 224, 168) : Vit(0.1);
        };
        slut.Tick += delegate { lage(false); };
        rund.MouseEnter += delegate { if (!slut.IsEnabled) rund.Background = Vit(0.2); };
        rund.MouseLeave += delegate { if (!slut.IsEnabled) rund.Background = Vit(0.1); };
        rund.MouseLeftButtonUp += delegate { bool pa = !slut.IsEnabled; lage(pa); spela(pa); };

        var flytt = new TranslateTransform(Pa(val) ? 18 : 0, 0);
        var knopp = new System.Windows.Shapes.Ellipse { Width = 18, Height = 18, Fill = Brushes.White, HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(2), RenderTransform = flytt };
        var bla = new Border { CornerRadius = new CornerRadius(11), Background = Farg(53, 132, 228), Opacity = Pa(val) ? 1 : 0 };
        var spar = new Grid { Width = 40, Height = 22, FlowDirection = FlowDirection.LeftToRight, VerticalAlignment = VerticalAlignment.Center };
        spar.Children.Add(new Border { CornerRadius = new CornerRadius(11), Background = Vit(0.2) }); spar.Children.Add(bla); spar.Children.Add(knopp);
        var text = Text(14.5, Brushes.White, false); text.Text = L.T(namn); text.VerticalAlignment = VerticalAlignment.Center;
        var byt = new DockPanel { Background = Brushes.Transparent }; DockPanel.SetDock(spar, Dock.Right); byt.Children.Add(spar); byt.Children.Add(text);
        byt.MouseLeftButtonUp += delegate
        {
            Store.Set(val, Pa(val) ? "0" : "1"); VisaKlocka();
            Tona(bla, OpacityProperty, Pa(val) ? 1 : 0);
            flytt.BeginAnimation(TranslateTransform.XProperty, new DoubleAnimation(Pa(val) ? 18 : 0, TimeSpan.FromMilliseconds(150)) { EasingFunction = new QuadraticEase() });
        };
        var rad = new DockPanel { Margin = new Thickness(4, 5, 4, 5) }; rad.Children.Add(rund); rad.Children.Add(byt);
        return rad;
    }
    void MetodMeny()
    {
        Dispatcher.BeginInvoke(DispatcherPriority.Background, new Action(delegate
        {
            var val = new List<Tuple<string, bool, Action>> { Val(string.Format(L.T("Automatic ({0})"), Times.Find(landMetod).Name), metod == "auto", delegate { SattMetod("auto"); }) };
            foreach (var m in Times.Methods) { var id = m.Id; val.Add(Val(m.Name, metod == id, delegate { SattMetod(id); })); }
            Visa(box, val, PlacementMode.Bottom);
        }));
    }
    void SprakMeny()
    {
        Dispatcher.BeginInvoke(DispatcherPriority.Background, new Action(delegate
        {
            var nu = Store.Get("lang");
            var val = new List<Tuple<string, bool, Action>> { Val(L.T("Automatic"), nu == "", delegate { SattSprak(""); }) };
            foreach (var l in L.Languages) { var kod = l.Item1; val.Add(Val(l.Item2, nu == kod, delegate { SattSprak(kod); })); }
            Visa(box, val, PlacementMode.Bottom);
        }));
    }
    void SattSprak(string kod) { Store.Set("lang", kod); L.Use(kod); Sprak(); RaknaOm(); }
    void SattMetod(string id) { metod = id; Store.Set("method", id); RaknaOm(); }
    bool Hanafi { get { return hanafi == "" ? landHanafi : hanafi == "1"; } }

    static bool Autostart()
    {
        using (var k = Registry.CurrentUser.OpenSubKey(RunKey)) return k != null && k.GetValue("PrayerTimes") != null;
    }

    static void SattAutostart(bool pa)
    {
        try
        {
            using (var k = Registry.CurrentUser.CreateSubKey(RunKey))
            {
                if (pa) k.SetValue("PrayerTimes", "\"" + Assembly.GetExecutingAssembly().Location + "\"");
                else k.DeleteValue("PrayerTimes", false);
            }
        }
        catch (Exception) { }
    }

    // If the file has been moved, start it from where it is now.
    static void UppdateraAutostart() { if (Autostart()) SattAutostart(true); }

    void Avsluta()
    {
        if (stanger) return;
        stanger = true;
        timer.Stop();
        var a = new DoubleAnimation(0, TimeSpan.FromMilliseconds(220));
        a.Completed += delegate { Close(); };
        box.BeginAnimation(OpacityProperty, a);
    }

    protected override void OnClosed(EventArgs e)
    {
        SystemEvents.DisplaySettingsChanged -= SkarmAndrad;
        if (hookHandle != IntPtr.Zero) UnhookWinEvent(hookHandle);
        base.OnClosed(e);
    }

    // ---- city ----

    // name|lat|lon|zone|method of the country|hanafi there
    void LasStad()
    {
        var p = Store.Get("city").Split('|');
        double a, b;
        if (p.Length != 6 || !double.TryParse(p[1], NumberStyles.Float, CultureInfo.InvariantCulture, out a)
            || !double.TryParse(p[2], NumberStyles.Float, CultureInfo.InvariantCulture, out b) || Math.Abs(a) > 90 || Math.Abs(b) > 180) return;
        var z = World.Zone(p[3]);
        if (z == null) return;
        stad = p[0]; lat = a; lon = b; zonNamn = p[3]; landMetod = p[4]; landHanafi = p[5] == "1"; zon = z;
    }

    // The chosen city's name follows the language.
    void StadPaSprak()
    {
        if (zon == null || Store.Get("citylang") == L.Code) return;
        foreach (var c in World.Load())
            foreach (var t in c.Cities)
                if (t.Lat == lat && t.Lon == lon && World.ZoneNames[t.Zone] == zonNamn) { SparaStad(c, t); return; }
    }
    void SparaStad(Country c, City t)
    {
        Store.Set("city", string.Format(CultureInfo.InvariantCulture, "{0}|{1}|{2}|{3}|{4}|{5}", t.Label, t.Lat, t.Lon, World.ZoneNames[t.Zone], c.Method, c.Hanafi ? 1 : 0));
        Store.Set("citylang", L.Code);
        LasStad();
    }

    void UppdateraTitel() { title.Text = (zon == null ? L.T("Choose a city") : stad) + " ▾"; }

    void Sprak()
    {
        for (int n = 0; n < 6; n++) names[n].Text = L.T(Times.Names[n]);
        box.FlowDirection = L.Way;
        StadPaSprak();
        stangKnapp.ToolTip = L.T("Close"); fallKnapp.ToolTip = L.T(compact ? "Show more" : "Show less"); stadKnapp.ToolTip = L.T("Choose a city"); klockKnapp.ToolTip = L.T("Alarm");
        note.Text = L.T("The sun does not rise or set there today, so the times follow the nearest place where it does.");
        box.ToolTip = null;
        UppdateraTitel();
    }

    void ValjStad()
    {
        if (valjare != null) { valjare.Activate(); return; }
        valjare = new Chooser(delegate(Country c, City t)
        {
            SparaStad(c, t);
            UppdateraTitel();
            aktuell = -1; nowLabel.Visibility = Visibility.Collapsed;
            annonserad = Nu();
            RaknaOm();
        });
        valjare.Closed += delegate { valjare = null; };
        valjare.Show();
        valjare.Activate();
    }

    // ---- updates ----

    void VisaNy(string text, bool kort)
    {
        nyText.Text = text;
        nyText.Foreground = Updater.New != null ? Gron : Vit(0.7);
        nyKnapp.Visibility = Visibility.Visible;
        if (!kort) return;
        var t = new DispatcherTimer { Interval = TimeSpan.FromSeconds(5) };
        t.Tick += delegate { t.Stop(); if (nyText.Text == text) nyKnapp.Visibility = Visibility.Collapsed; };
        t.Start();
    }

    void Leta(bool svara)
    {
        if (uppdaterar) return;
        if (svara) VisaNy(L.T("Looking…"), false);
        Updater.Look(Dispatcher, delegate(bool ok)
        {
            if (Updater.New != null) VisaNy(string.Format(L.T("Version {0} is ready"), Updater.New) + " · " + L.T("Update"), false);
            else if (svara) VisaNy(L.T(ok ? "You have the latest version" : "No answer. Check your internet."), true);
        });
    }

    void Uppdatera()
    {
        if (Updater.New == null || uppdaterar) return;
        uppdaterar = true;
        Updater.Install(Dispatcher, delegate(int pc) { VisaNy(string.Format(L.T("Downloading… {0} %"), pc), false); }, delegate(bool ok)
        {
            uppdaterar = false;
            if (!ok) { VisaNy(L.T("The update failed. Nothing was changed."), false); return; }
            System.Diagnostics.Process.Start(Assembly.GetExecutingAssembly().Location, "--wait");
            Avsluta();
        });
    }

    void RaknaOm() { raknad = -1; Tick(); }

    // ---- place and looks ----

    void Placera()
    {
        var d = Store.Get("place").Split(' ');
        double x, y;
        if (d.Length == 2 && double.TryParse(d[0], NumberStyles.Float, CultureInfo.InvariantCulture, out x)
            && double.TryParse(d[1], NumberStyles.Float, CultureInfo.InvariantCulture, out y) && Syns(x + 20, y + 20))
        {
            egenPlats = true; Left = x; Top = y;
            return;
        }
        egenPlats = false;
        var w = SystemParameters.WorkArea;
        Left = w.Right - ActualWidth - 40; Top = w.Top + 60;
    }

    bool Syns(double x, double y)
    {
        var src = PresentationSource.FromVisual(this);
        var m = src != null && src.CompositionTarget != null ? src.CompositionTarget.TransformToDevice : Matrix.Identity;
        var p = m.Transform(new Point(x, y));
        return MonitorFromPoint(new POINT { X = (int)p.X, Y = (int)p.Y }, 0) != IntPtr.Zero;
    }

    void SkarmAndrad(object s, EventArgs e) { Dispatcher.BeginInvoke(new Action(Placera)); }

    void Vaxla()
    {
        compact = !compact;
        Store.Set("small", compact ? "1" : "0");
        UppdateraTitel();
        pil.Text = compact ? "" : "";
        fallKnapp.ToolTip = L.T(compact ? "Show more" : "Show less");
        count.FontSize = compact ? 26.7 : 32;
        details.Visibility = Visibility.Visible;
        details.BeginAnimation(HeightProperty, null);
        details.Measure(new Size(double.PositiveInfinity, double.PositiveInfinity));
        double full = details.DesiredSize.Height;
        var ease = new CubicEase { EasingMode = EasingMode.EaseOut };
        var tid = TimeSpan.FromMilliseconds(280);
        var h = new DoubleAnimation(compact ? full : 0, compact ? 0 : full, tid) { EasingFunction = ease };
        bool mal = compact;
        h.Completed += delegate
        {
            if (mal != compact) return;
            details.BeginAnimation(HeightProperty, null);
            if (compact) details.Visibility = Visibility.Collapsed;
        };
        details.BeginAnimation(HeightProperty, h);
        details.BeginAnimation(OpacityProperty, new DoubleAnimation(compact ? 0 : 1, tid) { EasingFunction = ease });
    }

    // ---------- told a while before each prayer: as many minutes as you like, and more than once ----------
    int[] innan = Minuter(Store.Get("before"));
    long sagt = Nu();
    static int[] Minuter(string text)
    {
        var siffror = new string(text.Select(c => char.IsDigit(c) ? (char)('0' + (int)char.GetNumericValue(c)) : ' ').ToArray());
        return siffror.Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries).Where(x => x.Length < 4).Select(int.Parse).Where(x => x > 0 && x <= 180).Distinct().OrderByDescending(x => x).Take(5).ToArray();
    }
    void Snart(long nu)
    {
        for (int n = 0; n < 7; n++)                         // the last one is tomorrow's Fajr
        {
            if (n == 1) continue;                           // sunrise is not a prayer
            long t = n == 6 ? efter.T[0] : dag.T[n];
            foreach (int m in innan)
                if (sagt < t - m * 60 && t - m * 60 <= nu && nu - t + m * 60 < 90)
                    Notice.Show(this, string.Format(L.T("{0} in {1} min"), names[n % 6].Text, m), stad + ", " + Klocka(t), true);
        }
        sagt = nu;
    }
    void InnanRuta()
    {
        var f = new Window { Title = "Prayer Times", SizeToContent = SizeToContent.WidthAndHeight, WindowStyle = WindowStyle.None, AllowsTransparency = true, Background = Brushes.Transparent,
                             ResizeMode = ResizeMode.NoResize, WindowStartupLocation = WindowStartupLocation.CenterScreen, FontFamily = FontFamily };
        var rad = new StackPanel { Width = 330 };
        var rubrik = Text(17, Brushes.White, true); rubrik.Text = L.T("Reminder before each prayer"); rubrik.TextWrapping = TextWrapping.Wrap;
        var hint = Text(13, Vit(0.65), false); hint.Text = L.T("Minutes before, for example 10, 5. Leave it empty for none."); hint.TextWrapping = TextWrapping.Wrap; hint.Margin = new Thickness(0, 6, 0, 10);
        var falt = new TextBox { Text = string.Join(", ", innan), FontSize = 16, Background = Brushes.Transparent, Foreground = Brushes.White, CaretBrush = Brushes.White, BorderThickness = new Thickness(0) };
        var ram = new Border { Child = falt, Background = Vit(0.1), CornerRadius = new CornerRadius(9), Padding = new Thickness(9, 7, 9, 8), Margin = new Thickness(0, 0, 0, 12) };
        Action spara = delegate { SattInnan(Minuter(falt.Text)); f.Close(); };
        var text1 = Text(14, Brushes.White, true); text1.Text = L.T("Save"); var text2 = Text(14, Vit(0.8), false); text2.Text = L.T("Close");
        var k1 = Knapp(text1, null); k1.Click += delegate { spara(); }; var k2 = Knapp(text2, null); k2.Click += delegate { f.Close(); };
        var knappar = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right }; knappar.Children.Add(k2); knappar.Children.Add(k1);
        rad.Children.Add(rubrik); rad.Children.Add(hint); rad.Children.Add(ram); rad.Children.Add(knappar);
        f.Content = new Border { FlowDirection = L.Way, Child = rad, Background = new SolidColorBrush(Color.FromRgb(24, 28, 36)), CornerRadius = new CornerRadius(16), Padding = new Thickness(18), BorderBrush = Vit(0.14), BorderThickness = new Thickness(1) };
        f.PreviewKeyDown += delegate(object o, KeyEventArgs e) { if (e.Key == Key.Enter) spara(); else if (e.Key == Key.Escape) f.Close(); };
        f.Loaded += delegate { f.Activate(); falt.Focus(); falt.SelectAll(); };
        f.Show();
    }

    static System.Media.SoundPlayer alarm;
    static void Alarm()
    {
        try
        {
            if (alarm == null) alarm = new System.Media.SoundPlayer(Assembly.GetExecutingAssembly().GetManifestResourceStream("alarm.wav"));
            alarm.Play();
        }
        catch (Exception) { }                               // no sound card
    }

    void Annonsera(int n)
    {
        aktuell = n;
        nowLabel.Text = string.Format(L.T("It is time for {0}"), names[n].Text);
        if (Pa("remind")) Notice.Show(this, nowLabel.Text, stad);
        if (Pa("sound")) Alarm();
        nowLabel.Visibility = Visibility.Visible;
        box.BorderBrush = new SolidColorBrush(Color.FromArgb(230, 126, 226, 176));
        var puls = new DoubleAnimation(1, 0.35, TimeSpan.FromMilliseconds(700))
        {
            AutoReverse = true, RepeatBehavior = new RepeatBehavior(14), FillBehavior = FillBehavior.Stop,
            EasingFunction = new SineEase { EasingMode = EasingMode.EaseInOut }
        };
        puls.Completed += delegate { box.BorderBrush = Brushes.Transparent; };
        nowLabel.BeginAnimation(OpacityProperty, puls);
        rows[n].BeginAnimation(OpacityProperty, puls);
    }

    bool testad, drar, flyttad;
    POINT dragFran;
    Point dragPlats;
    string Klocka(long t)
    {
        return L.Clock(zon.Local(t), h12);
    }

    void Rakna(long nu)
    {
        var me = Times.Find(metod == "auto" ? landMetod : metod);
        var har = zon.Local(nu).Date;
        var fore = Times.Day(har.AddDays(-1), lat, lon, zon, me, Hanafi);
        dag = Times.Day(har, lat, lon, zon, me, Hanafi);
        efter = Times.Day(har.AddDays(1), lat, lon, zon, me, Hanafi);
        // on light nights Isha can be after midnight: stay on that day until it has begun
        if (nu < fore.T[5]) { efter = dag; dag = fore; }
    }

    void Tick()
    {
        if (stanger) return;
        Skrivbordslage();
        if (Updater.Due && Nu() - start > 5) Leta(false);
        if (zon == null) { for (int n = 0; n < 6; n++) times[n].Text = "--:--"; nextLabel.Text = ""; count.Text = "--:--:--"; return; }
        var nu = Nu();
        if (testAnim != null && !testad && nu - start > 2)
        {
            testad = true;
            var t = Array.IndexOf(Times.Names, testAnim);
            if (t >= 0) Annonsera(t);
        }
        // everything is worked out and drawn once a minute and when a prayer begins; in between only the countdown changes
        if (raknad == nu / 60 && nu < nastaTid && testAnim == null) { Nedrakning(nu); return; }
        if (raknad != nu / 60) { raknad = nu / 60; Rakna(nu); }
        Snart(nu);
        int nasta = -1;
        for (int n = 0; n < 6; n++)
        {
            var t = dag.T[n];
            times[n].Text = Klocka(t);
            if (n != 1 && nu >= t && nu - t < 90 && annonserad < t && nu - start > 3) { annonserad = nu; Annonsera(n); }
            if (n == aktuell && testAnim == null && (nu < t || nu - t > 600)) { aktuell = -1; nowLabel.Visibility = Visibility.Collapsed; }
            if (t > nu && nasta < 0) nasta = n;
            Rad(n, t <= nu, nasta == n);
        }
        var datum = L.Date(dag.Date);
        var dar = zon.Local(nu);
        date.Text = Math.Abs((dar - DateTime.Now).TotalMinutes) > 2 ? datum + " · " + Klocka(nu) : datum;       // another time zone: show the clock there
        note.Visibility = dag.Near ? Visibility.Visible : Visibility.Collapsed;
        bool iMorgon = nasta < 0;
        var nar = iMorgon ? efter.T[0] : dag.T[nasta];
        nextLabel.Text = string.Format(L.T(iMorgon ? "Next: {0} tomorrow at {1}" : "Next: {0} at {1}"), names[iMorgon ? 0 : nasta].Text, Klocka(nar));
        nastaTid = nar;
        Nedrakning(nu);
    }

    void Nedrakning(long nu)
    {
        var sek = Math.Max(0, nastaTid - nu);
        count.Text = string.Format(CultureInfo.InvariantCulture, "{0:00}:{1:00}:{2:00}", sek / 3600, sek / 60 % 60, sek % 60);
    }

    void Rad(int n, bool passerad, bool arNasta)
    {
        bool nu = n == aktuell;
        rows[n].Background = nu ? Markering(0.75) : arNasta ? Markering(0.45) : Brushes.Transparent;
        names[n].Foreground = times[n].Foreground = passerad && !nu ? Vit(0.4) : Brushes.White;
    }

    // ---- stays on the desktop, below all windows ----

    protected override void OnSourceInitialized(EventArgs e)
    {
        base.OnSourceInitialized(e);
        var src = (HwndSource)PresentationSource.FromVisual(this);
        hwnd = src.Handle;
        // Tool window: not in Alt+Tab. Never takes focus: otherwise Win+D hides it
        // and Alt+F4 could close it by mistake.
        SetWindowLong(hwnd, -20, GetWindowLong(hwnd, -20) | 0x08000080);
        src.AddHook(WndProc);
        SetWindowPos(hwnd, (IntPtr)1, 0, 0, 0, 0, 0x13);
        hook = delegate { Dispatcher.BeginInvoke(new Action(Skrivbordslage)); };
        hookHandle = SetWinEventHook(3, 3, IntPtr.Zero, hook, 0, 0, 0);
    }

    IntPtr WndProc(IntPtr h, int msg, IntPtr w, IntPtr l, ref bool handled)
    {
        if (msg == 0x46 && !raised)
        {
            var p = (WINDOWPOS)Marshal.PtrToStructure(l, typeof(WINDOWPOS));
            if ((p.flags & 4) == 0) { p.after = (IntPtr)1; Marshal.StructureToPtr(p, l, false); }
        }
        return IntPtr.Zero;
    }

    static bool ArSkrivbord(IntPtr h)
    {
        var s = new StringBuilder(64);
        GetClassName(h, s, 64);
        var k = s.ToString();
        return k == "WorkerW" || k == "Progman";
    }

    // Win+D puts the desktop on top of everything. Lift the widget until a window opens again.
    void Skrivbordslage()
    {
        if (hwnd == IntPtr.Zero || stanger) return;
        if (!raised)
        {
            int n = 0;
            for (var h = GetWindow(hwnd, 3); h != IntPtr.Zero && n < 2000; h = GetWindow(h, 3), n++)
            {
                if (!IsWindowVisible(h) || !ArSkrivbord(h)) continue;
                raised = true;
                SetWindowPos(hwnd, (IntPtr)(-1), 0, 0, 0, 0, 0x13);
                return;
            }
        }
        else
        {
            var f = GetForegroundWindow();
            uint pid;
            GetWindowThreadProcessId(f, out pid);
            if (f == IntPtr.Zero || ArSkrivbord(f) || pid == (uint)System.Diagnostics.Process.GetCurrentProcess().Id) return;
            var s = new StringBuilder(64);
            GetClassName(f, s, 64);
            if (s.ToString() == "Shell_TrayWnd") return;
            raised = false;
            SetWindowPos(hwnd, (IntPtr)(-2), 0, 0, 0, 0, 0x13);
            SetWindowPos(hwnd, (IntPtr)1, 0, 0, 0, 0, 0x13);
        }
    }

    [StructLayout(LayoutKind.Sequential)] struct WINDOWPOS { public IntPtr hwnd, after; public int x, y, cx, cy; public uint flags; }
    [StructLayout(LayoutKind.Sequential)] struct POINT { public int X, Y; }
    delegate void WinEventProc(IntPtr hook, uint ev, IntPtr h, int o, int c, uint t, uint ms);
    [DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr h, IntPtr a, int x, int y, int cx, int cy, uint f);
    [DllImport("user32.dll")] static extern int GetWindowLong(IntPtr h, int i);
    [DllImport("user32.dll")] static extern int SetWindowLong(IntPtr h, int i, int v);
    [DllImport("user32.dll")] static extern bool GetCursorPos(out POINT p);
    [DllImport("user32.dll")] static extern short GetAsyncKeyState(int k);
    [DllImport("user32.dll")] static extern IntPtr GetWindow(IntPtr h, uint c);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] static extern IntPtr MonitorFromPoint(POINT p, uint f);
    [DllImport("user32.dll")] static extern IntPtr SetWinEventHook(uint a, uint b, IntPtr m, WinEventProc p, uint pid, uint tid, uint f);
    [DllImport("user32.dll")] static extern bool UnhookWinEvent(IntPtr h);
}

// Country first, then city. An ordinary window, so that it can take the keyboard for the search box.
/// <summary>A normal Windows notification. Silent when a prayer begins: the alarm is a choice of its own.</summary>
static class Notice
{
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    struct Data
    {
        public int Size; public IntPtr Wnd; public uint Id, Flags, Message; public IntPtr Icon;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Tip;
        public uint State, Mask;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 256)] public string Text;
        public uint Version;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 64)] public string Title;
        public uint InfoFlags; public Guid Item; public IntPtr BalloonIcon;
    }
    [DllImport("shell32.dll", CharSet = CharSet.Unicode)] static extern bool Shell_NotifyIconW(uint what, ref Data d);
    [DllImport("shell32.dll", CharSet = CharSet.Unicode)] static extern IntPtr ExtractIconW(IntPtr inst, string file, int n);
    static DispatcherTimer gone; static IntPtr icon;

    public static void Show(Window w, string title, string text, bool sound = false)
    {
        if (icon == IntPtr.Zero) icon = ExtractIconW(IntPtr.Zero, System.Reflection.Assembly.GetExecutingAssembly().Location, 0);
        var d = new Data { Wnd = new System.Windows.Interop.WindowInteropHelper(w).Handle, Id = 1, Flags = 2 | 4 | 16, Icon = icon, BalloonIcon = icon,
                           Tip = "Prayer Times", Title = title, Text = text == "" ? " " : text, InfoFlags = 4u | 32 | (sound ? 0u : 16) };      // our icon, large
        d.Size = Marshal.SizeOf(d);
        if (gone != null) { gone.Stop(); Shell_NotifyIconW(2, ref d); }
        Shell_NotifyIconW(0, ref d);
        gone = new DispatcherTimer { Interval = TimeSpan.FromSeconds(30) };                 // the small icon by the clock only lives as long as the notification
        gone.Tick += delegate { gone.Stop(); gone = null; Shell_NotifyIconW(2, ref d); };
        gone.Start();
    }
}

class Chooser : Window
{
    class Rad { public string Text { get; set; } public string Sub { get; set; } public string Find; public object Value; }
    readonly TextBox sok = new TextBox();
    readonly TextBlock hjalp = Widget.Text(15, Widget.Vit(0.45), false), rubrik = Widget.Text(17, Brushes.White, true), tomt = Widget.Text(14, Widget.Vit(0.65), false);
    readonly ListBox lista = new ListBox();
    readonly Button bak;
    readonly Action<Country, City> klar;
    List<Rad> rader = new List<Rad>(), lander;
    Country land;

    public Chooser(Action<Country, City> klar)
    {
        this.klar = klar;
        Title = L.T("Choose a country");
        Width = 400; Height = 560; WindowStyle = WindowStyle.None; AllowsTransparency = true; Background = Brushes.Transparent;
        ResizeMode = ResizeMode.NoResize; WindowStartupLocation = WindowStartupLocation.CenterScreen; FontFamily = new FontFamily("Segoe UI");
        var allt = new DockPanel();
        var topp = new DockPanel { Margin = new Thickness(0, 0, 0, 10) };
        bak = Widget.Knapp(Widget.Ikon(L.Rtl ? "\uE72A" : "\uE72B"), L.T("Back"));
        bak.Click += delegate { Lander(); };
        var x = Widget.Knapp(Widget.Ikon("\uE711"), L.T("Close"));
        x.Click += delegate { Close(); };
        DockPanel.SetDock(bak, Dock.Left); DockPanel.SetDock(x, Dock.Right);
        rubrik.Margin = new Thickness(8, 2, 0, 0);
        topp.Children.Add(bak); topp.Children.Add(x); topp.Children.Add(rubrik);
        topp.Background = Brushes.Transparent;
        topp.MouseLeftButtonDown += delegate { DragMove(); };
        DockPanel.SetDock(topp, Dock.Top);
        allt.Children.Add(topp);
        sok.FontSize = 15; sok.Background = Brushes.Transparent; sok.Foreground = Brushes.White; sok.CaretBrush = Brushes.White; sok.BorderThickness = new Thickness(0);
        hjalp.IsHitTestVisible = false; hjalp.Margin = new Thickness(3, 1, 0, 0);
        var falt = new Grid(); falt.Children.Add(sok); falt.Children.Add(hjalp);
        var ram = new Border { Child = falt, Background = Widget.Vit(0.1), CornerRadius = new CornerRadius(9), Padding = new Thickness(9, 7, 9, 8), Margin = new Thickness(0, 0, 0, 10) };
        DockPanel.SetDock(ram, Dock.Top);
        allt.Children.Add(ram);
        tomt.Margin = new Thickness(10, 12, 10, 0); tomt.TextWrapping = TextWrapping.Wrap; tomt.Visibility = Visibility.Collapsed;
        tomt.Text = L.T("Nothing found") + "\n" + L.T("Try another spelling, or a larger town nearby.");
        DockPanel.SetDock(tomt, Dock.Top);
        allt.Children.Add(tomt);
        lista.Background = Brushes.Transparent; lista.BorderThickness = new Thickness(0);
        ScrollViewer.SetHorizontalScrollBarVisibility(lista, ScrollBarVisibility.Disabled);
        VirtualizingStackPanel.SetVirtualizationMode(lista, VirtualizationMode.Recycling);
        lista.Resources.Add(typeof(ScrollBar), Widget.Rullist());
        const string ns = "xmlns='http://schemas.microsoft.com/winfx/2006/xaml/presentation' xmlns:x='http://schemas.microsoft.com/winfx/2006/xaml'";
        lista.ItemTemplate = (DataTemplate)System.Windows.Markup.XamlReader.Parse("<DataTemplate " + ns + "><DockPanel>" +
            "<TextBlock DockPanel.Dock='Right' Text='{Binding Sub}' Foreground='#99FFFFFF' FontSize='12' VerticalAlignment='Center'/>" +
            "<TextBlock Text='{Binding Text}' Foreground='White' FontSize='15' TextTrimming='CharacterEllipsis'/></DockPanel></DataTemplate>");
        lista.ItemContainerStyle = (Style)System.Windows.Markup.XamlReader.Parse("<Style " + ns + " TargetType='ListBoxItem'><Setter Property='Template'><Setter.Value>" +
            "<ControlTemplate TargetType='ListBoxItem'><Border x:Name='b' CornerRadius='8' Padding='10,8' Background='Transparent'><ContentPresenter/></Border>" +
            "<ControlTemplate.Triggers><Trigger Property='IsSelected' Value='True'><Setter TargetName='b' Property='Background' Value='#702EA06E'/></Trigger>" +
            "<Trigger Property='IsMouseOver' Value='True'><Setter TargetName='b' Property='Background' Value='#26FFFFFF'/></Trigger></ControlTemplate.Triggers>" +
            "</ControlTemplate></Setter.Value></Setter></Style>");
        lista.PreviewMouseLeftButtonUp += delegate(object o, MouseButtonEventArgs e)
        {
            var k = ItemsControl.ContainerFromElement(lista, (DependencyObject)e.OriginalSource) as ListBoxItem;
            if (k != null) Valj((Rad)k.DataContext);
        };
        allt.Children.Add(lista);
        Content = new Border { FlowDirection = L.Way, Child = allt, Background = new SolidColorBrush(Color.FromRgb(24, 28, 36)), CornerRadius = new CornerRadius(16), Padding = new Thickness(14), BorderBrush = Widget.Vit(0.14), BorderThickness = new Thickness(1) };
        sok.TextChanged += delegate { Filtrera(); };
        PreviewKeyDown += delegate(object o, KeyEventArgs e)
        {
            if (e.Key == Key.Escape) { if (land != null) Lander(); else Close(); }
            else if (e.Key == Key.Enter && lista.SelectedItem != null) Valj((Rad)lista.SelectedItem);
            else if (e.Key == Key.Down || e.Key == Key.Up)
            {
                lista.SelectedIndex = Math.Max(0, Math.Min(lista.Items.Count - 1, lista.SelectedIndex + (e.Key == Key.Down ? 1 : -1)));
                if (lista.SelectedItem != null) lista.ScrollIntoView(lista.SelectedItem);
            }
            else return;
            e.Handled = true;
        };
        var alla = World.Load();
        lander = L.Sort(alla.Select(c => new Rad { Text = c.Name, Find = c.Find, Value = c }), r => r.Text);
        try
        {
            var har = alla.FirstOrDefault(c => c.Code == new RegionInfo(CultureInfo.CurrentCulture.Name).TwoLetterISORegionName);
            if (har != null) lander.Insert(0, new Rad { Text = har.Name, Sub = L.T("Near you"), Find = "\0", Value = har });
        }
        catch (ArgumentException) { }
        Lander();
    }

    void Lander() { land = null; bak.Visibility = Visibility.Collapsed; Sida(L.T("Choose a country"), L.T("Search country"), lander); }

    void Sida(string titel, string hint, List<Rad> r) { rubrik.Text = titel; hjalp.Text = hint; rader = r; sok.Text = ""; Filtrera(); sok.Focus(); }

    void Filtrera()
    {
        hjalp.Visibility = sok.Text == "" ? Visibility.Visible : Visibility.Collapsed;
        var q = World.Plain(sok.Text.Trim());
        var r = rader.Where(x => World.Match(x.Find, q)).ToList();
        lista.ItemsSource = r;
        tomt.Visibility = r.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        if (r.Count > 0) { lista.SelectedIndex = q == "" ? -1 : 0; lista.ScrollIntoView(r[0]); }
    }

    void Valj(Rad r)
    {
        var c = r.Value as Country;
        if (c == null) { klar(land, (City)r.Value); Close(); return; }
        land = c;
        bak.Visibility = Visibility.Visible;
        Sida(c.Name, L.T("Search city"), L.Sort(c.Cities.Select(t => new Rad { Text = t.Label, Find = t.Find, Value = t }), x => x.Text));
    }

    protected override void OnActivated(EventArgs e) { base.OnActivated(e); sok.Focus(); }
}
