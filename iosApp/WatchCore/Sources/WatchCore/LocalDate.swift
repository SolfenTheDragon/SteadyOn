import Foundation

/// The zone the watch is in now, also after travel while the app stays open.
public func currentZone() -> String { TimeZone.autoupdatingCurrent.identifier }

/// A calendar day with no time or zone, stored as a count so arithmetic never meets daylight saving.
public struct LocalDate: Hashable, Comparable, Sendable, Codable, CustomStringConvertible {
    let dayNumber: Int

    private static let utc: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }()

    public init?(_ text: String) {
        let parts = text.split(separator: "-", omittingEmptySubsequences: false)
        guard text.utf8.count == 10, parts.count == 3, parts.allSatisfy({ $0.allSatisfy(\.isNumber) }),
              let year = Int(parts[0]), let month = Int(parts[1]), let day = Int(parts[2]) else { return nil }
        let components = DateComponents(year: year, month: month, day: day)
        guard let date = Self.utc.date(from: components),
              Self.utc.dateComponents([.year, .month, .day], from: date) == components else { return nil }
        dayNumber = Int((date.timeIntervalSince1970 / 86_400).rounded())
    }

    /// The day on the wall calendar at `date` in `zone`. An unknown zone falls back to UTC.
    public init(_ date: Date, zone: String) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: zone) ?? TimeZone(secondsFromGMT: 0)!
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        let midnight = Self.utc.date(from: DateComponents(year: parts.year, month: parts.month, day: parts.day))!
        dayNumber = Int((midnight.timeIntervalSince1970 / 86_400).rounded())
    }

    public func days(until other: LocalDate) -> Int { other.dayNumber - dayNumber }

    public static func < (a: LocalDate, b: LocalDate) -> Bool { a.dayNumber < b.dayNumber }

    public var description: String {
        let date = Date(timeIntervalSince1970: Double(dayNumber) * 86_400)
        let parts = Self.utc.dateComponents([.year, .month, .day], from: date)
        func pad(_ value: Int, _ width: Int) -> String {
            let text = String(value)
            return String(repeating: "0", count: max(0, width - text.count)) + text
        }
        return "\(pad(parts.year!, 4))-\(pad(parts.month!, 2))-\(pad(parts.day!, 2))"
    }

    public init(from decoder: Decoder) throws {
        let text = try decoder.singleValueContainer().decode(String.self)
        guard let date = LocalDate(text) else { throw ProtocolError.invalid }
        self = date
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(description)
    }
}
