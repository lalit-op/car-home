package org.swiftlauncher.host;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import org.swiftlauncher.R;
import org.swiftlauncher.core.*;
import java.util.concurrent.*;
import java.text.DateFormat;
import static android.media.session.PlaybackState.*;
import static org.swiftlauncher.core.Preferences.Key.*;
import static org.swiftlauncher.core.Preferences.Option.*;

/** Replaceable integration host. All device APIs live in core. */
public final class Dashboard extends Activity implements Gps.Listener, Sessions.Listener {
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    Preferences prefs;
    Apps apps;
    Maps maps;
    Weather weather;
    String diagnostics = "";
    private Gps gps;
    private Audio audio;
    private Sessions sessions;
    private boolean nav, visible;
    private int ink, accent, surface;
    private float unit;
    private Meter meter;
    private TextView status, conditions, title, artist, mute, play, repeat, shuffle;
    private SeekBar progress, volume;
    private ImageView art;
    private PlaybackState playback;
    private long duration;
    private LinearLayout tools;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = new Preferences(this);
        apps = new Apps(this, prefs);
        audio = new Audio(this);
        maps = new Maps(this);
        sessions = new Sessions(this, this);
        gps = new Gps(this, this);
        weather = new Weather(this, this::conditions);
        render(state != null && state.getBoolean("nav"));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("nav", nav);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            if (volume != null) syncVolume();
        }
    }

    private <T extends View> T add(LinearLayout parent, T view, float weight) {
        boolean row = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(row ? 0 : -1, row ? -1 : 0, weight);
        int margin = Math.max(2, (int)(3*unit));
        params.setMargins(margin, margin, margin, margin);
        parent.addView(view, params);
        return view;
    }

    private TextView label(LinearLayout parent, String value, int size, float weight) {
        TextView t = add(parent, new TextView(this), weight);
        t.setText(value);
        t.setTextColor(ink);
        t.setTextSize(0, size*unit);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView button(LinearLayout parent, String name, float weight, Runnable action) {
        TextView b = label(parent, name, 15, weight);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(surface);
        bg.setCornerRadius(10*unit);
        bg.setStroke(1, accent);
        b.setBackground(bg);
        b.setFocusable(true);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void clock(LinearLayout parent, String format, int size, float weight) {
        TextClock clock = add(parent, new TextClock(this), weight);
        clock.setFormat12Hour(format);
        clock.setFormat24Hour(format);
        clock.setGravity(Gravity.CENTER);
        clock.setTextSize(0, size*unit);
        clock.setTextColor(ink);
    }

    void render(boolean navigation) {
        nav = navigation;
        boolean night = prefs.get(NIGHT);
        ink = night ? Color.WHITE : 0xff092342;
        accent = prefs.get(ACCENT).isEmpty() ? 0xff29aaff : Color.parseColor(prefs.get(ACCENT));
        surface = night ? 0xff102947 : 0xffe5f3ff;
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        unit = Math.min(screen.widthPixels/800f, screen.heightPixels/480f);
        setContentView(R.layout.core_host);
        LinearLayout left = findViewById(R.id.player);
        LinearLayout drive = findViewById(R.id.drive);
        tools = findViewById(R.id.tools);
        LinearLayout bar = findViewById(R.id.bar);
        ((View) left.getParent().getParent()).setBackgroundColor(night ? 0xff051124 : 0xfff5faff);
        if (nav) {
            drive.setVisibility(View.GONE);
            bar.setVisibility(View.GONE);
            ((LinearLayout.LayoutParams) tools.getLayoutParams()).weight = 70;
        }
        clock(nav ? left : drive, "HH:mm", 32, 1);
        clock(nav ? left : drive, "EEE, d MMM yyyy", 15, .6f);
        art = add(left, new ImageView(this), nav ? 3 : 2.3f);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setOnClickListener(v -> shortcut(MUSIC));
        title = label(left, "", 18, .7f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setOnClickListener(v -> open(Access.mediaSettings()));
        artist = label(left, "", 14, .55f);
        progress = add(left, new SeekBar(this), .65f);
        progress.setMax(1000);
        progress.setOnSeekBarChangeListener(new Slider() {
            public void onStopTrackingTouch(SeekBar s) {
                command(ACTION_SEEK_TO, duration*s.getProgress()/1000);
            }
        });
        LinearLayout keys = add(left, new LinearLayout(this), 1);
        repeat = button(keys, "↻", 1, () -> custom("repeat"));
        button(keys, "◀◀", 1.4f, () -> command(ACTION_SKIP_TO_PREVIOUS, 0));
        play = button(keys, "Play", 1.6f, () -> command(ACTION_PLAY_PAUSE, 0));
        button(keys, "▶▶", 1.4f, () -> command(ACTION_SKIP_TO_NEXT, 0));
        shuffle = button(keys, "Mix", 1, () -> custom("shuffle"));
        if (nav) {
            button(left, "Home", 1, () -> render(false));
            label(tools, "Google Maps", 28, 1);
            TextView detail = label(tools, maps.diagnostics(), 15, 4);
            detail.setSingleLine(false);
            detail.setTextIsSelectable(true);
            button(tools, "Navigation options", 1, () -> navigation(""));
        } else {
            shortcuts(left);
            meter = add(drive, new Meter(this, accent, ink), 5);
            status = label(drive, "", 14, .65f);
            status.setOnClickListener(v -> location());
            ImageView car = add(drive, new ImageView(this), 2.2f);
            car.setOnClickListener(v -> chooseImage());
            if (prefs.get(CAR).isEmpty()) {
                car.setVisibility(View.GONE);
                button(drive, "Choose car image", .95f, this::chooseImage);
            } else loadImage(car);
            button(tools, "Google Maps", 1, () -> navigation(""));
            button(tools, "Navigate home", 1, () -> {
                if (prefs.get(HOME).isEmpty()) new Options(this).edit(HOME);
                else navigation(prefs.get(HOME));
            });
            label(tools, prefs.get(HOME).isEmpty() ? "Set home address" : prefs.get(HOME), 13, .5f)
                    .setOnClickListener(v -> new Options(this).edit(HOME));
            conditions = label(tools, "", 16, 3.5f);
            conditions.setSingleLine(false);
            conditions.setOnClickListener(v -> new Options(this).weather());
            label(tools, "Open-Meteo · CAMS", 13, .5f).setTextColor(accent);
            label(bar, "Drive Safe", 16, 1.2f).setTextColor(accent);
            mute = button(bar, "Mute", 1, () -> adjust(-1));
            volume = add(bar, new SeekBar(this), 3);
            volume.setMax(audio.max());
            volume.setEnabled(!audio.fixed());
            volume.setOnSeekBarChangeListener(new Slider() {
                public void onProgressChanged(SeekBar s, int value, boolean touch) {
                    if (touch) adjust(value);
                }
            });
            button(bar, "Phone", 1, () -> open(new Intent(Intent.ACTION_DIAL)));
            button(bar, "Assistant", 1.2f, () -> open(new Intent(Intent.ACTION_VOICE_COMMAND)));
            button(bar, "Settings", 1, () -> new Options(this).show());
            syncVolume();
        }
        if (visible) resumeCore();
    }

    private void shortcuts(LinearLayout left) {
        String[] names = {"Videos","Music","Radio","Bluetooth","Android Auto","All Apps"};
        Preferences.Key[] keys = {VIDEOS,MUSIC,RADIO,BLUETOOTH,AUTO};
        for (int i=0; i<6; i+=2) {
            LinearLayout row = add(left, new LinearLayout(this), 1);
            for (int j=i; j<i+2; j++) {
                int index = j;
                TextView tile = button(row, names[j], 1, () -> {
                    if (index == 5) new Options(this).drawer(null);
                    else shortcut(keys[index]);
                });
                if (j < 5) tile.setOnLongClickListener(v -> {
                    new Options(this).drawer(keys[index]);
                    return true;
                });
            }
        }
    }

    private void navigation(String destination) {
        if (!nav) render(true);
        if (!maps.installed()) { toast("Google Maps is not installed or enabled"); return; }
        AlertDialog.Builder choice = new AlertDialog.Builder(this).setTitle("Google Maps")
                .setMessage("Window bounds are a request. Firmware can still open Maps fullscreen. "
                        + "For split screen, first put this launcher in split mode from Recents if supported.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("External Maps", (d,i) -> launch(Maps.Mode.EXTERNAL, destination));
        if (isInMultiWindowMode())
            choice.setPositiveButton("Adjacent", (d,i) -> launch(Maps.Mode.ADJACENT, destination));
        else if (maps.advertised() || maps.enabled())
            choice.setPositiveButton("Try 70% window", (d,i) -> launch(Maps.Mode.WINDOW, destination));
        else choice.setTitle("Freeform unavailable");
        choice.show();
    }

    private void launch(Maps.Mode mode, String destination) {
        Rect bounds = new Rect();
        int[] point = new int[2];
        tools.getLocationOnScreen(point);
        bounds.set(point[0], point[1], point[0]+tools.getWidth(), point[1]+tools.getHeight());
        if (!maps.launch(mode, bounds, destination)) toast("Maps request unavailable on this device");
    }

    void chooseImage() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE), 7);
        } catch (ActivityNotFoundException e) { toast("No image picker"); }
    }

    void releaseImage() {
        if (prefs.get(CAR).isEmpty()) return;
        try {
            getContentResolver().releasePersistableUriPermission(Uri.parse(prefs.get(CAR)),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {}
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 7 || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri uri = data.getData();
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!uri.toString().equals(prefs.get(CAR))) releaseImage();
            prefs.set(CAR, uri.toString());
            render(false);
        } catch (SecurityException denied) { toast("Image provider denied permanent access"); }
    }

    private void loadImage(ImageView target) {
        Uri uri = Uri.parse(prefs.get(CAR));
        worker.execute(() -> {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try {
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, options);
                }
                options.inJustDecodeBounds = false;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight)/options.inSampleSize > 1600)
                    options.inSampleSize *= 2;
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                    runOnUiThread(() -> target.setImageBitmap(bitmap));
                }
            } catch (java.io.IOException | RuntimeException e) {
                runOnUiThread(() -> toast("Reselect car image"));
            }
        });
    }

    private void command(long action, long pos) {
        if (!sessions.command(action, pos)) toast("No supported session. Check notification access.");
    }

    private void custom(String name) {
        PlaybackState.CustomAction action = Sessions.custom(playback, name);
        if (action != null) sessions.send(action);
    }

    @Override public void changed(MediaMetadata track, PlaybackState state, boolean access) {
        playback = state;
        duration = track == null ? 0 : track.getLong(MediaMetadata.METADATA_KEY_DURATION);
        android.media.MediaDescription desc = track == null ? null : track.getDescription();
        title.setText(!access ? "Enable music access" : desc == null ? "No active track" : desc.getTitle());
        artist.setText(desc == null ? "" : desc.getSubtitle());
        art.setImageBitmap(desc == null ? null : desc.getIconBitmap());
        if (art.getDrawable() == null) art.setImageResource(android.R.drawable.ic_media_play);
        play.setText(state != null && state.getState() == STATE_PLAYING ? "Pause" : "Play");
        repeat.setVisibility(Sessions.custom(state, "repeat") == null ? View.GONE : View.VISIBLE);
        shuffle.setVisibility(Sessions.custom(state, "shuffle") == null ? View.GONE : View.VISIBLE);
        progress.setEnabled(duration > 0 && state != null && (state.getActions() & ACTION_SEEK_TO) != 0);
        tick.run();
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            handler.removeCallbacks(this);
            if (!visible || duration <= 0) { progress.setProgress(0); return; }
            if (!progress.isPressed()) progress.setProgress((int)(Sessions.position(playback)*1000/duration));
            if (playback != null && playback.getState() == STATE_PLAYING) handler.postDelayed(this, 1000);
        }
    };

    private void adjust(int value) {
        if (!audio.change(value)) toast("System volume is fixed or restricted");
        syncVolume();
    }

    private void syncVolume() {
        if (nav) return;
        volume.setProgress(audio.value());
        mute.setText(audio.muted() ? "Unmute" : "Mute");
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        boolean result = super.onKeyUp(code, event);
        if (code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP)
            handler.postDelayed(this::syncVolume, 100);
        return result;
    }

    private abstract static class Slider implements SeekBar.OnSeekBarChangeListener {
        public void onProgressChanged(SeekBar s, int value, boolean touch) {}
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) {}
    }

    @Override public void onSpeed(int speed, boolean miles, String message) {
        apps.motion(speed);
        diagnostics = speed < 0 ? message : "GPS · " + speed + " km/h";
        if (!nav) {
            meter.set(speed, prefs.get(SMOOTH));
            status.setText(speed < 0 ? message : "GPS");
        }
    }

    @Override public void onFix(double lat, double lon) { weather.fix(lat, lon); }

    private void conditions(Weather.Report report, boolean cached) {
        if (nav) return;
        if (report == null) { conditions.setText("Weather unavailable"); return; }
        conditions.setText(report.location + "\n\n" + report.celsius + " °C  " + report.condition()
                + "\nUS AQI " + (report.aqi < 0 ? "" : report.aqi) + "\n" + report.category()
                + "\n\n" + (cached ? "Cached " : "Updated ")
                + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(report.time));
    }

    void location() {
        if (Access.precise(this)) open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        else Access.request(this);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != Access.LOCATION) return;
        if (Access.precise(this)) gps.start(false);
        else toast("Precise GPS unavailable. Check app permissions in Settings.");
    }

    void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    void open(Intent intent) { if (!apps.open(intent)) toast("Unavailable on this device"); }
    private void shortcut(Preferences.Key key) {
        if (!apps.shortcut(key)) toast("Unavailable or restricted in motion. Hold to assign an app.");
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); render(false); }
    @Override public void onBackPressed() { if (nav) render(false); }
    @Override protected void onStart() { super.onStart(); visible = true; }
    @Override protected void onResume() { super.onResume(); resumeCore(); }

    void resumeCore() {
        sessions.start(prefs.get(MUSIC));
        if (!nav) {
            syncVolume();
            conditions.setText(prefs.get(WEATHER) ? "Waiting for location" : "Set up weather");
            if (prefs.get(WEATHER)) weather.start(prefs.get(LOCATION));
            else weather.stop();
            gps.start(false);
        } else {
            weather.stop();
            gps.stop();
        }
    }

    @Override protected void onStop() {
        visible = false;
        sessions.stop();
        handler.removeCallbacksAndMessages(null);
        gps.stop();
        weather.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        weather.close();
        worker.shutdownNow();
        super.onDestroy();
    }
}
