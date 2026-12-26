package in.mentor.focus;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Over-the-air updates from the public repository. Android verifies the signing key. */
final class Updater {
    static final String ACTION_STATUS = "in.mentor.focus.INSTALL_STATUS";
    private static final String BASE =
            "https://raw.githubusercontent.com/chinmoybarman/mentor-app/main/";

    private static HttpURLConnection open(String file) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + file).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) {
            c.disconnect();
            throw new IOException("Server answered " + c.getResponseCode());
        }
        return c;
    }

    /** Newest published version code. Call off the main thread. */
    static long latestVersion() throws IOException {
        HttpURLConnection c = open("version.txt");
        try (InputStream in = c.getInputStream()) {
            byte[] buf = new byte[32];
            int n = 0, r;
            while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
            return Long.parseLong(new String(buf, 0, n, StandardCharsets.US_ASCII).trim());
        } finally {
            c.disconnect();
        }
    }

    static long installedVersion(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Downloads the APK and asks Android to install it. Call off the main thread. */
    static void install(Activity a) throws IOException {
        PackageInstaller installer = a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(a.getPackageName());
        int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            HttpURLConnection c = open("Mentor.apk");
            try (InputStream in = c.getInputStream();
                 OutputStream out = session.openWrite("base.apk", 0, -1)) {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                session.fsync(out);
            } finally {
                c.disconnect();
            }
            Intent status = new Intent(a, MainActivity.class).setAction(ACTION_STATUS);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getActivity(a, id, status, flags).getIntentSender());
            committed = true;
        } finally {
            if (!committed) installer.abandonSession(id);
        }
    }
}
