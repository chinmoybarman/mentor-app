package in.mentor.focus;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import java.time.LocalDate;
import java.util.Arrays;

/** Watches the foreground app and warns when reels break a study block or the daily limit. */
public class GuardService extends Service {
    private static final String LIVE = "live", ALERT = "alert";
    private static final long EVERY_MS = 5000, REPEAT_MS = 3 * 60 * 1000;
    static volatile boolean running;

    // Reading a day of events is slow, so it stays off the thread that draws the screen.
    private final HandlerThread worker = new HandlerThread("guard");
    private Handler handler;
    private long lastAlert;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                check();
            } catch (RuntimeException e) {
                Log.w("Mentor", "Guard check failed", e); // e.g. access revoked; the next tick retries
            }
            handler.postDelayed(this, EVERY_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        worker.start();
        handler = new Handler(worker.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(LIVE, "Live screen time",
                NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(ALERT, "Focus warnings",
                NotificationManager.IMPORTANCE_HIGH));
        Notification n = build(LIVE, "Focus guard is on", "Watching reel time");
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        running = true;
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    private void check() {
        if (!getSystemService(PowerManager.class).isInteractive() || !Data.hasUsageAccess(this)) return;
        Data.Usage u = Data.usageToday(this);
        long reels = u.reelMinutes();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.notify(1, u.plausible ? build(LIVE, "Reels today: " + reels + " of " + Data.limit(this) + " min",
                "YouTube " + u.minutes(Data.YOUTUBE) + " min · screen " + u.totalMinutes() + " min")
                : build(LIVE, "Numbers look wrong", "Focus guard is still on"));

        if (u.foreground == null || !Arrays.asList(Data.REEL_APPS).contains(u.foreground)) return;
        long now = System.currentTimeMillis();
        if (now < Data.prefs(this).getLong("snoozeUntil", 0)) return;
        String study = null;
        for (Data.Event e : Data.eventsToday(this)) {
            if (e.isStudy() && e.begin <= now && now < e.end) study = e.title;
        }
        if (study != null && Settings.canDrawOverlays(this)) {
            startActivity(new Intent(this, StudyActivity.class)
                    .putExtra("event", study)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            return;
        }
        if (now - lastAlert < REPEAT_MS) return;
        if (study != null) {
            nm.notify(2, build(ALERT, "Close it. This is study time \uD83D\uDD12", study));
            lastAlert = now;
        } else if (reels >= Data.limit(this)) {
            // A broken count still warns, so it can never switch the limit off, but gives no figure.
            nm.notify(2, build(ALERT, "Reel limit reached \uD83D\uDC80", Vibe.limitHit(reels, u.plausible)));
            lastAlert = now;
        } else {
            String today = LocalDate.now().toString();
            String warned = Data.prefs(this).getString("nearDay", "");
            if (LimitRule.warnEarly(reels, Data.limit(this), u.plausible, warned, today)) {
                // lastAlert stays as it is, so this can never delay the warning at the limit itself.
                nm.notify(2, build(ALERT, "Almost at your reel limit \uD83D\uDC40",
                        Vibe.limitNear(reels, Data.limit(this))));
                Data.prefs(this).edit().putString("nearDay", today).apply();
            }
        }
    }

    private Notification build(String channel, String title, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_SECRET) // never on the lock screen
                .setOnlyAlertOnce(channel.equals(LIVE))
                .setOngoing(channel.equals(LIVE))
                .setAutoCancel(!channel.equals(LIVE))
                .build();
    }

    @Override
    public void onDestroy() {
        running = false;
        worker.quit();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
