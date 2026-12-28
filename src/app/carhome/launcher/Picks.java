package app.carhome.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Recommended apps: free ones by other people, fetched from their own GitHub pages. Car Home holds none of their code.
 * Looks for newer versions only while the page with the list is open.
 */
final class Picks {
    static final String NAME = "Recommended apps";

    static final class Pick {
        final String title, about, pkg, repo;
        /** What its file is called, best first. {abi} is the kind of processor. */
        final String[] files;
        Pick(String title, String about, String pkg, String repo, String... files) { this.title = title; this.about = about; this.pkg = pkg; this.repo = repo; this.files = files; }
    }

    static final Pick[] ALL = {
        new Pick("NewPipe", "Online videos, by Team NewPipe. 17 MB", "org.schabi.newpipe", "TeamNewPipe/NewPipe", "NewPipe_v[0-9.]+\\.apk"),
        new Pick("Metrolist", "Online music, by Metrolist Group. 16 MB", "com.metrolist.music", "MetrolistGroup/Metrolist", "Metrolist-foss\\.apk", "Metrolist\\.apk"),
        new Pick("Auxio", "Music saved on this display, by OxygenCobalt. 11 MB", "org.oxycblt.auxio", "OxygenCobalt/Auxio", "Auxio_v[0-9.]+\\.apk"),
        new Pick("LocalSend", "Files from your phone over Wi-Fi. 40 to 50 MB", "org.localsend.localsend_app", "localsend/localsend", "LocalSend-[0-9.]+-android-{abi}\\.apk"),
    };

    /** The newest version of each installed app, as last heard from GitHub. */
    private static final Map<String, String> newest = new ConcurrentHashMap<>();
    private static boolean checking;
    /** When that was, else 0. */
    private static long checked;

    private Picks() {}

    static Pick find(String pkg) {
        for (Pick p : ALL) if (p.pkg.equals(pkg)) return p;
        return null;
    }

    /** The newer version there is of an installed app, else null. */
    static String update(Context c, Pick p) {
        String there = newest.get(p.pkg);
        return there != null && Logic.newer(there, version(c, p)) ? there : null;
    }

    private static String version(Context c, Pick p) {
        try { return Logic.version(c.getPackageManager().getPackageInfo(p.pkg, 0).versionName); } catch (PackageManager.NameNotFoundException e) { return "0"; }
    }

    /** The version and the address of the newest file for this display. */
    static String[] look(Context c, Pick p) throws IOException {
        String site = "https://github.com/" + p.repo + "/releases/";
        String v = Logic.release(Install.address(c, site + "latest"));
        String[] files = new String[p.files.length];
        for (int i = 0; i < files.length; i++) files[i] = p.files[i].replace("{abi}", Logic.processor(Build.SUPPORTED_ABIS));
        String path = "releases/download/v" + v + "/";
        return new String[] {v, site + "download/v" + v + "/" + Logic.file(Install.page(c, site + "expanded_assets/v" + v), p.repo + "/" + path, files)};
    }

    /** Asks GitHub about the installed ones, at most every ten minutes. */
    static void check(Context any) {
        if (checking || checked != 0 && SystemClock.elapsedRealtime() - checked < 600000) return;
        Context c = any.getApplicationContext();
        checking = true;
        new Thread(() -> {
            boolean failed = false;
            for (Pick p : ALL) {
                if (!Apps.installed(c, p.pkg)) continue;
                try { newest.put(p.pkg, look(c, p)[0]); } catch (IOException | RuntimeException e) { failed = true; }
            }
            boolean wrong = failed;
            new Handler(Looper.getMainLooper()).post(() -> {
                checking = false;
                checked = wrong ? 0 : SystemClock.elapsedRealtime();
                if (wrong) Install.message = "Couldn't look for newer versions. Check the internet and the date";
                Auto.changed();
            });
        }).start();
    }
}
