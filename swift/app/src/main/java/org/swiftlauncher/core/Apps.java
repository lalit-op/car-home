package org.swiftlauncher.core;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import java.util.*;
import static org.swiftlauncher.core.Preferences.Key;

public final class Apps {
    private final Activity host;
    private final PackageManager pm;
    private final Preferences prefs;
    private int speed = -1;

    public Apps(Activity host, Preferences prefs) {
        this.host = host;
        this.prefs = prefs;
        pm = host.getPackageManager();
    }

    public void motion(int kmh) { speed = kmh; }

    public static final class Entry {
        public final ResolveInfo info;
        public final String name, id;
        Entry(ResolveInfo info, PackageManager pm) {
            this.info = info;
            name = info.loadLabel(pm).toString();
            id = new ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString();
        }
    }

    public List<Entry> installed() {
        List<Entry> entries = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            if (r.activityInfo.exported && !host.getPackageName().equals(r.activityInfo.packageName))
                entries.add(new Entry(r, pm));
        }
        entries.sort(Comparator.comparing((Entry e) -> !prefs.favorite(e.id))
                .thenComparing(e -> e.name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    public boolean open(Intent intent) {
        if (intent == null) return false;
        try {
            host.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    public boolean launch(String id) {
        ComponentName target = ComponentName.unflattenFromString(id);
        if (target == null || (speed > 0 && (id.equals(prefs.get(Key.VIDEOS))
                || target.getPackageName().equals("com.google.android.youtube")))) return false;
        return open(Intent.makeMainActivity(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    }

    public boolean shortcut(Key key) {
        if (key == Key.VIDEOS && speed > 0) return false;
        if (!prefs.get(key).isEmpty()) return launch(prefs.get(key));
        switch (key) {
            case BLUETOOTH:
                return pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
                        && open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            case AUTO:
                return open(pm.getLaunchIntentForPackage("com.google.android.projection.gearhead"));
            case MUSIC: return open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC));
            case VIDEOS: return open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, "android.intent.category.APP_VIDEO"))
                    || open(new Intent(Intent.ACTION_VIEW).setType("video/*"));
            case RADIO:
                for (String pkg : new String[]{"com.android.fmradio", "com.ts.MainUI.radio", "com.syu.radio"})
                    if (open(pm.getLaunchIntentForPackage(pkg))) return true;
                return false;
            default: return false;
        }
    }
}
