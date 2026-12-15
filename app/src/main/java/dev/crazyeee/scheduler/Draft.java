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
        if (active == this) active = null;
        super.onDestroy();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() { busy = false; }

    public static class Done extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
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
        if (Build.VERSION.SDK_INT >= 31)
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        new Handler(getMainLooper()).postDelayed(() -> {
            if (!busy || active != this || !Main.state(this).getBoolean("waiting",false)) {
                busy = false;
                return;
            }
            busy = false;
            if (!insert()) {
                Toast.makeText(this,"Focus an empty Discord message box and try again. Close the shade after tapping.",Toast.LENGTH_LONG).show();
                return;
            }
            Main.state(this).edit().remove("waiting").putBoolean("question",true).apply();
            getSystemService(NotificationManager.class).cancel(1);
        }, Build.VERSION.SDK_INT >= 31 ? 600 : 2000);
    }

    private boolean insert() {
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !"com.discord".equals(String.valueOf(root.getPackageName()))) return false;
        AccessibilityNodeInfo field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (field == null || !field.refresh() || !field.isEditable() || !field.isFocused()
            || !field.isVisibleToUser() || !field.isEnabled() || field.isPassword()
            || !"com.discord".equals(String.valueOf(field.getPackageName()))) return false;
        CharSequence hint = field.getHintText();
        if (hint == null && field.isShowingHintText()) hint = field.getText();
        if (hint == null || !hint.toString().startsWith("Message #")) return false;
        if (!field.isShowingHintText() && !android.text.TextUtils.isEmpty(field.getText())) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"rpg cd");
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
    }
}
