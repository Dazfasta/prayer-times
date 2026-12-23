// Prayer Times for macOS: the next prayer in the menu bar. Times are worked out on the Mac (Times.swift).
import AppKit
import SwiftUI
import UserNotifications

let gron = Color(red: 126/255, green: 226/255, blue: 176/255)

let SV = ["Prayer Times": "Bönetider", "Sunrise": "Soluppgång", "Dhuhr": "Duhur", "Isha": "Ishâ", "Next: {0} at {1}": "Nästa: {0} kl {1}",
    "Next: {0} tomorrow at {1}": "Nästa: {0} i morgon kl {1}", "It is time for {0}": "Det är dags för {0}", "Choose a country": "Välj land", "Choose a city": "Välj stad",
    "Search country": "Sök land", "Search city": "Sök stad", "Nothing found. Try another spelling, or a larger town nearby.": "Hittade inget. Prova en annan stavning eller en större stad i närheten.",
    "Near you": "Nära dig", "Settings": "Inställningar", "Method": "Beräkningsmetod", "Automatic ({0})": "Automatisk ({0})", "Later Asr (Hanafi)": "Senare Asr (hanafi)",
    "12-hour clock": "12-timmarsklocka", "Start at login": "Starta vid inloggning", "Reminder at each prayer": "Påminnelse vid varje bön", "Quit Prayer Times": "Avsluta Bönetider", "Back": "Tillbaka", "{0} now": "{0} nu",
    "Version {0} is ready": "Version {0} finns", "Update": "Uppdatera", "Downloading… {0} %": "Laddar ner… {0} %", "The update failed. Nothing was changed.": "Uppdateringen gick inte. Inget är ändrat.",
    "Move Prayer Times to Applications, open it there and try again.": "Flytta Prayer Times till Program, öppna den där och försök igen.",
    "Check for updates": "Sök efter uppdateringar", "You have the latest version": "Du har den senaste versionen", "No answer. Check your internet.": "Inget svar. Kolla ditt internet.", "Looking…": "Letar…",
    "Times are calculated. Your mosque may differ by some minutes.": "Tiderna är uträknade. Din moské kan skilja några minuter.",
    "The sun does not rise or set there today, so the times follow the nearest place where it does.": "Solen går inte upp eller ner där i dag, så tiderna följer närmaste plats där den gör det."]
let store = UserDefaults.standard
var swedish = (store.string(forKey: "lang") ?? (Locale.preferredLanguages.first?.hasPrefix("sv") == true ? "sv" : "en")) == "sv"
func T(_ s: String, _ a: String...) -> String {
    var r = swedish ? SV[s] ?? s : s
    for (i, x) in a.enumerated() { r = r.replacingOccurrences(of: "{\(i)}", with: x) }
    return r
}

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
    var imorgon: DayTimes?, minut = -1, sagt = Date().timeIntervalSince1970, letat = Date.distantPast
    var tz: TimeZone { city.flatMap { TimeZone(identifier: $0.tz) } ?? .current }
    var h12: Bool { get { store.bool(forKey: "h12") } set { store.set(newValue, forKey: "h12"); om() } }
    var remind: Bool { get { store.object(forKey: "remind") as? Bool ?? true } set { store.set(newValue, forKey: "remind"); om() } }
    var metod: String { get { store.string(forKey: "method") ?? "auto" } set { store.set(newValue, forKey: "method"); om() } }
    var hanafi: Bool { get { store.object(forKey: "hanafi") as? Bool ?? city?.hanafi ?? false } set { store.set(newValue, forKey: "hanafi"); om() } }
    func om() { minut = -1; rev += 1; tick() }
    func byt(_ c: City) { city = c; store.set(try? JSONEncoder().encode(c), forKey: "city"); puls = -1; sagt = Date().timeIntervalSince1970; om() }
    func sprak() { swedish.toggle(); store.set(swedish ? "sv" : "en", forKey: "lang"); om() }

    func klocka(_ t: Double) -> String {
        var c = Calendar(identifier: .gregorian); c.timeZone = tz
        let d = c.dateComponents([.hour, .minute], from: Date(timeIntervalSince1970: t)), h = d.hour!, m = String(format: "%02d", d.minute!)
        return h12 ? "\((h + 11) % 12 + 1):\(m) \(h < 12 ? "AM" : "PM")" : String(format: "%02d:", h) + m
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
        let s = max(0, Int(n.1 - nu.timeIntervalSince1970))
        return String(format: "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    }
    var datum: String {
        guard let d = idag else { return "" }
        var c = Calendar(identifier: .gregorian); c.timeZone = tz
        let f = DateFormatter(); f.locale = Locale(identifier: swedish ? "sv_SE" : "en_GB"); f.timeZone = tz; f.dateFormat = "EEEE d MMMM"
        let s = f.string(from: c.date(from: DateComponents(year: d.day.year, month: d.day.month, day: d.day.day, hour: 12))!)
        return tz.secondsFromGMT(for: nu) == TimeZone.current.secondsFromGMT(for: nu) ? s : s + " · " + klocka(nu.timeIntervalSince1970)
    }

    func tick() {
        nu = Date()
        let s = nu.timeIntervalSince1970
        if minut != Int(s / 60) { minut = Int(s / 60); rakna() }          // the sums only once a minute
        if let d = idag {
            for n in 0..<6 where n != 1 && s >= d.t[n] && s - d.t[n] < 90 && sagt < d.t[n] { sagt = s; annonsera(n) }
            if puls >= 0, s < d.t[puls] || s - d.t[puls] > 600, !CommandLine.arguments.contains("--testa") { puls = -1 }
        }
        if nu.timeIntervalSince(letat) > 6 * 3600 { leta(false) }
        Meny.shared.uppdatera()
    }
    func annonsera(_ n: Int) {
        puls = n
        if !remind { return }
        let c = UNMutableNotificationContent(); c.title = T("It is time for {0}", T(PRAYERS[n])); c.body = city?.name ?? ""; c.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: UUID().uuidString, content: c, trigger: nil))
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

struct Ruta: View {
    @ObservedObject var t = Tider.shared
    @ObservedObject var p = Pulsar.shared
    var body: some View {
        let nasta = t.nasta, s = t.nu.timeIntervalSince1970
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Button { Valjare.shared.visa() } label: { HStack(spacing: 5) { Text(t.city?.name ?? T("Choose a city")).font(.system(size: 16, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7); Image(systemName: "chevron.down").font(.system(size: 10, weight: .bold)) }.contentShape(Rectangle()) }
                    .buttonStyle(.plain).help(T("Choose a city"))
                Spacer()
                Menu {
                    Menu(T("Method")) {
                        val(T("Automatic ({0})", method(t.city?.method ?? "mwl").name), t.metod == "auto") { t.metod = "auto" }
                        ForEach(METHODS, id: \.id) { m in val(m.name, t.metod == m.id) { t.metod = m.id } }
                    }
                    Toggle(T("Later Asr (Hanafi)"), isOn: Binding(get: { t.hanafi }, set: { t.hanafi = $0 }))
                    Toggle(T("12-hour clock"), isOn: Binding(get: { t.h12 }, set: { t.h12 = $0 }))
                    Toggle(T("Reminder at each prayer"), isOn: Binding(get: { t.remind }, set: { t.remind = $0 }))
                    Toggle(T("Start at login"), isOn: Binding(get: { Inlogg.pa }, set: { Inlogg.pa = $0; t.om() }))
                    Button(swedish ? "Switch to English" : "Byt till svenska") { t.sprak() }
                    Divider()
                    Button(T("Check for updates") + " (\(VERSION))") { t.leta(true) }
                    Button(T("Quit Prayer Times")) { NSApp.terminate(nil) }
                } label: { Image(systemName: "ellipsis.circle") }.menuStyle(.borderlessButton).fixedSize().help(T("Settings"))
            }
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
            Text(t.kvar).font(.system(size: 32, weight: .bold)).monospacedDigit().foregroundStyle(gron)
            if let f = t.step { ProgressView(value: f) { Text(T("Downloading… {0} %", String(Int(f * 100)))).font(.system(size: 12)) }.tint(gron) }
            else if let v = t.fresh { HStack { Text(T("Version {0} is ready", v)).font(.system(size: 13, weight: .semibold)); Spacer(); Button(T("Update")) { t.uppdatera() }.buttonStyle(.borderedProminent).tint(Color(red: 46/255, green: 160/255, blue: 110/255)) } }
            if !t.svar.isEmpty { Text(t.svar).font(.system(size: 12)).foregroundStyle(.white.opacity(0.7)).fixedSize(horizontal: false, vertical: true) }
        }
        .padding(16).frame(width: 300)
        .environment(\.colorScheme, .dark)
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
    private func fore(_ a: String, _ b: String) -> Bool { a.compare(b, options: .caseInsensitive, locale: Locale(identifier: swedish ? "sv_SE" : "en_GB")) == .orderedAscending }
    func hamta() { (lander, zoner) = world(); lander.sort { fore($0.name, $1.name) }; visaLander() }
    func tom() { lander = []; zoner = []; rader = [] }
    func visaLander() {
        titel = T("Choose a country"); hint = T("Search country"); q = ""; land = false
        rader = lander.enumerated().map { i, l in Rad(id: i, text: l.name, find: plain(l.en + " " + l.sv) + " " + l.code.lowercased(), sub: "") { self.visa(l) } }
        if let r = Locale.current.region?.identifier, let l = lander.first(where: { $0.code == r }) { rader.insert(Rad(id: -1, text: l.name, find: "\0", sub: T("Near you")) { self.visa(l) }, at: 0) }
    }
    func visa(_ l: Land) {
        titel = l.name; hint = T("Search city"); q = ""; land = true
        let c = l.cities.map { r -> (String, [String]) in let p = r.split(separator: ";").map(String.init); return (swedish ? p[0].replacingOccurrences(of: "(near ", with: "(nära ") : p[0], p) }.sorted { fore($0.0, $1.0) }
        rader = c.enumerated().map { i, x in Rad(id: i, text: x.0, find: plain(x.0) + (x.1.count > 4 ? " " + x.1[4] : ""), sub: "") {
            Tider.shared.byt(City(name: x.0, lat: Double(x.1[1])!, lon: Double(x.1[2])!, tz: self.zoner[Int(x.1[3])!], method: l.method, hanafi: l.hanafi)); self.klar()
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
                if l.land { Button { l.visaLander() } label: { Image(systemName: "chevron.left").font(.system(size: 14, weight: .bold)) }.buttonStyle(.plain).help(T("Back")).keyboardShortcut(.cancelAction) }
                Text(l.titel).font(.system(size: 16, weight: .bold)); Spacer()
            }
            HStack { Image(systemName: "magnifyingglass").foregroundStyle(.secondary); TextField(l.hint, text: $l.q).textFieldStyle(.plain).font(.system(size: 14)).focused($fokus).onSubmit { syns.first?.gor() } }
                .padding(8).background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 8))
            if syns.isEmpty { Text(T("Nothing found. Try another spelling, or a larger town nearby.")).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading); Spacer() }
            else {
                ScrollView { LazyVStack(spacing: 0) { ForEach(syns) { r in
                    Button(action: r.gor) { HStack { Text(r.text).font(.system(size: 14)); Spacer(); Text(r.sub).font(.system(size: 11)).foregroundStyle(.secondary) }.padding(.vertical, 8).padding(.horizontal, 8).contentShape(Rectangle()) }.buttonStyle(RadStil())
                } } }.id(l.titel)
            }
            if !l.land { Text(T("Times are calculated. Your mosque may differ by some minutes.") + " GeoNames (CC BY 4.0)").font(.system(size: 10)).foregroundStyle(.tertiary).frame(maxWidth: .infinity, alignment: .leading) }
        }
        .padding(16).frame(width: 380, height: 520).environment(\.colorScheme, .dark)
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
        let ram = NSView(); ram.wantsLayer = true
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
    }
    @objc func klick() { visas ? stang() : visa() }
    func visa() {
        guard let b = item.button, let w = b.window else { return }
        visas = true
        let r = w.convertToScreen(b.convert(b.bounds, to: nil))
        let size = ruta.fittingSize
        let skarm = w.screen?.visibleFrame ?? NSScreen.main!.visibleFrame
        let x = min(max(r.midX - size.width / 2, skarm.minX + 8), skarm.maxX - size.width - 8)
        let mal = NSRect(x: x.rounded(), y: (r.minY - size.height - 6).rounded(), width: size.width.rounded(.up), height: size.height.rounded(.up))
        // start a little higher, smaller and transparent, then glide into place
        if !panel.isVisible { panel.alphaValue = 0; panel.setFrame(mal.offsetBy(dx: 0, dy: 10), display: true) }
        panel.contentView?.layer?.setAffineTransform(CGAffineTransform(scaleX: 0.97, y: 0.97))
        panel.makeKeyAndOrderFront(nil)
        b.highlight(true)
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
    func stang() {
        guard visas else { return }
        visas = false
        item.button?.highlight(false)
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
    func uppdatera() {
        let t = Tider.shared
        if visas && panel.alphaValue == 1, let v = ruta, abs(v.fittingSize.height - panel.frame.height) > 1 {
            var f = panel.frame; f.origin.y += f.height - v.fittingSize.height; f.size = v.fittingSize; panel.setFrame(f, display: true)
        }
        if t.puls >= 0 { item.button?.title = " " + T("{0} now", T(PRAYERS[t.puls])); Pulsar.shared.starta() }
        else if let n = t.nasta { item.button?.title = " \(T(PRAYERS[n.0])) \(String(t.kvar.dropLast(3)))"; Pulsar.shared.stoppa() }
        else { item.button?.title = " " + T("Prayer Times") }
        let img = NSImage(systemSymbolName: "moon.stars.fill", accessibilityDescription: "Prayer Times"); img?.isTemplate = true
        item.button?.image = img; item.button?.imagePosition = .imageLeading
        item.button?.contentTintColor = t.puls >= 0 ? NSColor(red: 126/255, green: 226/255, blue: 176/255, alpha: 1) : nil
    }
}

final class App: NSObject, NSApplicationDelegate {
    func applicationDidFinishLaunching(_ n: Notification) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in }
        Meny.shared.setup()
        let t = Tider.shared; t.tick()
        Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in Tider.shared.tick() }.tolerance = 0.1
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
    let t = Tider.shared, l = Lista(), (lander, zoner) = world()
    func stad(_ kod: String, _ namn: String) { let s = lander.first { $0.code == kod }!, p = s.cities.first { $0.hasPrefix(namn + ";") }!.split(separator: ";").map(String.init)
        t.city = City(name: p[0], lat: Double(p[1])!, lon: Double(p[2])!, tz: zoner[Int(p[3])!], method: s.method, hanafi: s.hanafi); t.nu = Date(); t.rakna() }
    swedish = false; stad("SA", "Makkah"); spara(Ruta(), "makkah"); t.puls = 3; t.fresh = "0.2.0"; spara(Ruta(), "now"); t.puls = -1; t.fresh = nil
    swedish = true; stad("SE", "Stockholm"); spara(Ruta(), "stockholm"); stad("SE", "Kiruna"); spara(Ruta(), "kiruna")
    l.hamta(); spara(ValjVy(l: l), "countries"); l.visa(lander.first { $0.code == "SE" }!); spara(ValjVy(l: l), "cities"); l.q = "gothen"; spara(ValjVy(l: l), "search"); l.q = "zzz"; spara(ValjVy(l: l), "none")
    print("search gothen:", { l.q = "gothen"; return l.syns.map(\.text) }(), "pictures done")
}

@main enum Main {
    static func main() {
        let a = CommandLine.arguments
        if a.count > 2, a[1] == "--check" { exit(check(a[2])) }
        let app = NSApplication.shared; app.setActivationPolicy(.accessory)
        if a.count > 2, a[1] == "--pictures" { bilder(a[2]); exit(0) }
        let me = ProcessInfo.processInfo.processIdentifier
        if NSRunningApplication.runningApplications(withBundleIdentifier: "io.github.dazfasta.PrayerTimes").contains(where: { $0.processIdentifier != me }) { return }
        let d = App(); app.delegate = d; app.run()
    }
}
