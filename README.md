<p align="center">
  <img src="images/remembro-icon-round.webp" alt="RememBro logo" width="80">
</p>
<h1 align="center">RememBro</h1>

RememBro is a lightweight Android app for keeping the things you need to remember visible in your notification shade. Write a short reminder and save it as an ongoing notification, so it stays alongside your other notifications instead of getting lost in a separate task list.

## Screenshots

| Create a reminder | Manage reminders | Reminders |
| --- | --- | --- |
| ![RememBro reminder entry screen](images/1.png) | ![RememBro reminder list](images/2.png) | ![RememBro notification shade reminders](images/3.png) |

## Features

- Create and edit reminders from a simple, focused screen.
- Add the **New reminder** Quick Settings tile to open the reminder screen from the notification shade.
- Keep multiple reminders and browse them in the in-app reminder list.
- Reorder reminders by long-pressing an item and dragging it up or down; the saved order is also used for grouped notifications.
- Snooze a reminder for a suggested time or choose a custom date and time.
- Edit or mark a reminder as done directly from its notification.
- Swipe a reminder notification away to mark it as done.
- Restore reminders and pending snoozes after the device restarts.

## Languages

RememBro is available in English and Dutch. This is automatically selected based on your device language.

## How it works

1. Open RememBro and enter what you want to remember.
2. Tap **Save** to show the reminder as an ongoing notification.
3. Use the notification's **Edit** and **Done** actions, or open the app to manage your reminders.
4. Tap **Snooze** in the app to hide a reminder until a suggested or chosen time.
5. Open **Reminders**, then long-press a reminder and drag it up or down to change its position. The order is saved and carried over to the grouped notifications.

To add the **New reminder** tile, open Android's Quick Settings editor and drag it into your active tiles. Tap it to open RememBro.

Reminders are stored on the device. Notifications must be allowed for reminders to appear. If notifications are disabled, the app provides a shortcut to the relevant Android settings.

## Requirements

- Android 8.0 (API 26) or later.
- Android notification permission on versions that require it.

## Build

This project uses Gradle and the Android Gradle Plugin. To build a debug APK from the project root:

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

## Project goals

- Keep reminders quick to create and easy to see.
- Follow Material Design conventions.
- Request only the permissions needed for notifications and restoring reminders after a reboot.
- Keep the app small and straightforward.

## Disclaimer

This application is vibecoded. Use at your own risk.
