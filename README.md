# Discord Scheduler

One-time Discord launcher for Android 8 and newer. Install Discord and allow notifications and exact alarms. Select a time for today or tomorrow. A new time replaces the previous one. Schedule again after a reboot.

Enable display over other apps for automatic launch on an unlocked phone. When locked or background launch is restricted, tap the reminder. Enable Discord command draft in Accessibility. This gives the service screen access. It checks the focused Discord field only on notification confirmation. Tap an empty English "Message #channel" field and use **I'm done** in the notification. Close the shade immediately on Android 8–11. The service attempts one rpg cd draft and never presses Send. Unsupported hints, nonempty drafts and other apps are skipped. Return to Scheduler for the cooldown question.

Build with JDK 17, Gradle 8.9 and Android SDK 35 using `gradle :app:assembleDebug`.

Manual checks
- Use Open Discord now and verify the channel prompt, confirmation and cooldown question.
- Schedule one minute ahead with the screen unlocked. Repeat with the phone locked and tap the reminder.
- Cancel a scheduled launch and verify no reminder appears.

See [installation and automatic updates](INSTALL.md).
