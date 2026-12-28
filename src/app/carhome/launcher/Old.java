package app.carhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.Collections;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/** What Android 5 to 7 does differently, in one place. */
final class Old {
    private static SSLSocketFactory trusted;

    private Old() {}

    /** Up to Android 5 every permission is given at installation. */
    static boolean allowed(Context c, String permission) { return c.checkPermission(permission, Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED; }

    static void startService(Context c, Intent i) { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }

    /** A number that is different after each start of the display. Android counts them itself from 7 on. */
    static int boot(Context c) {
        if (Build.VERSION.SDK_INT >= 24) return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/sys/kernel/random/boot_id"))) { return String.valueOf(r.readLine()).hashCode(); }
        catch (IOException e) { return (int) SystemClock.elapsedRealtime(); }
    }

    /** Every connection of Car Home starts here. */
    static HttpURLConnection open(Context c, String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        if (Build.VERSION.SDK_INT <= 25 && h instanceof HttpsURLConnection) ((HttpsURLConnection) h).setSSLSocketFactory(trusted(c));
        return h;
    }

    /**
     * GitHub and Open-Meteo prove who they are with certificates from Let's Encrypt, whose root (ISRG Root X1, 2015) is unknown
     * to displays made before it. It is added to the ones Android itself trusts, and all of Android's own checks stay in place.
     */
    private static synchronized SSLSocketFactory trusted(Context c) throws IOException {
        if (trusted != null) return trusted;
        try (InputStream in = c.getResources().openRawResource(R.raw.isrg_root_x1)) {
            KeyStore system = KeyStore.getInstance("AndroidCAStore"), all = KeyStore.getInstance(KeyStore.getDefaultType());
            system.load(null);
            all.load(null);
            for (String name : Collections.list(system.aliases())) if (name.startsWith("system:")) all.setCertificateEntry(name, system.getCertificate(name));
            all.setCertificateEntry("isrg-root-x1", CertificateFactory.getInstance("X.509").generateCertificate(in));
            TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            f.init(all);
            SSLContext s = SSLContext.getInstance("TLS");
            s.init(null, f.getTrustManagers(), null);
            return trusted = s.getSocketFactory();
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }
}
