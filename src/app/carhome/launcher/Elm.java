package app.carhome.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Talks to an ELM327 plug in the car's OBD-II socket. Plain Java with no Android in it, so ElmTest.java can check it on a computer.
 * It only ever asks: live values (service 01) and fault codes (03 and 07). It never clears a code or changes anything in the car.
 */
final class Elm {
    static final double UNKNOWN = Double.NaN;
    /** What the car says, or UNKNOWN. °C, volts, turns a minute, percent, km/h and litres an hour. */
    volatile double temp = UNKNOWN, volts = UNKNOWN, rpm = UNKNOWN, load = UNKNOWN, kmh = UNKNOWN, fuel = UNKNOWN;
    /** Fault codes, waiting ones marked with a "?" at the end. Null while the car has not told. */
    volatile List<String> codes;
    /** The fuel use has to be worked out from the size of the engine. */
    volatile boolean needsSize;

    private final InputStream in;
    private final OutputStream out;
    /** The values this car can give. */
    private final boolean[] has = new boolean[0x61];
    private boolean can, petrol = true;
    private int silent;

    Elm(InputStream in, OutputStream out) { this.in = in; this.out = out; }

    /** Greets the plug. Fails when something else answers. */
    void start() throws IOException {
        ask("ATZ", 6000);
        if (!ask("ATE0", 3000).contains("OK")) throw new IOException("Not an ELM327");
        for (String s : new String[] {"ATL0", "ATS0", "ATH0", "ATSP0"}) ask(s, 3000);
    }

    /** Looks for the engine computer, which only answers with the ignition on. The battery is known without it. */
    boolean car() throws IOException {
        silent = 0;
        temp = rpm = load = kmh = fuel = UNKNOWN;
        volts = volts(ask("ATRV", 3000));
        java.util.Arrays.fill(has, false);
        for (int base = 0; base <= 0x40; base += 0x20) {
            long mask = mask(ask(String.format(Locale.ROOT, "01%02X", base), base == 0 ? 20000 : 5000), base);
            if (base == 0 && mask == 0) return false;
            for (int i = 1; i <= 0x20; i++) has[base + i] = (mask >> 0x20 - i & 1) == 1;
            if (!has[base + 0x20]) break;
        }
        String protocol = ask("ATDPN", 3000).trim();
        can = !protocol.isEmpty() && "6789ABC".indexOf(protocol.charAt(protocol.length() - 1)) >= 0;
        int[] type = read(0x51);
        petrol = type == null || type[0] <= 3 || type[0] == 9 || type[0] == 0x11; // The sum below is wrong for diesel and gas.
        needsSize = petrol && !has[0x5E] && !has[0x10] && has[0x0B] && has[0x0F] && has[0x0C];
        return true;
    }

    /** Reads everything once. False when the engine computer has gone quiet, as it does when the ignition is turned off. */
    boolean values(double litres) throws IOException {
        int[] b = read(0x0C);
        rpm = b == null ? UNKNOWN : (b[0] * 256 + b[1]) / 4.0;
        int[] t = read(0x05);
        temp = t == null ? UNKNOWN : t[0] - 40;
        silent = b == null && t == null ? silent + 1 : 0;
        if (silent >= 3) return false;
        b = read(0x04);
        load = b == null ? UNKNOWN : b[0] * 100 / 255.0;
        b = read(0x0D);
        kmh = b == null ? UNKNOWN : b[0];
        b = read(0x42);
        volts = b == null ? volts(ask("ATRV", 3000)) : (b[0] * 256 + b[1]) / 1000.0;
        b = read(0x5E);
        if (b != null) { fuel = (b[0] * 256 + b[1]) / 20.0; return true; }
        b = petrol ? read(0x10) : null;
        double air = b == null ? UNKNOWN : (b[0] * 256 + b[1]) / 100.0;
        if (needsSize && litres > 0) {
            int[] pressure = read(0x0B), warmth = read(0x0F);
            if (pressure != null && warmth != null) air = air(rpm, pressure[0], warmth[0] - 40, litres);
        }
        fuel = litresPerHour(air);
        return true;
    }

    void readCodes() throws IOException {
        Set<String> all = new LinkedHashSet<>();
        List<String> stored = codes(ask("03", 8000), "43", can);
        if (stored == null) { codes = null; return; }
        all.addAll(stored);
        List<String> waiting = codes(ask("07", 8000), "47", can);
        if (waiting != null) for (String c : waiting) if (!stored.contains(c)) all.add(c + "?");
        codes = new ArrayList<>(all);
    }

    /** The bytes of one value, or null. */
    private int[] read(int pid) throws IOException { return has[pid] ? bytes(ask(String.format(Locale.ROOT, "01%02X", pid), 5000), pid, pid == 0x0C || pid == 0x10 || pid == 0x42 || pid == 0x5E ? 2 : 1) : null; }

    /** Sends one line and waits for the plug's ">". Bluetooth has no time limit of its own, so this one looks before it reads. */
    private String ask(String what, int ms) throws IOException {
        while (in.available() > 0) if (in.read() < 0) throw new IOException("Gone");
        out.write((what + "\r").getBytes("US-ASCII"));
        out.flush();
        StringBuilder s = new StringBuilder();
        long end = System.nanoTime() + ms * 1_000_000L;
        while (System.nanoTime() < end) {
            while (in.available() > 0) {
                int c = in.read();
                if (c < 0) throw new IOException("Gone");
                if (c == '>') return s.toString().toUpperCase(Locale.ROOT).replace(" ", "").replaceAll("SEARCHING\\.*|BUSINIT:?\\.*(OK)?", "");
                if (c != 0) s.append((char) c); // Some copies of the plug send stray zeros.
                if (s.length() > 4000) throw new IOException("Too long");
            }
            try { Thread.sleep(8); } catch (InterruptedException e) { throw new InterruptedIOException(); }
        }
        throw new IOException("No answer");
    }

    // ---- Reading the answers ----
    private static int hex(String s, int at) { return Integer.parseInt(s.substring(at, at + 2), 16); }

    static int[] bytes(String answer, int pid, int n) {
        String start = String.format(Locale.ROOT, "41%02X", pid);
        for (String l : answer.split("[\r\n]+")) {
            if (!l.startsWith(start) || !l.matches("[0-9A-F]{" + (4 + 2 * n) + ",}")) continue;
            int[] b = new int[n];
            for (int i = 0; i < n; i++) b[i] = hex(l, 4 + 2 * i);
            return b;
        }
        return null;
    }

    /** Which of the next 32 values there are. Several computers may answer, so all are put together. */
    static long mask(String answer, int base) {
        String start = String.format(Locale.ROOT, "41%02X", base);
        long all = 0;
        for (String l : answer.split("[\r\n]+")) if (l.startsWith(start) && l.matches("[0-9A-F]{12,}")) all |= Long.parseLong(l.substring(4, 12), 16);
        return all;
    }

    static double volts(String answer) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,2}\\.\\d{1,2})V").matcher(answer);
        return m.find() ? Double.parseDouble(m.group(1)) : UNKNOWN;
    }

    /** Newer cars (CAN) say how many codes there are and may split them over lines. Older ones send three to a line, filled up with zeros. */
    static List<String> codes(String answer, String service, boolean can) {
        List<String> messages = new ArrayList<>(), out = new ArrayList<>();
        StringBuilder split = new StringBuilder();
        int length = 0, splits = 0;
        for (String l : answer.split("[\r\n]+")) {
            if (can && l.matches("[0-9A-F]{3}")) { length = Integer.parseInt(l, 16) * 2; splits++; }
            else if (can && l.matches("[0-9A-F]:[0-9A-F]+")) split.append(l, 2, l.length());
            else if (l.startsWith(service) && l.matches("[0-9A-F]+")) messages.add(l);
        }
        if (splits > 1) return null; // Two computers at once: their lines can't be told apart.
        if (splits == 1) {
            if (split.length() < length || !split.toString().startsWith(service)) return null;
            messages.add(split.substring(0, length));
        }
        if (messages.isEmpty()) return !can && answer.contains("NODATA") ? out : null; // Older cars stay silent when there are none.
        for (String m : messages) {
            int at = can ? 4 : 2, end = m.length();
            if (can) { if (end < 4) return null; end = Math.min(end, 4 + hex(m, 2) * 4); }
            for (; at + 4 <= end; at += 4) {
                String c = m.substring(at, at + 4);
                if (c.equals("0000")) continue;
                int first = Integer.parseInt(c.substring(0, 1), 16);
                String code = "PCBU".charAt(first >> 2) + String.valueOf(first & 3) + c.substring(1);
                if (!out.contains(code)) out.add(code);
            }
        }
        return out;
    }

    /** Which part of the car a code is about. The exact cause takes a workshop. */
    static String about(String code) {
        char k = code.charAt(0), maker = code.charAt(1), part = code.charAt(2);
        if (k == 'C') return "Brakes, steering or suspension";
        if (k == 'B') return "Body, such as airbags or doors";
        if (k == 'U') return "Wiring between the car's computers";
        if (maker == '1' || maker == '3' && part < '4') return "Set by the car's maker. Ask a workshop";
        if (maker != '0') return "Engine or gearbox";
        return part == '3' ? "Ignition or misfire" : part == '4' ? "Exhaust and emissions" : part == '5' ? "Speed or idle control" : part == '6' ? "Engine computer"
            : part >= '7' && part <= '9' ? "Gearbox" : part <= '2' ? "Fuel and air supply" : "Engine or gearbox";
    }

    // ---- Fuel use ----
    /** Grams of air a second, from the pressure (kPa) and warmth in the intake. A petrol engine fills to about 80%. */
    static double air(double rpm, double kpa, double celsius, double litres) { return rpm / 120 * litres * .8 * kpa * 28.97 / (8.314 * (celsius + 273.15)); }

    /** Petrol burns with 14.7 times its weight in air, and a litre weighs 745 g. */
    static double litresPerHour(double airGrams) { return airGrams * 3600 / 14.7 / 745; }

    // ---- Warnings ----
    /** Warns only about what lasts: starting the engine always pulls the battery down for a moment. */
    static final class Watch {
        private long lowSince;
        private boolean hot;

        /** A short warning, or null. */
        String check(long ms, Elm e) {
            hot = e.temp >= (hot ? 106 : 112);
            boolean running = e.rpm > 400;
            // The plug itself measures up to half a volt wrong, so these limits are on the careful side.
            boolean low = e.volts > 5 && e.volts < (running ? 12.2 : 11.5);
            if (!low) lowSince = 0; else if (lowSince == 0) lowSince = Math.max(1, ms);
            return hot ? "Engine too hot" : lowSince != 0 && ms - lowSince >= 60000 ? running ? "Battery not charging" : "Battery is low" : null;
        }
    }
}
