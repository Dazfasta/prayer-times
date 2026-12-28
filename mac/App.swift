// Prayer Times for macOS: the next prayer in the menu bar. Times are worked out on the Mac (Times.swift).
import AppKit
import SwiftUI
import UserNotifications

let gron = Color(red: 126/255, green: 226/255, blue: 176/255)

let store = UserDefaults.standard
/// The words come from data/lang.txt: a line that begins with @ for each language, then its words in the same order as in English.
enum L {
    static let all: [[String]] = {
        var out = [[String]]()
        for l in text("lang") { if l.hasPrefix("@") { out.append([String(l.dropFirst())]) } else { out[out.count - 1].append(String(l)) } }
        return out
    }()
    static var head = all[0][0].split(separator: "|").map(String.init), words = [String: String]()
    static var code: String { head[0] }
    static var rtl: Bool { head[2] == "rtl" }
    static func use(_ want: String?) {
        var c = want ?? String((Locale.preferredLanguages.first ?? "en").split(separator: "-")[0])
        if c == "hr" { c = "bs" }
        let b = all.first { $0[0].hasPrefix(c + "|") } ?? all[0]
        head = b[0].split(separator: "|").map(String.init); words = [:]
        for i in 1..<b.count { words[all[0][i]] = b[i] }
    }
    static func date(_ d: DateComponents) -> String {
        var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "UTC")!
        let w = c.component(.weekday, from: c.date(from: d)!)
        let days = head[6].split(separator: ",").map(String.init), months = head[7].split(separator: ",").map(String.init)
        return fill(head[5], [days[(w + 5) % 7], String(d.day!), months[d.month! - 1]])
    }
    static func clock(_ h: Int, _ m: Int, _ h12: Bool) -> String {
        let mm = String(format: "%02d", m)
        if !h12 { return String(format: "%02d:", h) + mm }
        let half = head[h < 12 ? 3 : 4], t = "\((h + 11) % 12 + 1):" + mm
        return code == "zh" ? half + t : t + " " + half
    }
    /// Sorted for the language. Names only known in Latin letters come last in other alphabets.
    static func before(_ a: String, _ b: String) -> Bool {
        if ["ar", "fa", "ur", "ru", "hi", "bn", "zh"].contains(code) {
            let x = (a.unicodeScalars.first?.value ?? 0) < 0x370, y = (b.unicodeScalars.first?.value ?? 0) < 0x370
            if x != y { return y }
        }
        return a.compare(b, options: .caseInsensitive, locale: Locale(identifier: code)) == .orderedAscending
    }
}
func fill(_ s: String, _ a: [String]) -> String {
    var r = s
    for (i, x) in a.enumerated() { r = r.replacingOccurrences(of: "{\(i)}", with: x) }
    return r
}
func T(_ s: String, _ a: String...) -> String { fill(L.words[s] ?? s, a) }

final class Tider: ObservableObject {
    static let shared = Tider()
    @Published var city: City? = store.data(forKey: "city").flatMap { try? JSONDecoder().decode(City.self, from: $0) }
    @Published var nu = Date()
    @Published var puls = -1                                 // the prayer that has just begun
    @Published var idag: DayTimes?
    @Published var fresh: String?                            // a newer version on GitHub
    @Published var step: Double?                             // how much of it is here
    @Published var svar = ""
    @Published var rev = 0                                   // redraw after a new language
    var imorgon: DayTimes?, minut = -1, sagt = Date().timeIntervalSince1970, fore = Date().timeIntervalSince1970, letat = Date.distantPast
    var tz: TimeZone { city.flatMap { TimeZone(identifier: $0.tz) } ?? .current }
    var h12: Bool { get { store.bool(forKey: "h12") } set { store.set(newValue, forKey: "h12"); om() } }
    var remind: Bool { get { store.bool(forKey: "remind") } set { store.set(newValue, forKey: "remind"); om(); fraga() } }
    var borjar: Bool { get { store.object(forKey: "start") as? Bool ?? true } set { store.set(newValue, forKey: "start"); om() } }        // told when it begins
    var sager: Bool { remind && (borjar || !innan.isEmpty) }                // the bell is faint when nothing will be told
    static func flytta() {                                   // from when the alarm and the notification were two choices
        if store.object(forKey: "start") != nil { return }
        let bor = store.bool(forKey: "remind") || store.bool(forKey: "sound"), innan = !(store.array(forKey: "before") ?? []).isEmpty
        store.set(bor || !innan, forKey: "start"); if bor || innan { store.set(true, forKey: "remind") }
        store.removeObject(forKey: "sound")
    }
    var metod: String { get { store.string(forKey: "method") ?? "auto" } set { store.set(newValue, forKey: "method"); om() } }
    var hanafi: Bool { get { store.object(forKey: "hanafi") as? Bool ?? city?.hanafi ?? false } set { store.set(newValue, forKey: "hanafi"); om() } }
    func om() { minut = -1; rev += 1; tick() }
    func byt(_ c: City) { city = c; store.set(try? JSONEncoder().encode(c), forKey: "city"); puls = -1; sagt = Date().timeIntervalSince1970; om() }
    func sprak(_ kod: String?) { if let k = kod { store.set(k, forKey: "lang") } else { store.removeObject(forKey: "lang") }; L.use(kod); stadPaSprak(); om() }
    /// The chosen city's name follows the language.
    func stadPaSprak() {
        guard var c = city, c.lang != L.code else { return }
        for l in world().0 where l.cities.contains(where: { $0.contains(";\(c.lat);\(c.lon);") }) {
            if let p = places(l).first(where: { Double($0.p[1]) == c.lat && Double($0.p[2]) == c.lon }) { c.name = p.name }
        }
        c.lang = L.code; city = c; store.set(try? JSONEncoder().encode(c), forKey: "city")
    }

    func klocka(_ t: Double) -> String {
        var c = Calendar(identifier: .gregorian); c.timeZone = tz
        let d = c.dateComponents([.hour, .minute], from: Date(timeIntervalSince1970: t))
        return L.clock(d.hour!, d.minute!, h12)
    }
    func rakna() {
        guard let c = city else { idag = nil; return }
        var cal = Calendar(identifier: .gregorian); cal.timeZone = tz
        let me = method(metod == "auto" ? c.method : metod), noon = cal.date(bySettingHour: 12, minute: 0, second: 0, of: nu)!
        let dag = { (n: Int) in times(cal.dateComponents([.year, .month, .day], from: cal.date(byAdding: .day, value: n, to: noon)!), c.lat, c.lon, self.tz, me, self.hanafi) }
        let fore = dag(-1), i = dag(0)
        // on light nights Isha can be after midnight: stay on that day until it has begun
        if nu.timeIntervalSince1970 < fore.t[5] { idag = fore; imorgon = i } else { idag = i; imorgon = dag(1) }
    }
    /// the next prayer: (index, time, tomorrow)
    var nasta: (Int, Double, Bool)? {
        guard let d = idag, let m = imorgon else { return nil }
        if let n = d.t.firstIndex(where: { $0 > nu.timeIntervalSince1970 }) { return (n, d.t[n], false) }
        return (0, m.t[0], true)
    }
    var kvar: String {
        guard let n = nasta else { return "--:--:--" }
        let s = max(0, Int(n.1 - Date().timeIntervalSince1970))
        return String(format: "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    }
    var datum: String {
        guard let d = idag else { return "" }
        let s = L.date(d.day)
        return tz.secondsFromGMT(for: nu) == TimeZone.current.secondsFromGMT(for: nu) ? s : s + " · " + klocka(nu.timeIntervalSince1970)
    }

    func tick() {
        nu = Date()
        let s = nu.timeIntervalSince1970
        if minut != Int(s / 60) { minut = Int(s / 60); rakna() }          // the sums only once a minute
        if let d = idag {
            for n in 0..<6 where n != 1 && s >= d.t[n] && s - d.t[n] < 90 && sagt < d.t[n] { sagt = s; annonsera(n) }
            snart(s)
            if puls >= 0, s < d.t[puls] || s - d.t[puls] > 600, !CommandLine.arguments.contains("--testa") { puls = -1 }
        }
        if nu.timeIntervalSince(letat) > 6 * 3600 { leta(false) }
        Meny.shared.uppdatera()
    }

    // the clock: closed, the app sleeps until the next whole minute (or prayer). Open, it wakes once a second for the countdown
    private var timer: Timer?
    func plan() {
        timer?.invalidate()
        let s = Date().timeIntervalSince1970, open = Meny.shared.visas
        var at = open ? floor(s) + 1 : (floor(s / 60) + 1) * 60
        if let n = nasta { let b = n.1; if b > s { at = min(at, b) } }
        let t = Timer(fire: Date(timeIntervalSince1970: at + 0.02), interval: 0, repeats: false) { _ in Tider.shared.slag() }
        t.tolerance = open ? 0.05 : 0.5
        RunLoop.main.add(t, forMode: .default); timer = t
    }
    func slag() {
        let s = Date().timeIntervalSince1970
        if Int(s / 60) != Int(nu.timeIntervalSince1970 / 60) || nasta.map({ $0.1 <= s }) ?? false { tick() }
        if Meny.shared.visas { Sekund.shared.n += 1; Meny.shared.storlek() }
        plan()
    }
    /// Sleep, a new time or a new time zone: look at the clock again at once.
    func lyssna() {
        NSWorkspace.shared.notificationCenter.addObserver(forName: NSWorkspace.didWakeNotification, object: nil, queue: .main) { _ in Tider.shared.om_() }
        for n in [Notification.Name.NSSystemClockDidChange, .NSSystemTimeZoneDidChange] { NotificationCenter.default.addObserver(forName: n, object: nil, queue: .main) { _ in Tider.shared.om_() } }
    }
    func om_() { minut = -1; tick(); plan() }
    // told a while before each prayer: as many minutes as you like, and more than once
    static func minuter(_ s: String) -> [Int] {
        let d = String(s.map { c in c.wholeNumberValue.map { Character(String($0 % 10)) } ?? " " })
        return Array(Set(d.split(separator: " ").filter { $0.count < 4 }.compactMap { Int($0) }.filter { $0 > 0 && $0 <= 180 }).sorted(by: >).prefix(5))
    }
    var innan: [Int] { get { store.array(forKey: "before") as? [Int] ?? [] } set { store.set(newValue, forKey: "before"); om(); plan(); fraga() } }
    var framme: [(Int, Double)] {                            // the prayers ahead (sunrise is not one), and tomorrow's first
        guard let d = idag, let m = imorgon else { return [] }
        return (0..<6).filter { $0 != 1 }.map { ($0, d.t[$0]) } + [(0, m.t[0])]
    }
    func snart(_ s: Double) {
        if remind { for (n, t) in framme { for m in innan {
            let vid = t - Double(m * 60)
            if fore < vid, vid <= s, s - vid < 90 { notis(T("{0} in {1} min", T(PRAYERS[n]), String(m)), (city?.name ?? "") + ", " + klocka(t)) }
        } } }
        fore = s
    }
    func innanRuta() {
        let a = NSAlert(); a.messageText = T("Reminder before each prayer"); a.informativeText = T("Minutes before, for example 10, 5. Leave it empty for none.")
        let f = NSTextField(frame: NSRect(x: 0, y: 0, width: 220, height: 24)); f.stringValue = innan.map(String.init).joined(separator: ", "); a.accessoryView = f
        a.addButton(withTitle: T("Save")); a.addButton(withTitle: T("Close")); a.window.initialFirstResponder = f
        NSApp.activate(ignoringOtherApps: true)
        if a.runModal() == .alertFirstButtonReturn { innan = Tider.minuter(f.stringValue) }
    }
    // the system can have notifications turned off for the app: say so in the menu, and open the right page
    @Published var nekad = false
    func kollaNotiser() {
        UNUserNotificationCenter.current().getNotificationSettings { s in
            let n = s.authorizationStatus == .denied
            DispatchQueue.main.async { if Tider.shared.nekad != n { Tider.shared.nekad = n } }
        }
    }
    func fraga() {                                           // the Mac only asks once somebody wants notifications
        if remind { UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in Tider.shared.kollaNotiser() } }
    }
    func slaPa() { NSWorkspace.shared.open(URL(string: "x-apple.systempreferences:com.apple.Notifications-Settings.extension?id=io.github.dazfasta.PrayerTimes")!) }
    func notis(_ rubrik: String, _ text: String) {
        let c = UNMutableNotificationContent(); c.title = rubrik; c.body = text; c.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: UUID().uuidString, content: c, trigger: nil))
    }
    func annonsera(_ n: Int) {
        puls = n
        if remind && borjar { notis(T("It is time for {0}", T(PRAYERS[n])), city?.name ?? "") }
    }

    // updates: looks by itself, installs when asked to
    func leta(_ svara: Bool) {
        letat = nu; if svara { svar = T("Looking…") }
        Updater.newest { v, ok in
            self.fresh = v
            if svara { self.svar = v != nil ? "" : T(ok ? "You have the latest version" : "No answer. Check your internet."); DispatchQueue.main.asyncAfter(deadline: .now() + 6) { self.svar = "" } }
        }
    }
    func uppdatera() {
        guard let v = fresh, step == nil else { return }
        step = 0; svar = ""
        Updater.install(v, { self.step = $0 }) { e in if let e = e { self.step = nil; self.svar = e } else { NSApp.terminate(nil) } }
    }
}

/// The countdown is a view of its own: once a second only these digits are drawn again, not the whole panel.
final class Sekund: ObservableObject { static let shared = Sekund(); @Published var n = 0 }
struct Nedrakning: View {
    @ObservedObject var s = Sekund.shared
    var body: some View { Text(Tider.shared.kvar).font(.system(size: 32, weight: .bold)).monospacedDigit().foregroundStyle(gron) }
}

// The bell: one notification, when a prayer begins and as many minutes before as you like. The same on every system.
final class Klocka: ObservableObject {
    static let shared = Klocka()
    @Published var oppen = false
    @Published var visar = false
    func prova() {
        if visar { return }
        visar = true; let t = Tider.shared
        t.notis(T("{0} in {1} min", T("Asr"), String(t.innan.first ?? 10)), t.city?.name ?? "")
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { self.visar = false }
    }
}
struct KlockVy: View {
    @ObservedObject var t = Tider.shared
    @ObservedObject var k = Klocka.shared
    var body: some View {
        let pa = t.remind
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                Button { k.prova() } label: {
                    Image(systemName: "play.fill").font(.system(size: 10)).foregroundStyle(k.visar ? Color(red: 18/255, green: 48/255, blue: 31/255) : .white.opacity(0.85))
                        .frame(width: 26, height: 26).background(Circle().fill(k.visar ? gron : .white.opacity(0.12))).contentShape(Circle())
                }.buttonStyle(.plain).help(T("Listen")).animation(.easeInOut(duration: 0.2), value: k.visar)
                Text(T("Notification")).font(.system(size: 14)); Spacer()
                Toggle("", isOn: Binding(get: { t.remind }, set: { t.remind = $0 })).toggleStyle(.switch).labelsHidden().controlSize(.small).tint(Color(red: 53/255, green: 132/255, blue: 228/255))
            }
            if t.nekad && pa { Button { t.slaPa() } label: { Label(T("Turn on notifications") + "…", systemImage: "exclamationmark.triangle.fill").font(.system(size: 13, weight: .medium)).foregroundStyle(.yellow).fixedSize(horizontal: false, vertical: true) }.buttonStyle(.plain) }
            Rectangle().fill(.white.opacity(0.14)).frame(height: 1)
            VStack(alignment: .leading, spacing: 8) {
                val(T("When it begins"), t.borjar) { t.borjar.toggle() }
                ForEach(Array(Set([5, 10, 15, 30] + t.innan)).sorted(), id: \.self) { m in
                    val(T("{0} minutes before", String(m)), t.innan.contains(m)) { t.innan = t.innan.contains(m) ? t.innan.filter { $0 != m } : Array((t.innan + [m]).sorted(by: >).prefix(5)) }
                }
            }.opacity(pa ? 1 : 0.45).disabled(!pa).animation(.easeInOut(duration: 0.15), value: pa)
            Button { t.innanRuta() } label: { HStack { Text(T("Your own time") + "…").font(.system(size: 13)).foregroundStyle(.white.opacity(0.6)); Spacer() }.padding(.horizontal, 10).padding(.vertical, 6).background(RoundedRectangle(cornerRadius: 7).fill(.white.opacity(0.1))).contentShape(Rectangle()) }.buttonStyle(.plain)
        }
        .padding(12).background(RoundedRectangle(cornerRadius: 12).fill(.black.opacity(0.28))).overlay(RoundedRectangle(cornerRadius: 12).stroke(.white.opacity(0.1), lineWidth: 1))
    }
    func val(_ namn: String, _ pa: Bool, _ byt: @escaping () -> Void) -> some View {
        Button(action: byt) {
            HStack(spacing: 8) { Image(systemName: "checkmark").font(.system(size: 11, weight: .bold)).opacity(pa ? 1 : 0).frame(width: 16); Text(namn).font(.system(size: 14)).fixedSize(horizontal: false, vertical: true); Spacer() }.contentShape(Rectangle())
        }.buttonStyle(.plain)
    }
}

struct Ruta: View {
    @ObservedObject var t = Tider.shared
    @ObservedObject var p2 = Klocka.shared
    @ObservedObject var p = Pulsar.shared
    var body: some View {
        let nasta = t.nasta, s = t.nu.timeIntervalSince1970
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Button { Valjare.shared.visa() } label: { HStack(spacing: 5) { Text(t.city?.name ?? T("Choose a city")).font(.system(size: 16, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7); Image(systemName: "chevron.down").font(.system(size: 10, weight: .bold)) }.contentShape(Rectangle()) }
                    .buttonStyle(.plain).help(T("Choose a city"))
                Spacer()
                Button { p2.oppen.toggle(); DispatchQueue.main.async { Meny.shared.storlek() } } label: {
                    Image(systemName: t.sager ? "bell" : "bell.slash").foregroundStyle(.white.opacity(p2.oppen ? 1 : 0.75)).frame(width: 20, height: 20).contentShape(Rectangle())
                }.buttonStyle(.plain).help(T("Notification"))
                Menu {
                    Menu(T("Method")) {
                        val(T("Automatic ({0})", method(t.city?.method ?? "mwl").name), t.metod == "auto") { t.metod = "auto" }
                        ForEach(METHODS, id: \.id) { m in val(m.name, t.metod == m.id) { t.metod = m.id } }
                    }
                    Toggle(T("Later Asr (Hanafi)"), isOn: Binding(get: { t.hanafi }, set: { t.hanafi = $0 }))
                    Toggle(T("12-hour clock"), isOn: Binding(get: { t.h12 }, set: { t.h12 = $0 }))
                    Toggle(T("Start at login"), isOn: Binding(get: { Inlogg.pa }, set: { Inlogg.pa = $0; t.om() }))
                    Menu(T("Language")) {
                        val(T("Automatic"), store.string(forKey: "lang") == nil) { t.sprak(nil) }
                        ForEach(L.all, id: \.[0]) { b in let h = b[0].split(separator: "|").map(String.init); val(h[1], store.string(forKey: "lang") == h[0]) { t.sprak(h[0]) } }
                    }
                    Divider()
                    Button(T("Check for updates") + " (\(VERSION))") { t.leta(true) }
                    Button("♥ " + T("Donate")) { NSWorkspace.shared.open(URL(string: "https://ko-fi.com/dazfasta")!) }
                    Button(T("Quit")) { NSApp.terminate(nil) }
                } label: { Image(systemName: "ellipsis.circle") }.menuStyle(.borderlessButton).fixedSize().help(T("Settings"))
            }
            if p2.oppen { KlockVy() }
            Text(t.datum).font(.system(size: 13)).foregroundStyle(.white.opacity(0.6))
            if t.puls >= 0 {
                Text(T("It is time for {0}", T(PRAYERS[t.puls]))).font(.system(size: 15, weight: .bold)).foregroundStyle(gron)
            }
            VStack(spacing: 2) {
                ForEach(0..<6, id: \.self) { n in
                    let at = t.idag?.t[n] ?? .infinity
                    let passerad = at <= s
                    let arNasta = nasta.map { $0.0 == n && !$0.2 } ?? false
                    let pulsar = t.puls == n
                    HStack {
                        Text(T(PRAYERS[n])); Spacer(); Text(at.isFinite ? t.klocka(at) : "--:--").monospacedDigit()
                    }
                    .font(.system(size: 15, weight: arNasta || pulsar ? .bold : .regular))
                    .foregroundStyle(.white.opacity(passerad && !pulsar ? 0.45 : 1))
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 7).fill(Color(red: 46/255, green: 160/255, blue: 110/255).opacity(arNasta ? 0.35 : pulsar ? 0.25 + 0.35 * p.v : 0)))
                    .overlay(RoundedRectangle(cornerRadius: 7).stroke(gron.opacity(pulsar ? 0.4 + 0.6 * p.v : 0), lineWidth: 2))
                }
            }
            if t.idag?.near == true { Text(T("The sun does not rise or set there today, so the times follow the nearest place where it does.")).font(.system(size: 11)).foregroundStyle(.white.opacity(0.6)).fixedSize(horizontal: false, vertical: true) }
            if let n = nasta { Text(T(n.2 ? "Next: {0} tomorrow at {1}" : "Next: {0} at {1}", T(PRAYERS[n.0]), t.klocka(n.1))).font(.system(size: 14)).foregroundStyle(.white.opacity(0.7)) }
            Nedrakning()
            if let f = t.step { ProgressView(value: f) { Text(T("Downloading… {0} %", String(Int(f * 100)))).font(.system(size: 12)) }.tint(gron) }
            else if let v = t.fresh { HStack { Text(T("Version {0} is ready", v)).font(.system(size: 13, weight: .semibold)); Spacer(); Button(T("Update")) { t.uppdatera() }.buttonStyle(.borderedProminent).tint(Color(red: 46/255, green: 160/255, blue: 110/255)) } }
            if !t.svar.isEmpty { Text(t.svar).font(.system(size: 12)).foregroundStyle(.white.opacity(0.7)).fixedSize(horizontal: false, vertical: true) }
        }
        .padding(16).frame(width: 300)
        .environment(\.colorScheme, .dark).environment(\.layoutDirection, L.rtl ? .rightToLeft : .leftToRight)
    }
    @ViewBuilder func val(_ text: String, _ pa: Bool, _ gor: @escaping () -> Void) -> some View {
        Button(action: gor) { if pa { Label(text, systemImage: "checkmark") } else { Text(text) } }
    }
}

// Country first, then city, in a window of its own.
final class Lista: ObservableObject {
    struct Rad: Identifiable { let id: Int; let text, find, sub: String; let gor: () -> Void }
    @Published var titel = ""
    @Published var hint = ""
    @Published var q = ""
    @Published var land = false
    @Published var rader = [Rad]()
    private var lander = [Land](), zoner = [String]()
    var klar: () -> Void = {}
    var syns: [Rad] { let k = plain(q.trimmingCharacters(in: .whitespaces)); return rader.filter { matches($0.find, k) } }
    func hamta() { (lander, zoner) = world(); lander.sort { L.before($0.name, $1.name) }; visaLander() }
    func tom() { lander = []; zoner = []; rader = [] }
    func visaLander() {
        titel = T("Choose a country"); hint = T("Search country"); q = ""; land = false
        rader = lander.enumerated().map { i, l in Rad(id: i, text: l.name, find: key(l.name) + " " + plain(l.en) + " " + l.code.lowercased(), sub: "") { self.visa(l) } }
        if let r = Locale.current.region?.identifier, let l = lander.first(where: { $0.code == r }) { rader.insert(Rad(id: -1, text: l.name, find: "\0", sub: T("Near you")) { self.visa(l) }, at: 0) }
    }
    func visa(_ l: Land) {
        titel = l.name; hint = T("Search city"); q = ""; land = true
        let c = places(l).sorted { L.before($0.name, $1.name) }
        rader = c.enumerated().map { i, x in Rad(id: i, text: x.name, find: x.find, sub: "") {
            Tider.shared.byt(City(name: x.name, lat: Double(x.p[1])!, lon: Double(x.p[2])!, tz: self.zoner[Int(x.p[3])!], method: l.method, hanafi: l.hanafi, lang: L.code)); self.klar()
        } }
    }
}
struct ValjVy: View {
    @ObservedObject var l: Lista
    @FocusState var fokus: Bool
    var body: some View {
        let syns = l.syns
        VStack(spacing: 10) {
            HStack {
                if l.land { Button { l.visaLander() } label: { Image(systemName: "chevron.backward").font(.system(size: 14, weight: .bold)) }.buttonStyle(.plain).help(T("Back")).keyboardShortcut(.cancelAction) }
                Text(l.titel).font(.system(size: 16, weight: .bold)); Spacer()
            }
            HStack { Image(systemName: "magnifyingglass").foregroundStyle(.secondary); TextField(l.hint, text: $l.q).textFieldStyle(.plain).font(.system(size: 14)).focused($fokus).onSubmit { syns.first?.gor() } }
                .padding(8).background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 8))
            if syns.isEmpty { Text(T("Nothing found") + "\n" + T("Try another spelling, or a larger town nearby.")).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading); Spacer() }
            else {
                ScrollView { LazyVStack(spacing: 0) { ForEach(syns) { r in
                    Button(action: r.gor) { HStack { Text(r.text).font(.system(size: 14)); Spacer(); Text(r.sub).font(.system(size: 11)).foregroundStyle(.secondary) }.padding(.vertical, 8).padding(.horizontal, 8).contentShape(Rectangle()) }.buttonStyle(RadStil())
                } } }.id(l.titel)
            }
            if !l.land { Text(T("Times are calculated. Your mosque may differ by some minutes.") + " GeoNames (CC BY 4.0)").font(.system(size: 10)).foregroundStyle(.tertiary).frame(maxWidth: .infinity, alignment: .leading) }
        }
        .padding(16).frame(width: 380, height: 520).environment(\.colorScheme, .dark).environment(\.layoutDirection, L.rtl ? .rightToLeft : .leftToRight)
        .onAppear { fokus = true }.onChange(of: l.titel) { _ in fokus = true }
    }
}
struct RadStil: ButtonStyle {
    func makeBody(configuration c: Configuration) -> some View { Hover(pressed: c.isPressed) { c.label } }
    final class H: ObservableObject { @Published var pa = false }
    struct Hover<V: View>: View { let pressed: Bool; @ViewBuilder let label: () -> V; @StateObject var h = H()
        var body: some View { label().background(RoundedRectangle(cornerRadius: 7).fill(.white.opacity(pressed ? 0.2 : h.pa ? 0.1 : 0))).onHover { h.pa = $0 } } }
}
final class Valjare: NSObject, NSWindowDelegate {
    static let shared = Valjare()
    let lista = Lista()
    var win: NSWindow?
    func visa() {
        Tider.shared.kollaNotiser()
        Meny.shared.stang()
        if win == nil {
            lista.hamta(); lista.klar = { [weak self] in self?.win?.close(); if Meny.shared.item != nil { Meny.shared.visa() } }
            let w = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 380, height: 520), styleMask: [.titled, .closable, .fullSizeContentView], backing: .buffered, defer: false)
            w.title = T("Prayer Times"); w.titlebarAppearsTransparent = true; w.appearance = NSAppearance(named: .darkAqua); w.isReleasedWhenClosed = false
            w.contentView = NSHostingView(rootView: ValjVy(l: lista)); w.delegate = self; w.center(); win = w
        }
        NSApp.activate(ignoringOtherApps: true); win?.makeKeyAndOrderFront(nil)
    }
    func windowWillClose(_ n: Notification) { win = nil; DispatchQueue.main.async { self.lista.tom() } }      // gives the list's memory back
}

// Updates from GitHub.
enum Updater {
    static let repo = "Dazfasta/prayer-times", file = "PrayerTimes-macOS.zip"
    static func newest(_ done: @escaping (String?, Bool) -> Void) {
        var r = URLRequest(url: URL(string: "https://api.github.com/repos/\(repo)/releases/latest")!, timeoutInterval: 10); r.setValue("PrayerTimes", forHTTPHeaderField: "User-Agent")
        URLSession.shared.dataTask(with: r) { d, _, _ in
            let j = d.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }, tag = (j?["tag_name"] as? String).map { String($0.drop { $0 == "v" }) }
            let mac = (j?["assets"] as? [[String: Any]] ?? []).contains { $0["name"] as? String == file }          // no version for the Mac in it: nothing to fetch
            DispatchQueue.main.async { done(mac && tag.map { $0.compare(VERSION, options: .numeric) == .orderedDescending } == true ? tag : nil, tag != nil) }
        }.resume()
    }
    private static var watch: NSKeyValueObservation?
    /// Fetches the new app, checks it, and lets a small helper swap the two once this one has quit.
    static func install(_ v: String, _ step: @escaping (Double) -> Void, _ done: @escaping (String?) -> Void) {
        let fm = FileManager.default, app = Bundle.main.bundleURL, end = { (e: String?) in DispatchQueue.main.async { watch = nil; done(e) } }
        guard app.pathExtension == "app", fm.isWritableFile(atPath: app.deletingLastPathComponent().path), fm.isWritableFile(atPath: app.path) else { return end(T("Move Prayer Times to Applications, open it there and try again.")) }
        let task = URLSession.shared.downloadTask(with: URL(string: "https://github.com/\(repo)/releases/download/v\(v)/\(file)")!) { zip, resp, _ in
            let tmp = fm.temporaryDirectory.appendingPathComponent("prayer-times-update-" + UUID().uuidString)
            let run = { (tool: String, args: [String]) -> Bool in let p = Process(); p.executableURL = URL(fileURLWithPath: tool); p.arguments = args; p.standardError = FileHandle.nullDevice; do { try p.run() } catch { return false }; p.waitUntilExit(); return p.terminationStatus == 0 }
            let fail = T("The update failed. Nothing was changed.")
            guard let zip = zip, (resp as? HTTPURLResponse)?.statusCode == 200, (try? fm.createDirectory(at: tmp, withIntermediateDirectories: true)) != nil,
                  run("/usr/bin/ditto", ["-x", "-k", zip.path, tmp.path]) else { try? fm.removeItem(at: tmp); return end(fail) }
            let neu = tmp.appendingPathComponent("Prayer Times.app"), b = Bundle(url: neu)
            guard b?.bundleIdentifier == "io.github.dazfasta.PrayerTimes", b?.infoDictionary?["CFBundleShortVersionString"] as? String == v, run("/usr/bin/codesign", ["--verify", "--deep", neu.path]) else { try? fm.removeItem(at: tmp); return end(fail) }
            let q = { (s: String) in "'" + s.replacingOccurrences(of: "'", with: "'\\''") + "'" }, old = q(tmp.appendingPathComponent("old.app").path), here = q(app.path)
            let p = Process(); p.executableURL = URL(fileURLWithPath: "/bin/sh")
            p.arguments = ["-c", "while kill -0 \(ProcessInfo.processInfo.processIdentifier) 2>/dev/null; do sleep 0.2; done; if mv \(here) \(old); then mv \(q(neu.path)) \(here) || mv \(old) \(here); fi; open \(here); rm -rf \(q(tmp.path))"]
            do { try p.run(); end(nil) } catch { end(fail) }
        }
        watch = task.progress.observe(\.fractionCompleted) { p, _ in DispatchQueue.main.async { step(p.fractionCompleted) } }
        task.resume()
    }
}

final class Pulsar: ObservableObject {
    static let shared = Pulsar()
    @Published var v = 0.0
    var timer: Timer?
    func starta() {
        guard timer == nil else { return }
        timer = Timer.scheduledTimer(withTimeInterval: 1 / 30, repeats: true) { _ in
            Pulsar.shared.v = (sin(Date().timeIntervalSinceReferenceDate * 3) + 1) / 2
        }
    }
    func stoppa() { timer?.invalidate(); timer = nil }
}

enum Inlogg {
    static let plist = FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent("Library/LaunchAgents/io.github.dazfasta.PrayerTimes.plist")
    static var pa: Bool {
        get { FileManager.default.fileExists(atPath: plist.path) }
        set {
            if newValue {
                let d: NSDictionary = ["Label": "io.github.dazfasta.PrayerTimes", "ProgramArguments": [Bundle.main.executablePath!], "RunAtLoad": true, "ProcessType": "Interactive"]
                try? FileManager.default.createDirectory(at: plist.deletingLastPathComponent(), withIntermediateDirectories: true)
                d.write(to: plist, atomically: true)
            } else { try? FileManager.default.removeItem(at: plist) }
        }
    }
}

/// the thin rim lies on top of everything, so it must let every click through to the buttons under it
final class Ram: NSView { override func hitTest(_ p: NSPoint) -> NSView? { nil } }
final class Panel: NSPanel { override var canBecomeKey: Bool { true } }

final class Meny: NSObject, NSWindowDelegate {
    static let shared = Meny()
    var item: NSStatusItem!
    var panel: Panel!
    var monitor: Any?
    var ruta: NSView!           // the SwiftUI content (inside the glass)
    var visas = false            // true from the moment it starts opening until it starts closing
    func setup() {
        item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        item.button?.target = self; item.button?.action = #selector(klick)
        item.button?.sendAction(on: [.leftMouseDown, .rightMouseDown])
        #if compiler(>=6.4)
        if #available(macOS 27.0, *) { item.button?.action = nil; item.button?.target = nil; item.expandedInterfaceDelegate = self }
        #endif
        let img = NSImage(systemSymbolName: "moon.stars.fill", accessibilityDescription: "Prayer Times"); img?.isTemplate = true
        item.button?.image = img; item.button?.imagePosition = .imageLeading
        item.button?.font = NSFont.monospacedDigitSystemFont(ofSize: NSFont.systemFontSize, weight: .regular)
        let host = NSHostingView(rootView: Ruta())
        host.translatesAutoresizingMaskIntoConstraints = true
        host.wantsLayer = true; host.layer?.backgroundColor = .clear
        // Apple's own frosted look, like notifications: Liquid Glass on macOS 26+, blurred material before that
        let bakgrund: NSView
        if #available(macOS 26.0, *) {
            let g = NSGlassEffectView(); g.cornerRadius = 16; g.contentView = host
            bakgrund = g
        } else {
            let v = NSVisualEffectView(); v.material = .hudWindow; v.blendingMode = .behindWindow; v.state = .active
            v.wantsLayer = true; v.layer?.cornerRadius = 12; v.layer?.masksToBounds = true
            v.layer?.borderWidth = 1; v.layer?.borderColor = NSColor.white.withAlphaComponent(0.12).cgColor
            host.frame = v.bounds; host.autoresizingMask = [.width, .height]; v.addSubview(host)
            bakgrund = v
        }
        // container: glass + a hairline light rim on top (like notifications) that covers the glass's dark corner fringe
        let ram = Ram(); ram.wantsLayer = true
        ram.layer?.cornerRadius = 16; ram.layer?.cornerCurve = .circular
        ram.layer?.borderWidth = 1; ram.layer?.borderColor = NSColor.white.withAlphaComponent(0.16).cgColor
        let host_ = NSView(frame: NSRect(origin: .zero, size: host.fittingSize))
        // clip everything to the rounded shape: the glass draws a soft dark shadow just outside its edge
        host_.wantsLayer = true; host_.layer?.cornerRadius = 16; host_.layer?.cornerCurve = .circular; host_.layer?.masksToBounds = true
        for v in [bakgrund, ram] { v.frame = host_.bounds; v.autoresizingMask = [.width, .height]; host_.addSubview(v) }
        panel = Panel(contentRect: NSRect(origin: .zero, size: host.fittingSize), styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: false)
        self.ruta = host
        panel.contentView = host_; panel.isOpaque = false; panel.backgroundColor = .clear
        // the glass draws its own edge and depth; a window shadow here shows up as a dark line around the rounded corners
        panel.hasShadow = false
        panel.level = .popUpMenu; panel.delegate = self; panel.appearance = NSAppearance(named: .darkAqua)
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary]
        panel.animationBehavior = .none                      // we glide it ourselves
    }
    @objc func klick() { visas ? stang() : visa() }
    func visa() {
        Tider.shared.kollaNotiser()
        guard let b = item.button, let w = b.window else { return }
        visas = true
        Tider.shared.tick(); Tider.shared.plan()
        let r = w.convertToScreen(b.convert(b.bounds, to: nil))
        let size = ruta.fittingSize
        let skarm = w.screen?.visibleFrame ?? NSScreen.main!.visibleFrame
        let x = min(max(r.midX - size.width / 2, skarm.minX + 8), skarm.maxX - size.width - 8)
        let mal = NSRect(x: x.rounded(), y: (r.minY - size.height - 6).rounded(), width: size.width.rounded(.up), height: size.height.rounded(.up))
        // start a little higher, smaller and transparent, then glide into place
        if !panel.isVisible { panel.alphaValue = 0; panel.setFrame(mal.offsetBy(dx: 0, dy: 10), display: true) }
        panel.contentView?.layer?.setAffineTransform(CGAffineTransform(scaleX: 0.97, y: 0.97))
        panel.makeKeyAndOrderFront(nil)
        if !agent { b.highlight(true) }
        NSAnimationContext.runAnimationGroup { c in
            c.duration = 0.22; c.timingFunction = CAMediaTimingFunction(controlPoints: 0.2, 0.9, 0.3, 1)
            panel.animator().alphaValue = 1
            panel.animator().setFrame(mal, display: true)
        }
        let sk = CABasicAnimation(keyPath: "transform.scale"); sk.fromValue = 0.97; sk.toValue = 1; sk.duration = 0.22
        sk.timingFunction = CAMediaTimingFunction(controlPoints: 0.2, 0.9, 0.3, 1)
        panel.contentView?.layer?.setAffineTransform(.identity); panel.contentView?.layer?.add(sk, forKey: "in")
        if monitor == nil {
            monitor = NSEvent.addGlobalMonitorForEvents(matching: [.leftMouseDown, .rightMouseDown]) { _ in
                // a click on our own menu bar text is handled by klick(), not here
                if let b = Meny.shared.item.button, let w = b.window, w.convertToScreen(b.convert(b.bounds, to: nil)).contains(NSEvent.mouseLocation) { return }
                Meny.shared.stang()
            }
        }
    }
    /// From macOS 27 the menu bar belongs to the system: it says when the item is opened and must be told when the panel closes.
    var agent: Bool {
        #if compiler(>=6.4)
        if #available(macOS 27.0, *) { return true }
        #endif
        return false
    }
    func stang() {
        guard visas else { return }
        #if compiler(>=6.4)
        if #available(macOS 27.0, *), let s = item.expandedInterfaceSession { s.cancel() }          // comes back through didEnd, which closes it
        #endif
        guard visas else { return }
        visas = false
        if !agent { item.button?.highlight(false) }
        Pulsar.shared.stoppa(); Tider.shared.plan()
        if let m = monitor { NSEvent.removeMonitor(m); monitor = nil }
        let fran = panel.frame
        NSAnimationContext.runAnimationGroup({ c in
            c.duration = 0.16; c.timingFunction = CAMediaTimingFunction(name: .easeIn)
            panel.animator().alphaValue = 0
            panel.animator().setFrame(fran.offsetBy(dx: 0, dy: 8), display: true)
        }, completionHandler: {
            if !Meny.shared.visas { Meny.shared.panel.orderOut(nil); Meny.shared.panel.setFrame(fran, display: false) }
        })
    }
    func storlek() {
        if visas && panel.alphaValue == 1, let v = ruta, abs(v.fittingSize.height - panel.frame.height) > 1 {
            var f = panel.frame; f.origin.y += f.height - v.fittingSize.height; f.size = v.fittingSize; panel.setFrame(f, display: true)
        }
    }
    func uppdatera() {
        let t = Tider.shared
        let text = t.puls >= 0 ? " " + T("{0} now", T(PRAYERS[t.puls])) : t.nasta.map { " \(T(PRAYERS[$0.0])) \(String(t.kvar.dropLast(3)))" } ?? " " + T("Prayer Times")
        if item.button?.title != text { item.button?.title = text }
        let farg = t.puls >= 0 ? NSColor(red: 126/255, green: 226/255, blue: 176/255, alpha: 1) : nil
        if item.button?.contentTintColor != farg { item.button?.contentTintColor = farg }
        if t.puls >= 0 && visas { Pulsar.shared.starta() } else { Pulsar.shared.stoppa() }
        storlek()
    }
}

#if compiler(>=6.4)
@available(macOS 27.0, *)
extension Meny: NSStatusItemExpandedInterfaceDelegate {
    func statusItem(_ statusItem: NSStatusItem, didBegin session: NSStatusItemExpandedInterfaceSession) { visa() }
    func statusItemDidEndExpandedInterfaceSession(_ statusItem: NSStatusItem, animated: Bool) { stang() }
}
#endif

final class App: NSObject, NSApplicationDelegate {
    func applicationDidFinishLaunching(_ n: Notification) {
        Tider.flytta(); Tider.shared.fraga()
        Meny.shared.setup()
        let t = Tider.shared; t.stadPaSprak(); t.tick()
        t.lyssna(); t.plan()
        if store.object(forKey: "started") == nil { store.set(true, forKey: "started"); Inlogg.pa = true }
        else if Inlogg.pa { Inlogg.pa = true }                 // the app may have been moved
        if t.city == nil { Valjare.shared.visa() }
        let a = CommandLine.arguments
        if let i = a.firstIndex(of: "--testa"), i + 1 < a.count, let n = PRAYERS.firstIndex(of: a[i + 1]) { DispatchQueue.main.asyncAfter(deadline: .now() + 2) { t.annonsera(n); Meny.shared.visa() } }
    }
    func applicationShouldHandleReopen(_ a: NSApplication, hasVisibleWindows: Bool) -> Bool { Tider.shared.city == nil ? Valjare.shared.visa() : Meny.shared.visa(); return false }
}

/// Pictures of the panel and the list, drawn without a screen: used by tests.
func bilder(_ mapp: String) {
    func spara<V: View>(_ v: V, _ namn: String, _ size: NSSize? = nil) {
        let h = NSHostingView(rootView: v.background(Color(red: 24/255, green: 28/255, blue: 36/255))); h.appearance = NSAppearance(named: .darkAqua)
        let w = NSWindow(contentRect: NSRect(origin: .zero, size: size ?? h.fittingSize), styleMask: [.borderless], backing: .buffered, defer: false)
        w.contentView = h; h.layoutSubtreeIfNeeded(); RunLoop.main.run(until: Date().addingTimeInterval(0.6))
        if let r = h.bitmapImageRepForCachingDisplay(in: h.bounds) { h.cacheDisplay(in: h.bounds, to: r); try? r.representation(using: .png, properties: [:])?.write(to: URL(fileURLWithPath: mapp + "/" + namn + ".png")) }
    }
    let t = Tider.shared, l = Lista()
    func stad(_ kod: String, _ namn: String) { let (lander, zoner) = world(), s = lander.first { $0.code == kod }!, x = places(s).first { $0.p[0] == namn }!
        t.city = City(name: x.name, lat: Double(x.p[1])!, lon: Double(x.p[2])!, tz: zoner[Int(x.p[3])!], method: s.method, hanafi: s.hanafi, lang: L.code); t.nu = Date(); t.rakna() }
    func land(_ kod: String) { l.visa(world().0.first { $0.code == kod }!) }
    L.use("en"); stad("SA", "Makkah"); spara(Ruta(), "makkah"); t.puls = 3; t.fresh = "9.0.0"; spara(Ruta(), "now"); t.puls = -1; t.fresh = nil
    L.use("sv"); stad("SE", "Kiruna"); spara(Ruta(), "kiruna")
    l.hamta(); spara(ValjVy(l: l), "countries"); land("SE"); spara(ValjVy(l: l), "cities"); l.q = "gothen"; spara(ValjVy(l: l), "search"); l.q = "zzz"; spara(ValjVy(l: l), "none")
    l.q = "gothen"; print("search gothen:", l.syns.map(\.text))
    L.use("ar"); stad("SA", "Makkah"); spara(Ruta(), "ar"); l.hamta(); spara(ValjVy(l: l), "ar-countries"); land("SA"); spara(ValjVy(l: l), "ar-cities")
    l.q = "رياض"; spara(ValjVy(l: l), "ar-search"); print("search riyadh in Arabic:", l.syns.map(\.text))
    for c in ["ur", "hi", "bn", "zh", "ru", "tr"] { L.use(c); stad("SA", "Makkah"); spara(Ruta(), "l-" + c) }
    print("pictures done")
}

@main enum Main {
    static func main() {
        let a = CommandLine.arguments
        if a.count > 2, a[1] == "--check" { exit(check(a[2])) }
        L.use(store.string(forKey: "lang"))
        let app = NSApplication.shared; app.setActivationPolicy(.accessory)
        if a.count > 2, a[1] == "--pictures" { Klocka.shared.oppen = a.contains("--bell"); bilder(a[2]); exit(0) }
        let me = ProcessInfo.processInfo.processIdentifier
        if NSRunningApplication.runningApplications(withBundleIdentifier: "io.github.dazfasta.PrayerTimes").contains(where: { $0.processIdentifier != me }) { return }
        let d = App(); app.delegate = d; app.run()
    }
}
