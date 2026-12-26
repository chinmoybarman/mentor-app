package in.mentor.focus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the focus guard after a reboot or an app update, if it was left on. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        if (Data.prefs(c).getBoolean("guard", false)) {
            c.startForegroundService(new Intent(c, GuardService.class));
        }
    }
}
