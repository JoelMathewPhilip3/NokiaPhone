# Retro Minimal Launcher 1.7.1

An Android HOME launcher with a blue-and-silver handset interface, a monochrome display, and a short menu of chosen apps.

| Control | Action |
| --- | --- |
| Left and right soft keys | Follow the labels at the bottom of the display |
| Rocker and center key | Move through the current list and select an entry |
| Green Call key | Open Recents from Home or call the selected or entered number |
| Red End key | Return to the idle clock |
| Number keys | Start dialing from Home or run T9 search in Contacts |
| Hold 0 | Enter a leading plus sign when dialing |
| Double-tap empty launcher space | Lock the phone after optional device administrator setup |

Go to **Menu → Settings** to choose visible apps, change key haptics, set up double-tap lock, or open Android's Home app settings. Existing selections and haptics preferences carry over.

## Samsung lock screen

1. Build and install v1.7.1.
2. Install Samsung Good Lock from the Galaxy Store and install its LockStar module.
3. Open Good Lock → LockStar, edit the **Lock screen**, and open the widget picker.
4. Find **Retro Clock** under **Retro Minimal Launcher**, add it, then position and save it.

The widget shows the time and date. Unlock using Samsung's PIN keypad or biometric prompt.
Widget placement and sizing are controlled by LockStar.

## Permissions

- `READ_CONTACTS` is requested when Contacts opens.
- `READ_CALL_LOG` is requested when Recents opens.
- `CALL_PHONE` is requested the first time the launcher places a direct call.
- Device Administrator access is optional and is used for double-tap lock.

## Build

Use JDK 17, Gradle 8.13, and Android SDK Platform 36. Open this project in Android Studio or run:

```bash
gradle :app:assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`. The existing GitHub Actions workflow also builds it. An in-place update requires signing with the same key as the installed app.

## Version 1.8.0
- Retro Settings replaces the internal Settings name.
- Retro Clock widget uses the supplied handset PNG and a native TextClock. Resize it on the home screen; launcher padding and supported lock-screen sizes vary by device. Tap to open the app.
- Retro Settings includes widget modes, clock size/font/color, optional battery percentage on the launcher, notification indicators, key sounds, menu ordering, and JSON settings backup/restore.
- Hold 2–9 on the idle screen for an assigned app or contact. Hold * for flashlight (camera permission), # for silent/normal (Do Not Disturb access). Hold 0 still enters +.
- Choose a menu app in Reorder menu to move it up one position. Backups include assigned phone numbers; keep them private. Notification counts represent active categorized notifications, not total unread messages.
- Snake is accessible from the menu. No scheduled widget polling; notification access is optional.
