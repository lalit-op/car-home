package org.swiftlauncher.core;

import android.content.Context;
import android.media.AudioManager;
import static android.media.AudioManager.*;

public final class Audio {
    private final AudioManager manager;
    public Audio(Context context) { manager = context.getSystemService(AudioManager.class); }
    public int value() { return manager.getStreamVolume(STREAM_MUSIC); }
    public int max() { return manager.getStreamMaxVolume(STREAM_MUSIC); }
    public boolean muted() { return manager.isStreamMute(STREAM_MUSIC); }
    public boolean fixed() { return manager.isVolumeFixed(); }
    public boolean change(int volume) {
        if (fixed()) return false;
        try {
            if (volume < 0) manager.adjustStreamVolume(STREAM_MUSIC, ADJUST_TOGGLE_MUTE, 0);
            else manager.setStreamVolume(STREAM_MUSIC, Drive.volume(volume, max()), 0);
            return true;
        } catch (SecurityException denied) { return false; }
    }
}
