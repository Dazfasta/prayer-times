// Prayer times worked out on the computer. The same code as src/times.py; tests/reference.txt keeps them equal.
import Foundation

let VERSION = "0.1.0"
let PRAYERS = ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"]

struct Method { let id, name: String; let fajr, isha, ishaMin, maghrib: Double; let add: [Double] }
private func me(_ id: String, _ n: String, _ f: Double, _ i: Double, _ min: Double = 0, _ m: Double = 0, _ add: [Double] = [0, 0, 0, 0, 0, 0]) -> Method {
    Method(id: id, name: n, fajr: f, isha: i, ishaMin: min, maghrib: m, add: add)
}
let METHODS: [Method] = [
    me("mwl", "Muslim World League", 18, 17),
    me("makkah", "Umm al-Qura, Makkah", 18.5, 0, 90),
    me("egypt", "Egyptian General Authority", 19.5, 17.5),
    me("karachi", "University of Islamic Sciences, Karachi", 18, 18),
    me("isna", "ISNA, North America", 15, 15),
    me("turkey", "Diyanet, Türkiye", 18, 17, 0, 0, [0, -7, 5, 4, 7, 0]),
    me("france", "Musulmans de France (12°)", 12, 12),
    me("russia", "Russia", 16, 15),
    me("singapore", "Singapore / Indonesia (20°)", 20, 18),
    me("jakim", "JAKIM, Malaysia", 18, 18),
    me("dubai", "Dubai", 18.2, 18.2, 0, 0, [0, -3, 3, 3, 3, 0]),
    me("kuwait", "Kuwait", 18, 17.5),
    me("qatar", "Qatar", 18, 0, 90),
    me("morocco", "Morocco", 19, 17, 0, 0, [0, 0, 5, 0, 5, 0]),
    me("algeria", "Algeria", 18, 17),
    me("tunisia", "Tunisia", 18, 18),
    me("jordan", "Jordan", 18, 18, 0, 0, [0, 0, 0, 0, 5, 0]),
    me("tehran", "Tehran", 17.7, 14, 0, 4.5),
    me("jafari", "Shia Ithna-Ashari (Jafari)", 16, 14, 0, 4),
]
func method(_ id: String) -> Method { METHODS.first { $0.id == id } ?? METHODS[0] }

private func rad(_ d: Double) -> Double { d * .pi / 180 }
private func deg(_ r: Double) -> Double { r * 180 / .pi }

private func sun(_ ts: Double) -> (dec: Double, eq: Double) {
    let t = (ts / 86400 + 2440587.5 - 2451545) / 36525
    var l = (280.46646 + t * (36000.76983 + t * 0.0003032)).truncatingRemainder(dividingBy: 360); if l < 0 { l += 360 }
    let m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    let e = 0.016708634 - t * 0.000042037
    let c1 = sin(rad(m)) * (1.914602 - t * 0.004817), c2 = sin(rad(2 * m)) * (0.019993 - 0.000101 * t), c3 = sin(rad(3 * m)) * 0.000289
    let om = rad(125.04 - 1934.136 * t)
    let lam = rad(l + c1 + c2 + c3 - 0.00569 - 0.00478 * sin(om))
    let ob = rad(23 + 26.0 / 60 + 21.448 / 3600 - t * 46.815 / 3600 + 0.00256 * cos(om))
    let y = tan(ob / 2) * tan(ob / 2)
    let a = y * sin(2 * rad(l)), b = 2 * e * sin(rad(m)), c = 4 * e * y * sin(rad(m)) * cos(2 * rad(l))
    let d = 0.5 * y * y * sin(4 * rad(l)), f = 1.25 * e * e * sin(2 * rad(m))
    return (deg(asin(sin(ob) * sin(lam))), 4 * deg(a - b + c - d - f))
}

/// When the sun is at this height before (-1) or after (+1) noon; nil if it never is that day.
private func at(_ noon: Double, _ lat: Double, _ height: Double, _ side: Double) -> Double? {
    var t = noon
    for _ in 0..<5 {
        let d = sun(t).dec
        let x = (sin(rad(height)) - sin(rad(lat)) * sin(rad(d))) / (cos(rad(lat)) * cos(rad(d)))
        guard x >= -1, x <= 1 else { return nil }
        t = noon + side * deg(acos(x)) * 240
    }
    return t
}

struct DayTimes { let day: DateComponents; let t: [Double]; let near: Bool }

/// day: a date in the city (year, month, day).
func times(_ day: DateComponents, _ lat0: Double, _ lon: Double, _ tz: TimeZone, _ me: Method, _ hanafi: Bool) -> DayTimes {
    var utc = Calendar(identifier: .gregorian); utc.timeZone = TimeZone(secondsFromGMT: 0)!
    let base = utc.date(from: DateComponents(year: day.year, month: day.month, day: day.day, hour: 12))!.timeIntervalSince1970 - lon * 240
    var noon = 0.0, lat = lat0
    for k in [0.0, -1, 1] {
        noon = base + k * 86400
        for _ in 0..<2 { noon = base + k * 86400 - sun(noon).eq * 60 }
        let c = utc.dateComponents([.year, .month, .day], from: Date(timeIntervalSince1970: noon + Double(tz.secondsFromGMT(for: Date(timeIntervalSince1970: noon)))))
        if c.year == day.year && c.month == day.month && c.day == day.day { break }
    }
    var near = false, rise = 0.0, set = 0.0, next = 0.0
    while true {
        if let r = at(noon, lat, -0.833, -1), let s = at(noon, lat, -0.833, 1), let n = at(noon + 86400, lat, -0.833, -1), n - s > 600, s - r > 600 { rise = r; set = s; next = n; break }
        near = true; lat -= lat < 0 ? -0.25 : 0.25
    }
    let night = next - set
    var fajr = at(noon, lat, -me.fajr, -1) ?? -1
    if fajr < 0 || rise - fajr > night * me.fajr / 60 { fajr = rise - night * me.fajr / 60 }
    var asr = noon
    for _ in 0..<4 {
        let shadow = (hanafi ? 2.0 : 1.0) + tan(rad(abs(lat - sun(asr).dec)))
        asr = at(noon, lat, deg(atan(1 / shadow)), 1) ?? (noon + set) / 2
    }
    var maghrib = me.maghrib > 0 ? at(noon, lat, -me.maghrib, 1) ?? .infinity : set
    if maghrib - set > night * me.maghrib / 60 { maghrib = set + night * me.maghrib / 60 }
    var isha: Double
    if me.ishaMin > 0 { isha = maghrib + me.ishaMin * 60 } else {
        isha = at(noon, lat, -me.isha, 1) ?? .infinity
        if isha - set > night * me.isha / 60 { isha = set + night * me.isha / 60 }
    }
    let six = [fajr, rise, noon, asr, maghrib, isha]
    var out = [Double]()
    for i in 0..<6 {
        let minutes: Double = six[i] / 60 + me.add[i] + 0.5
        out.append(minutes.rounded(.down) * 60)
    }
    return DayTimes(day: day, t: out, near: near)
}

struct City: Codable { var name: String; var lat, lon: Double; var tz: String; var method: String; var hanafi: Bool }
struct Land { let code, en, sv, method: String; let hanafi: Bool; var cities: [Substring] = []; var name: String { swedish ? sv : en } }

func plain(_ s: String) -> String {
    var o = ""
    for c in s.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US")) {
        switch c { case "ø": o += "o"; case "ł": o += "l"; case "đ": o += "d"; case "ı": o += "i"; case "æ": o += "ae"; case "ß": o += "ss"
        case "‘", "’", "ʻ", "'", "`": break; default: o.append(c) }
    }
    return o
}
func matches(_ find: String, _ q: String) -> Bool { q.isEmpty || find.hasPrefix(q) || find.contains(" " + q) || find.contains("(" + q) || find.contains("-" + q) }

/// The list is only read while somebody chooses a city.
func world() -> ([Land], [String]) {
    guard let u = Bundle.main.url(forResource: "cities", withExtension: "txt"), let t = try? String(contentsOf: u, encoding: .utf8) else { return ([], []) }
    var lands = [Land](), zones = [String]()
    for l in t.split(separator: "\n") {
        if l.hasPrefix("@") { zones = l.dropFirst().split(separator: ",").map(String.init) }
        else if l.hasPrefix("#") { let p = l.dropFirst().split(separator: "|").map(String.init); lands.append(Land(code: p[0], en: p[1], sv: p[2], method: p[3], hanafi: p[4] == "1")) }
        else { lands[lands.count - 1].cities.append(l) }
    }
    return (lands, zones)
}

/// Compares with tests/reference.txt, made by tools/check.py.
func check(_ file: String) -> Int32 {
    var n = 0, wrong = 0
    for l in ((try? String(contentsOfFile: file, encoding: .utf8)) ?? "").split(separator: "\n") {
        let p = l.split(separator: " ").map(String.init); guard p.count == 13 else { continue }
        let d = p[3].split(separator: "-").map { Int($0)! }
        let r = times(DateComponents(year: d[0], month: d[1], day: d[2]), Double(p[0])!, Double(p[1])!, TimeZone(identifier: p[2])!, method(p[4]), p[5] == "1")
        let got = r.t.map { String(Int($0 / 60)) } + [r.near ? "1" : "0"]
        n += 1; if got != Array(p[6...]) { wrong += 1; if wrong < 9 { print(l, "->", got) } }
    }
    let w = world(); print("\(n) checked, \(wrong) wrong, \(w.0.count) countries, \(w.0.reduce(0) { $0 + $1.cities.count }) cities, unknown zones: \(w.1.filter { TimeZone(identifier: $0) == nil })")
    return n > 0 && wrong == 0 && w.0.count > 200 ? 0 : 1
}
