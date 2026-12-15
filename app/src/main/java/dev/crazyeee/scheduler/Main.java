package dev.crazyeee.scheduler;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public class Main extends Activity {
    static final String CHANNEL = "sessions";
    static final int FLAGS = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    static SharedPreferences state(Context c) {
        return c.getSharedPreferences("session", MODE_PRIVATE);
    }
    static PendingIntent alarm(Context c) {
        return PendingIntent.getBroadcast(c, 1, new Intent(c, Alarm.class), FLAGS);
    }
    static PendingIntent action(Context c, String name) {
        Intent i = new Intent(c, Main.class).setAction(name)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 0, i, FLAGS);
    }
    static Intent discord(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage("com.discord");
    }
    static void prompt(Context c, boolean launch) {
        Intent target = discord(c);
        boolean open = launch && target != null;
        state(c).edit().remove("question").putBoolean("waiting", open).apply();
        Notification.Builder n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(open ? "Please open your server and channel" : "Time for Discord")
            .setContentText(open ? "Send 5 RPG and 3 OwO commands once, 5s apart." : "Tap to open Discord")
            .setContentIntent(action(c, "open"))
            .setOngoing(true);
        if (open) n.addAction(new Notification.Action.Builder(
            (android.graphics.drawable.Icon)null, "I'm done • Send 8", PendingIntent.getBroadcast(c, 3, new Intent(c, Draft.Done.class).setAction("send-eight"), FLAGS)).build());
        c.getSystemService(NotificationManager.class).notify(1, n.build());
        if (open) {
            try {
                c.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException e) {
                prompt(c, false);
            }
        }
    }

    public static class Alarm extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            long due = state(c).getLong("due", 0);
            if (due == 0 || due > System.currentTimeMillis()) return;
            state(c).edit().remove("due").apply();
            if (state(c).getBoolean("waiting", false)) return;
            boolean unlocked = !c.getSystemService(KeyguardManager.class).isKeyguardLocked()
                && c.getSystemService(PowerManager.class).isInteractive();
            prompt(c, unlocked && (Settings.canDrawOverlays(c) || visible));
        }
    }

    static boolean visible;
    LinearLayout panel;
    NotificationManager notices;
    AlarmManager alarms;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        notices = getSystemService(NotificationManager.class);
        alarms = getSystemService(AlarmManager.class);
        notices.createNotificationChannel(new NotificationChannel(
            CHANNEL, "Discord reminders", NotificationManager.IMPORTANCE_HIGH));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff101322);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(p, p*3, p, p*2);
        scroll.addView(panel);
        setContentView(scroll);
        Updates.schedule(this);
        if (b == null) {
            String a = getIntent().getAction();
            if ("open".equals(a)) open();
        }
    }
    @Override public void onResume() {
        super.onResume();
        visible = true;
        Updates.refresh(this);
        render();
    }
    @Override public void onPause() {
        visible = false;
        super.onPause();
    }
    @Override public void onStart() {
        super.onStart();
        state(this).registerOnSharedPreferenceChangeListener(listener);
    }
    @Override public void onStop() {
        state(this).unregisterOnSharedPreferenceChangeListener(listener);
        super.onStop();
    }
    final SharedPreferences.OnSharedPreferenceChangeListener listener = (s,k) -> panel.post(this::render);

    void label(String text, int size) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(size > 22 ? 0xffffffff : 0xffc0c8f8);
        v.setPadding(0,12,0,36);
        panel.addView(v);
    }
    void button(String text, Runnable run) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextColor(0xffffffff);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff505bc9));
        b.setOnClickListener(v -> run.run());
        panel.addView(b);
    }
    void settings(String name) {
        try {
            startActivity(new Intent(name, Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
    void finishStep() {
        notices.cancel(1);
        state(this).edit().remove("waiting").putBoolean("question",true).apply();
    }
    void open() {
        if (discord(this) == null) {
            Toast.makeText(this,"Install Discord first",Toast.LENGTH_LONG).show();
            return;
        }
        prompt(this,true);
    }
    void schedule(int h, int m) {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime time = now.withHour(h).withMinute(m).withSecond(0).withNano(0);
        if (!time.isAfter(now)) time = now.toLocalDate().plusDays(1).atTime(h,m).atZone(now.getZone());
        long due = time.toInstant().toEpochMilli();
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm(this));
            state(this).edit().putLong("due",due).apply();
        } catch (SecurityException e) {
            render();
        }
    }
    void render() {
        panel.removeAllViews();
        SharedPreferences s = state(this);
        label("DISCORD   /   SCHEDULER",14);
        String status = s.getString(Updates.STATUS,"Checking for updates…");
        label("Installed 1." + Updates.version(this) + "  •  " + status, 15);
        button("Check for updates", () -> Updates.refresh(this));
        if (status.contains("failed") && !status.contains("verification"))
            button("Download latest APK in browser", () -> Updates.browser(this));
        if (Updates.file(this).isFile() && s.getInt("download",0) > Updates.version(this))
            button("Install update", () -> Updates.install(this));
        if (s.getBoolean("question",false)) {
            label("Want to get your EPIC RPG cooldowns done?",30);
            button("Back to schedule",() -> s.edit().remove("question").apply());
            return;
        }
        label("Send 8 runs rpg dynamite, rpg farm, rpg tr, rpg adv h, rpg hunt h t n, owo, owoh and owob once, 5 seconds apart. Discord may terminate accounts for automation.",16);
        if (Draft.active == null) {
            label("Accessibility enables sending eight commands from the notification.",16);
            button("Accessibility settings",() -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }
        if (s.getBoolean("waiting",false)) {
            label("Open your server and channel in Discord",28);
            label("Focus an empty Discord channel and tap I'm done • Send 8. Keep Discord open.",16);
            button("Continue without typing",this::finishStep);
            button("Reopen Discord",this::open);
            return;
        }
        long due = s.getLong("due",0);
        if (due > 0 && alarmMissing()) {
            s.edit().remove("due").apply();
            due = 0;
        }
        label(due == 0 ? "Schedule Discord" : Instant.ofEpochMilli(due)
            .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE, MMM d  •  h:mm a")),28);
        if (due > 0) button("Cancel schedule",() -> {
            PendingIntent p = alarm(this);
            alarms.cancel(p);
            p.cancel();
            s.edit().remove("due").apply();
        });
        if (discord(this) == null) {
            label("Install Discord to get started.",17);
            return;
        }
        if (!notices.areNotificationsEnabled() ||
            notices.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            label("Enable reminders to see the channel prompt and I'm done button.",17);
            button("Allow notifications",() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED && !s.getBoolean("asked",false)) {
                    s.edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
                } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            });
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            label("Tap the reminder to open Discord. For automatic launch while unlocked, allow display over other apps.",17);
            button("Enable auto-open",() -> settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        } else label("Auto-open enabled. Tap the reminder when your phone is locked or blocks launch.",17);
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            button("Allow alarms & reminders",() -> settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
        } else button(due > 0 ? "Change time" : "Choose a time",() -> {
            LocalTime t = LocalTime.now().plusMinutes(1);
            new TimePickerDialog(this,(v,h,m) -> schedule(h,m),t.getHour(),t.getMinute(),
                android.text.format.DateFormat.is24HourFormat(this)).show();
        });
        button("Open Discord now",this::open);
    }
    boolean alarmMissing() {
        return PendingIntent.getBroadcast(this,1,new Intent(this,Alarm.class),
            PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE) == null;
    }
}
