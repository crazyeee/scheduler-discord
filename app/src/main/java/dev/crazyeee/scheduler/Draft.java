package dev.crazyeee.scheduler;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import android.widget.Toast;

public class Draft extends AccessibilityService {
    static Draft active;
    private boolean busy;
    @Override protected void onServiceConnected() { active = this; }
    @Override public void onDestroy() {
        stop(null);
        if (active == this) active = null;
        super.onDestroy();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() { stop(null); }

    public static class Done extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!"send-eight".equals(i.getAction())) return;
            if (!Main.state(c).getBoolean("waiting", false)) return;
            if (active == null) {
                Toast.makeText(c, "Enable Discord command draft in Accessibility first", Toast.LENGTH_LONG).show();
                return;
            }
            active.begin();
        }
    }

    private void begin() {
        if (busy) return;
        busy = true;
        index = 0;
        if (Build.VERSION.SDK_INT >= 31)
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        timer.postDelayed(() -> {
            if (active == this && Main.state(this).getBoolean("waiting",false)) typeNext();
            else stop(null);
        }, Build.VERSION.SDK_INT >= 31 ? 600 : 2000);
    }

    private final Handler timer = new Handler(Looper.getMainLooper());
    private static final String[] COMMANDS = {"rpg dynamite", "rpg farm", "rpg tr", "rpg adv h", "rpg hunt h t n", "owo", "owoh", "owob"};
    private AccessibilityNodeInfo original;
    private String channel;
    private int index;
    private long nextSend;

    private void stop(String message) {
        timer.removeCallbacksAndMessages(null);
        busy = false;
        original = null;
        channel = null;
        if (message != null) Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }

    private AccessibilityNodeInfo focused() {
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()
            || !getSystemService(PowerManager.class).isInteractive()) return null;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !"com.discord".equals(String.valueOf(root.getPackageName()))) return null;
        AccessibilityNodeInfo field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (field == null || !field.refresh() || !field.isEditable() || !field.isFocused()
            || !field.isVisibleToUser() || !field.isEnabled() || field.isPassword()
            || !"com.discord".equals(String.valueOf(field.getPackageName()))) return null;
        if (original != null && !original.equals(field)) return null;
        return field;
    }

    private void typeNext() {
        AccessibilityNodeInfo field = focused();
        if (field == null || (!field.isShowingHintText() && !android.text.TextUtils.isEmpty(field.getText()))) {
            stop("Stopped. Focus an empty Discord channel message box.");
            return;
        }
        CharSequence hint = field.getHintText();
        if (hint == null && field.isShowingHintText()) hint = field.getText();
        if (hint == null || !hint.toString().startsWith("Message #")
                || (channel != null && !channel.contentEquals(hint))) {
            stop("Stopped. Could not confirm the same Discord channel.");
            return;
        }
        channel = hint.toString();
        original = field;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,COMMANDS[index]);
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args)) {
            stop("Discord did not accept the command.");
            return;
        }
        if (index == 0) {
            Main.state(this).edit().remove("waiting").putBoolean("question",true).apply();
            getSystemService(NotificationManager.class).cancel(1);
        }
        timer.postAtTime(this::sendOnce, Math.max(nextSend, SystemClock.uptimeMillis() + 400));
    }

    private void sendOnce() {
        AccessibilityNodeInfo field = focused();
        if (field == null || !COMMANDS[index].equals(String.valueOf(field.getText()))
                || (field.getHintText() != null && !channel.contentEquals(field.getHintText()))) {
            stop("Stopped. The command or channel changed.");
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo send = null;
        if (root != null && root.getWindowId() == field.getWindowId()) {
            for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText("Send")) {
                String desc = String.valueOf(node.getContentDescription());
                if (!"Send".equalsIgnoreCase(desc) && !"Send message".equalsIgnoreCase(desc)) continue;
                if (!node.isVisibleToUser() || !node.isEnabled() || !node.isClickable()
                    || !"com.discord".equals(String.valueOf(node.getPackageName()))) continue;
                if (send != null) {
                    stop("Stopped. More than one Send button.");
                    return;
                }
                send = node;
            }
        }
        if (send == null || !send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            stop("Stopped. Discord Send button unavailable.");
            return;
        }
        nextSend = SystemClock.uptimeMillis() + 5000;
        if (++index == COMMANDS.length) stop(null);
        else timer.postDelayed(this::typeNext,4600);
    }
}
