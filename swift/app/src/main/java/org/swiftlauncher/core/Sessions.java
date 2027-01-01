package org.swiftlauncher.core;

import android.content.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.SystemClock;
import java.util.List;
import java.util.Locale;
import static android.media.session.PlaybackState.*;

public final class Sessions extends MediaController.Callback {
    public interface Listener { void changed(MediaMetadata track, PlaybackState state, boolean access); }

    private final MediaSessionManager manager;
    private final ComponentName service;
    private final Listener listener;
    private final MediaSessionManager.OnActiveSessionsChangedListener changes = this::choose;
    private MediaController player;
    private boolean watching;
    private String preferred;

    public Sessions(Context context, Listener listener) {
        this.listener = listener;
        manager = context.getSystemService(MediaSessionManager.class);
        service = new ComponentName(context, MediaAccess.class);
    }

    public void start(String component) {
        stop();
        ComponentName app = ComponentName.unflattenFromString(component);
        preferred = app == null ? "" : app.getPackageName();
        try {
            manager.addOnActiveSessionsChangedListener(changes, service);
            watching = true;
            choose(manager.getActiveSessions(service));
        } catch (SecurityException denied) {
            stop();
            listener.changed(null, null, false);
        }
    }

    public void stop() {
        if (watching) manager.removeOnActiveSessionsChangedListener(changes);
        watching = false;
        if (player != null) player.unregisterCallback(this);
        player = null;
    }

    private void choose(List<MediaController> controllers) {
        if (!watching) return;
        MediaController selected = null;
        int best = -1;
        if (controllers != null) for (MediaController c : controllers) {
            PlaybackState state = c.getPlaybackState();
            int score = (state != null && state.getState() == STATE_PLAYING ? 2 : 0)
                    + (preferred.equals(c.getPackageName()) ? 1 : 0);
            if (score > best) {
                selected = c;
                best = score;
            }
        }
        if (player != null) player.unregisterCallback(this);
        player = selected;
        if (player != null) player.registerCallback(this);
        publish();
    }

    private void publish() {
        if (watching) listener.changed(player == null ? null : player.getMetadata(),
                player == null ? null : player.getPlaybackState(), true);
    }

    @Override public void onMetadataChanged(MediaMetadata metadata) { publish(); }
    @Override public void onPlaybackStateChanged(PlaybackState state) { publish(); }
    @Override public void onSessionDestroyed() {
        if (!watching) return;
        try { choose(manager.getActiveSessions(service)); }
        catch (SecurityException e) { stop(); listener.changed(null, null, false); }
    }

    public static long position(PlaybackState state) {
        if (state == null || state.getPosition() < 0) return -1;
        long elapsed = state.getLastPositionUpdateTime() > 0
                ? Math.max(0, SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime()) : 0;
        return Math.max(0, state.getPosition() + (state.getState() == STATE_PLAYING
                ? (long)(elapsed * state.getPlaybackSpeed()) : 0));
    }

    public boolean command(long action, long position) {
        if (player == null) return false;
        PlaybackState state = player.getPlaybackState();
        if (state == null) return false;
        MediaController.TransportControls controls = player.getTransportControls();
        if (action == ACTION_PLAY_PAUSE) {
            action = state.getState() == STATE_PLAYING ? ACTION_PAUSE : ACTION_PLAY;
            if ((state.getActions() & (action | ACTION_PLAY_PAUSE)) == 0) return false;
        } else if ((state.getActions() & action) == 0) return false;
        if (action == ACTION_PLAY) controls.play();
        else if (action == ACTION_PAUSE) controls.pause();
        else if (action == ACTION_SKIP_TO_NEXT) controls.skipToNext();
        else if (action == ACTION_SKIP_TO_PREVIOUS) controls.skipToPrevious();
        else if (action == ACTION_SEEK_TO) controls.seekTo(Math.max(0, position));
        else return false;
        return true;
    }

    // Framework TransportControls has no standard repeat/shuffle commands on Oreo.
    public static PlaybackState.CustomAction custom(PlaybackState state, String key) {
        if (state != null) for (PlaybackState.CustomAction item : state.getCustomActions()) {
            if (item.getAction().toLowerCase(Locale.ROOT).contains(key)) return item;
        }
        return null;
    }

    public void send(PlaybackState.CustomAction action) {
        if (player != null) player.getTransportControls().sendCustomAction(action, action.getExtras());
    }
}
