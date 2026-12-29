import SwiftUI
import WatchCore
import WidgetKit

struct DayEntry: TimelineEntry {
    let date: Date
    /// Nil shows the plain launch icon.
    let days: Int?
}

struct DayProvider: TimelineProvider {
    func placeholder(in context: Context) -> DayEntry { DayEntry(date: .now, days: nil) }

    func getSnapshot(in context: Context, completion: @escaping (DayEntry) -> Void) { completion(entry(at: .now)) }

    /// One entry now and one at the next midnight, when the count can change without the phone.
    func getTimeline(in context: Context, completion: @escaping (Timeline<DayEntry>) -> Void) {
        let midnight = Calendar.current.nextDate(
            after: .now, matching: DateComponents(hour: 0, minute: 0), matchingPolicy: .nextTime
        ) ?? .now.addingTimeInterval(86_400)
        completion(Timeline(entries: [entry(at: .now), entry(at: midnight)], policy: .atEnd))
    }

    private func entry(at date: Date) -> DayEntry {
        let today = LocalDate(date, zone: TimeZone.current.identifier)
        return DayEntry(date: date, days: SharedStore.stateForWidget()?.view(today: today).days)
    }
}

@main
struct SteadyOnWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "days", provider: DayProvider()) { entry in
            Group {
                if let days = entry.days { Text("\(days)") } else { Image(systemName: "timer") }
            }
            .containerBackground(.clear, for: .widget)
        }
        .configurationDisplayName("SteadyOn")
        .supportedFamilies([.accessoryCircular, .accessoryCorner, .accessoryInline])
    }
}
