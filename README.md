# Discord Scheduler

One-time Discord launcher for Android 8 and newer. Install Discord and allow notifications and exact alarms. Select a time for today or tomorrow. A new time replaces the previous one. Schedule again after a reboot.

Enable display over other apps for automatic launch on an unlocked phone. When locked or background launch is restricted, tap the reminder. Open the server and channel yourself, then tap **I'm done** in the notification shade or return to Scheduler. The flow ends at the EPIC RPG cooldown question. No messages are read or sent.

Build with JDK 17, Gradle 8.9 and Android SDK 35 using `gradle :app:assembleDebug`.

Manual checks
- Use Open Discord now and verify the channel prompt, confirmation and cooldown question.
- Schedule one minute ahead with the screen unlocked. Repeat with the phone locked and tap the reminder.
- Cancel a scheduled launch and verify no reminder appears.
