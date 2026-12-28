package app.carhome.launcher;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Keeps in touch with an ELM327 plug over Bluetooth or the plug's own Wi-Fi. Off until the driver chooses a plug. What it reads stays on this display. */
final class Obd {
    static final String NAME = "Engine data", WIFI = "wifi";
    static final int OFF = 0, LOOKING = 1, NO_PLUG = 2, NO_CAR = 3, LIVE = 4;
    /** Litres. 0 is not chosen. */
    static final float[] SIZES = {0, .6f, .8f, 1, 1.2f, 1.3f, 1.4f, 1.5f, 1.6f, 1.8f, 2, 2.2f, 2.4f, 2.5f, 2.7f, 3, 3.5f, 4, 5};
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    /** Where nearly every Wi-Fi plug listens. */
    private static final String HOST = "192.168.0.10";
    private static final int PORT = 35000;

    static volatile int state = OFF;
    /** The newest values, or null before the first connection. */
    static volatile Elm car;
    /** What the driver should know, or null. */
    static volatile String warning;
    /** The page is open: read faster. Home is in front: no pop-up needed. */
    static volatile boolean open, home;
    /** Read the fault codes again. */
    static volatile boolean again;
    private static volatile Worker worker;

    private Obd() {}

    static final class Plug { String name, id; }

    static String plug(Context c) { return Store.prefs(c).getString("obd", null); }

    static String name(Context c) { return Store.prefs(c).getString("obd name", "Wi-Fi plug"); }

    static float litres(Context c) { return Store.prefs(c).getFloat("engine", 0); }

    static void choose(Context c, String id, String name) {
        stop();
        if (id == null) Store.prefs(c).edit().remove("obd").remove("obd name").apply();
        else Store.prefs(c).edit().putString("obd", id).putString("obd name", name).apply();
        start(c);
    }

    static boolean hasBluetooth() { return BluetoothAdapter.getDefaultAdapter() != null; }

    /** Android 12 and newer ask the driver before an app may use paired devices. */
    static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 31 || Old.allowed(c, Manifest.permission.BLUETOOTH_CONNECT); }

    /** Paired devices, those that sound like a plug first. */
    static List<Plug> paired() {
        List<Plug> out = new ArrayList<>();
        try {
            int first = 0;
            for (BluetoothDevice d : BluetoothAdapter.getDefaultAdapter().getBondedDevices()) {
                Plug p = new Plug();
                p.id = d.getAddress();
                p.name = d.getName() == null ? p.id : d.getName();
                if (p.name.toUpperCase(java.util.Locale.ROOT).matches(".*(OBD|ELM|V-?LINK|ICAR|SCAN|VGATE|KONNWEI|VEEPEAK).*")) out.add(first++, p); else out.add(p);
            }
        } catch (RuntimeException e) { /* Bluetooth is off or not allowed: the page says what to do. */ }
        return out;
    }

    static synchronized void start(Context any) {
        Context c = any.getApplicationContext();
        String id = plug(c);
        if (id == null || worker != null) return;
        state = LOOKING;
        worker = new Worker(c, id);
        worker.start();
    }

    static synchronized void stop() {
        Worker w = worker;
        worker = null;
        state = OFF;
        car = null;
        warning = null;
        if (w != null) { w.interrupt(); w.close(); }
    }

    private static final class Worker extends Thread {
        private final Context c;
        private final String id;
        private final Elm.Watch watch = new Elm.Watch();
        private volatile Closeable socket;
        private InputStream in;
        private OutputStream out;

        Worker(Context c, String id) { super("obd"); this.c = c; this.id = id; }

        private boolean on() { return worker == this; }

        private void state(int s) { if (on()) state = s; }

        void close() {
            Closeable s = socket;
            socket = null;
            if (s != null) try { s.close(); } catch (IOException e) { /* Closed enough. */ }
        }

        @Override public void run() {
            int wait = 5000;
            while (on()) {
                try {
                    connect();
                    if (!on()) return;
                    Elm e = new Elm(in, out);
                    e.start();
                    car = on() ? e : null;
                    wait = 5000;
                    while (on()) {
                        if (e.car()) follow(e);
                        state(NO_CAR);
                        warn(e);
                        nap(5000);
                    }
                } catch (IOException | RuntimeException e) {
                    state(NO_PLUG);
                    if (on()) warning = null;
                } catch (InterruptedException e) {
                    return;
                } finally {
                    close();
                }
                try { nap(wait); } catch (InterruptedException e) { return; }
                wait = Math.min(30000, wait * 2); // A plug that isn't there needn't be looked for all the time.
            }
        }

        private void nap(int ms) throws InterruptedException { Thread.sleep(ms); }

        private void follow(Elm e) throws IOException, InterruptedException {
            long codes = 0;
            while (on() && e.values(litres(c))) {
                state(LIVE);
                warn(e);
                long t = SystemClock.elapsedRealtime();
                if (codes == 0 || again || t - codes > 600000) { again = false; e.readCodes(); codes = t; }
                for (int i = 0; i < 50 && !(open && i >= 5) && !again; i++) nap(100);
            }
        }

        private void warn(Elm e) {
            String now = watch.check(SystemClock.elapsedRealtime(), e), before = warning;
            if (!on()) return;
            warning = now;
            // Over the map as well, but once each time.
            if (now != null && !now.equals(before) && !home) new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(c, now, Toast.LENGTH_LONG).show());
        }

        private void connect() throws IOException {
            if (id.equals(WIFI)) { wifi(); return; }
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null || !a.isEnabled()) throw new IOException("Bluetooth is off");
            BluetoothDevice d = a.getRemoteDevice(id);
            IOException last = null;
            // Cheap plugs differ in what they accept: a safe connection, a simple one, or only their first channel by number.
            for (int way = 0; way < 3 && on(); way++) {
                try {
                    BluetoothSocket s = way == 0 ? d.createRfcommSocketToServiceRecord(SERIAL) : way == 1 ? d.createInsecureRfcommSocketToServiceRecord(SERIAL)
                        : (BluetoothSocket) BluetoothDevice.class.getMethod("createRfcommSocket", int.class).invoke(d, 1);
                    socket = s;
                    s.connect();
                    in = s.getInputStream();
                    out = s.getOutputStream();
                    return;
                } catch (IOException e) {
                    last = e;
                    close();
                } catch (ReflectiveOperationException e) { /* Not in this version of Android. */ }
            }
            throw last != null ? last : new IOException("Stopped");
        }

        /** The plug's Wi-Fi has no internet, so Android may prefer mobile data. This asks for Wi-Fi by name. */
        private void wifi() throws IOException {
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Socket s = null;
            for (Network n : m.getAllNetworks()) {
                NetworkCapabilities k = m.getNetworkCapabilities(n);
                if (k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) s = n.getSocketFactory().createSocket();
            }
            if (s == null) throw new IOException("No Wi-Fi");
            socket = s;
            s.connect(new InetSocketAddress(HOST, PORT), 5000);
            s.setTcpNoDelay(true);
            in = s.getInputStream();
            out = s.getOutputStream();
        }
    }
}
