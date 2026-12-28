# Study methods testing

## Android test setup

| Layer | Existing setup |
| --- | --- |
| Local unit tests | JUnit 4 and coroutine test utilities. Robolectric supplies Android services such as alarms and notifications. |
| Compose behavior and navigation | Compose Test runs against Robolectric. Kairo's screens use Compose, the widgets use XML RemoteViews, and the reminder uses Android's time picker. |
| Test data | Hilt test modules provide in-memory Room and temporary DataStore. The project does not declare MockK or Mockito. |
| Screenshots | AGP's Compose Preview suite uses LayoutLib locally. Dropshots is configured for emulator or device screenshots. |
| Instrumented tests | The Hilt runner uses AndroidJUnit4. Compose Test and UI Automator cover app and platform UI, and Room tests exercise on-device SQLite. |
| Coverage | JaCoCo uses the runtime classes after Hilt transforms them and reports the matching Kotlin sources. |

See [the testing guide](testing.md) for commands and reference locations.

## Reminder regression

The regression test changes the reminder time, leaves the newly scheduled alarm pending, and then delivers the old broadcast. Before the fix, the test saw the replacement alarm move to the next day. The scheduler now checks the broadcast's configured time and time zone before it rearms the alarm. Existing tests cover daily rescheduling, duplicate delivery, turning a reminder off, daylight saving time, and opening Study methods from the notification.

## Local results

| Check | Result |
| --- | --- |
| JUnit, Robolectric, and Compose behavior tests | 107 passed, including the stale-alarm regression. |
| Compose Preview screenshots | 20 matched the existing Exams and daily artwork references. The renderer logged a slow-render warning. |
| JaCoCo | 35.3% line and 24.1% branch coverage. After switching to the runtime classes, the `MainActivity` class mismatch cleared and the report recorded 351 of 594 activity lines as covered. |

## Android 14 emulator results

All 11 selected instrumented tests passed. The run covered five UI journeys, three on-device Room tests, and three migration, journal, and backup checks.

- The Study methods test opens the native reminder time picker through the notification route, cancels the picker, and verifies that the reminder stays off after activity recreation.
- The background-and-return test uses Android's launcher intent to bring Kairo forward and verifies that the Exams tab stays selected. The initial run exposed a timeout when the test requested a lifecycle transition after leaving the app through Home.

Scheduled notification delivery was exercised with Robolectric. Dropshots device screenshot comparisons still need reference images.
