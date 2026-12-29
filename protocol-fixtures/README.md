Shared test data for the Kotlin and Swift protocol code. IDs and times are invented.

- `valid/`: must decode, and encode back to the same JSON values.
- `tolerated/`: must decode, but contains fields this version doesn't know.
- `rejected/`: must not decode, so it is never acknowledged.
- `watch_view_cases.json`: a snapshot, unsent events and a date, with what the watch must show.
