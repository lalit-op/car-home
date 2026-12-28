package app.carhome.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.io.File;

/** An optional greeting, once after the car starts: when the display starts, or wakes up if it only sleeps while the car is off. Skipped after a short stop and when muted. */
final class Welcome {
    static final int OFF = 0, SPOKEN = 1, OWN = 2, RECORDED = 3;
    private static final String LINE = "Welcome aboard. All systems are ready. Please fasten your seatbelt, and enjoy the drive.";
    /** Kept here while it plays, or Android may throw it away halfway. */
    private static MediaPlayer playing;
    private static BroadcastReceiver waking;
    private Welcome() {}

    static File file(Context c) { return new File(c.getFilesDir(), "welcome"); }

    static int choice(Context c) { return Store.prefs(c).getInt("voice", OFF); }

    static void maybe(Context c) {
        int boot = Old.boot(c);
        boolean heard = Store.prefs(c).getInt("boot", -1) == boot;
        if (heard) { woke(c); return; } // Some displays close every app before they sleep.
        Store.prefs(c).edit().putInt("boot", boot).putLong("slept", slept()).apply();
        // Later than three minutes is not a startup: the app was just installed or restarted.
        if (choice(c) == OFF || SystemClock.elapsedRealtime() > 180000 || Store.prefs(c).getBoolean("muted", false)) return;
        long alive = Store.prefs(c).getLong("alive", 0);
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(new Runnable() {
            private int tries;
            @Override public void run() {
                // The clock may be wrong until the display is online. Wait a little for it, to tell a short stop from a new drive.
                if (alive > 0 && Store.now() < alive && tries++ < 20) { h.postDelayed(this, 1000); return; }
                if (Logic.welcome(Store.now(), alive) && !Store.prefs(c).getBoolean("muted", false)) play(c, null);
            }
        }, 1500);
    }

    static void listen(Context any) {
        if (waking != null) return;
        waking = new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { woke(any.getApplicationContext()); } };
        any.getApplicationContext().registerReceiver(waking, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }

    static void stop(Context any) {
        if (waking != null) any.getApplicationContext().unregisterReceiver(waking);
        waking = null;
    }

    /** How long the display has been asleep since it started, all together. Doesn't depend on its clock, and stands still while the car is on. */
    private static long slept() { return SystemClock.elapsedRealtime() - SystemClock.uptimeMillis(); }

    private static void woke(Context c) {
        long now = slept(), before = Store.prefs(c).getLong("slept", now);
        Store.prefs(c).edit().putLong("slept", now).apply();
        if (choice(c) == OFF || !Logic.newDrive(before, now)) return;
        // Time for the sound to wake up as well, and for GPS to tell a parked car from one on the road with its screen just switched on.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            boolean ours = Obd.home || Home.on(c); // Not on a phone where Car Home is only being tried out.
            if (ours && DriveService.kmh < 10 && !Store.prefs(c).getBoolean("muted", false)) play(c, null);
        }, 3000);
    }

    /** failed runs when there is nothing on this display that can say it. */
    static void play(Context c, Runnable failed) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        AudioManager.OnAudioFocusChangeListener f = change -> {};
        if (choice(c) == OWN || choice(c) == RECORDED) {
            int session = am.generateAudioSessionId();
            MediaPlayer p = choice(c) == OWN ? MediaPlayer.create(c, Uri.fromFile(file(c)), null, a, session) : MediaPlayer.create(c, R.raw.welcome, a, session);
            if (p == null) { if (failed != null) failed.run(); return; }
            p.setOnCompletionListener(x -> { x.release(); playing = null; am.abandonAudioFocus(f); });
            am.requestAudioFocus(f, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            playing = p;
            p.start();
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        TextToSpeech[] t = new TextToSpeech[1];
        t[0] = new TextToSpeech(c, status -> main.post(() -> {
            if (status != TextToSpeech.SUCCESS || t[0].setLanguage(java.util.Locale.ENGLISH) < 0) {
                t[0].shutdown();
                if (failed != null) failed.run();
                return;
            }
            t[0].setAudioAttributes(a);
            t[0].setSpeechRate(.92f);
            t[0].setOnUtteranceProgressListener(new UtteranceProgressListener() {
                private void end() { main.post(() -> { am.abandonAudioFocus(f); t[0].shutdown(); }); }
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { end(); }
                @Override public void onError(String id) { end(); }
            });
            am.requestAudioFocus(f, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            if (t[0].speak(LINE, TextToSpeech.QUEUE_FLUSH, null, "welcome") != TextToSpeech.SUCCESS) { am.abandonAudioFocus(f); t[0].shutdown(); }
        }));
    }
}
