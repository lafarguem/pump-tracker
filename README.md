# Pump Tracker

Android app to track daily push-ups, pull-ups and squats.

- **Today**: one-tap `+N` buttons (editable amounts), custom amounts, undo.
- **Stats**: daily and cumulative charts over the last week, month or year, trends against the previous period, weekday averages, streaks and bests, plus an all-exercises view.
- **Widgets**: today's totals, 7-day trend and quick-add buttons on the home screen, in three sizes; the largest adds a 30-day chart of all three exercises.

Built with Kotlin, Jetpack Compose, Room and Glance. Data stays on the device.

## Build

Requires JDK 17 and the Android SDK.

```sh
./gradlew installDebug
```

## License

[MIT](LICENSE)
