package com.senza.addons;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Semua logika fitur Senza Addon's. Berjalan di proses com.android.settings (uid system). */
public final class SenzaCore {
    public static final String PREFS = "senza_addons";
    private SenzaCore() {}

    public static final String[][] DNS = {
        {"Otomatis", ""},
        {"Cloudflare", "one.one.one.one"},
        {"Google", "dns.google"},
        {"Quad9", "dns.quad9.net"},
        {"AdGuard", "dns.adguard-dns.com"},
        {"OpenDNS", "dns.opendns.com"}
    };

    public static class Res { public int code = -1; public String out = ""; }

    public static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, 0); }

    public static void async(Runnable r) { new Thread(r, "senza-worker").start(); }

    // ---------- shell ----------
    private static Res run(String[] cmd) {
        Res r = new Res();
        try {
            Process p = Runtime.getRuntime().exec(cmd);
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            if (!p.waitFor(60, TimeUnit.SECONDS)) { p.destroy(); }
            else r.code = p.exitValue();
            r.out = sb.toString().trim();
        } catch (Throwable t) { r.out = String.valueOf(t); }
        return r;
    }
    /** Perintah root (sysfs, setprop, service). */
    public static Res su(String cmd) { return run(new String[]{"su", "-c", cmd}); }
    /** Perintah biasa (am/pm) - uid system punya izin FORCE_STOP_PACKAGES. */
    public static Res sh(String cmd) { return run(new String[]{"sh", "-c", cmd}); }

    public static String cat(String path) { return su("cat " + path + " 2>/dev/null").out.trim(); }
    public static boolean hasRoot() { return su("id -u").out.trim().equals("0"); }

    // ---------- 1. Tap rotation ----------
    public static void setTapRotationDisabled(Context c, boolean disabled) {
        int v = disabled ? 0 : 1;
        try { Settings.Secure.putInt(c.getContentResolver(), "show_rotation_suggestions", v); }
        catch (Throwable t) { sh("settings put secure show_rotation_suggestions " + v); }
        sp(c).edit().putBoolean("tap_disabled", disabled).apply();
    }

    // ---------- 2/4. CPU & GPU ----------
    public static class Node {
        public String path, name; public boolean gpu;
        public List<Long> freqs = new ArrayList<>();
        public List<String> govs = new ArrayList<>();
        String fMin, fMax, fGov;
    }

    public static List<Node> detectNodes() {
        List<Node> out = new ArrayList<>();
        for (String p : su("ls -d /sys/devices/system/cpu/cpufreq/policy* 2>/dev/null").out.split("\n")) {
            p = p.trim(); if (p.isEmpty()) continue;
            Node n = new Node(); n.path = p; n.name = "CPU " + p.substring(p.lastIndexOf('/') + 1);
            n.fMin = p + "/scaling_min_freq"; n.fMax = p + "/scaling_max_freq"; n.fGov = p + "/scaling_governor";
            fill(n, p + "/scaling_available_frequencies", p + "/scaling_available_governors", 1);
            if (!n.freqs.isEmpty()) out.add(n);
        }
        for (String p : su("ls -d /sys/class/devfreq/*mali* /sys/class/devfreq/*gpu* 2>/dev/null").out.split("\n")) {
            p = p.trim(); if (p.isEmpty()) continue;
            Node n = new Node(); n.path = p; n.gpu = true; n.name = "GPU";
            n.fMin = p + "/min_freq"; n.fMax = p + "/max_freq"; n.fGov = p + "/governor";
            fill(n, p + "/available_frequencies", p + "/available_governors", 1000000L);
            if (!n.freqs.isEmpty()) { out.add(n); break; }
        }
        return out;
    }

    private static void fill(Node n, String fPath, String gPath, long unused) {
        for (String s : cat(fPath).split("\\s+")) {
            try { n.freqs.add(Long.parseLong(s.trim())); } catch (Exception ignored) {}
        }
        java.util.Collections.sort(n.freqs);
        n.govs.addAll(Arrays.asList(cat(gPath).split("\\s+")));
        n.govs.remove("");
    }

    public static String fmtFreq(Node n, long f) {
        return n.gpu ? (f / 1000000L) + " MHz" : (f / 1000L) + " MHz";
    }

    public static String current(Node n, String which) {
        return cat(which.equals("gov") ? n.fGov : which.equals("min") ? n.fMin : n.fMax);
    }

    /** Urutan tulis aman: turunkan min dulu, set max, lalu min yang diinginkan. */
    public static void applyNode(Node n, String gov, long min, long max) {
        StringBuilder s = new StringBuilder();
        if (gov != null && !gov.isEmpty()) s.append("echo ").append(gov).append(" > ").append(n.fGov).append(";");
        s.append("echo ").append(n.freqs.get(0)).append(" > ").append(n.fMin).append(";");
        s.append("echo ").append(max).append(" > ").append(n.fMax).append(";");
        s.append("echo ").append(min).append(" > ").append(n.fMin).append(";");
        su(s.toString());
    }

    private static void saveOrig(Context c, Node n) {
        SharedPreferences s = sp(c);
        if (!s.contains("orig." + n.path))
            s.edit().putString("orig." + n.path, cat(n.fGov) + "," + cat(n.fMin) + "," + cat(n.fMax)).apply();
    }

    /** mode 0 Hemat, 1 Seimbang, 2 Performa */
    public static void applyPerformance(Context c, int mode) {
        SharedPreferences.Editor e = sp(c).edit();
        for (String k : sp(c).getAll().keySet()) if (k.startsWith("man.")) e.remove(k);
        e.putInt("perf", mode).apply();
        for (Node n : detectNodes()) {
            saveOrig(c, n);
            long lo = n.freqs.get(0), hi = n.freqs.get(n.freqs.size() - 1);
            String[] o = sp(c).getString("orig." + n.path, ",,").split(",", -1);
            long oMin = parse(o.length > 1 ? o[1] : "", lo), oMax = parse(o.length > 2 ? o[2] : "", hi);
            String oGov = o.length > 0 ? o[0] : "";
            if (mode == 1) { applyNode(n, oGov, oMin, oMax); continue; }
            if (mode == 0) {
                long cap = n.freqs.get(Math.max(0, (int) Math.round((n.freqs.size() - 1) * 0.6)));
                String g = pick(n, oGov, "schedutil", "simple_ondemand");
                applyNode(n, g, lo, Math.min(cap, oMax));
            } else {
                String g = pick(n, oGov, "performance");
                long minP = n.freqs.get((int) Math.round((n.freqs.size() - 1) * 0.75));
                applyNode(n, g, Math.min(minP, oMax), oMax);
            }
        }
    }

    private static String pick(Node n, String fallback, String... pref) {
        for (String p : pref) if (n.govs.contains(p)) return p;
        return fallback;
    }
    private static long parse(String s, long d) { try { return Long.parseLong(s.trim()); } catch (Exception e) { return d; } }

    public static void applyManual(Context c, Node n, String gov, Long min, Long max) {
        SharedPreferences s = sp(c);
        saveOrig(c, n);
        long curMin = min != null ? min : parse(cat(n.fMin), n.freqs.get(0));
        long curMax = max != null ? max : parse(cat(n.fMax), n.freqs.get(n.freqs.size() - 1));
        String g = gov != null ? gov : cat(n.fGov);
        if (curMin > curMax) curMin = curMax;
        applyNode(n, g, curMin, curMax);
        s.edit().putString("man." + n.path, g + "," + curMin + "," + curMax).remove("perf").apply();
    }

    // ---------- 3. Driver grafis ----------
    public static final String[] DRIVERS = {"OpenGL", "Vulkan", "ANGLE"};

    public static void setDriver(Context c, int idx) {
        String renderer = idx == 1 ? "skiavk" : "skiagl";
        int angle = idx == 2 ? 1 : 0;
        try { Settings.Global.putInt(c.getContentResolver(), "angle_gl_driver_all_angle", angle); }
        catch (Throwable t) { sh("settings put global angle_gl_driver_all_angle " + angle); }
        su("setprop debug.hwui.renderer " + renderer);
        sp(c).edit().putInt("driver", idx).apply();
    }

    // ---------- 5. Thermal ----------
    public static void setThermalDisabled(Context c, boolean off) {
        String svcs = su("getprop | grep -E 'init.svc.*thermal' | sed -E 's/^\\[init\\.svc\\.([^]]*)\\].*/\\1/'").out;
        StringBuilder s = new StringBuilder();
        for (String sv : svcs.split("\n")) {
            sv = sv.trim(); if (sv.isEmpty()) continue;
            s.append(off ? "stop " : "start ").append(sv).append(";");
        }
        s.append("for z in /sys/class/thermal/thermal_zone*/mode; do echo ").append(off ? "disabled" : "enabled").append(" > $z; done");
        su(s.toString());
        sp(c).edit().putBoolean("thermal_off", off).apply();
    }

    // ---------- 6. Kill app ----------
    public static Set<String> protectedPkgs(Context c) {
        Set<String> s = new HashSet<>(sp(c).getStringSet("wl", new HashSet<String>()));
        s.add(c.getPackageName());
        s.add("com.senza.addons");
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = c.getPackageManager().resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) s.add(ri.activityInfo.packageName);
            String ime = Settings.Secure.getString(c.getContentResolver(), "default_input_method");
            if (ime != null && ime.contains("/")) s.add(ime.substring(0, ime.indexOf('/')));
        } catch (Throwable ignored) {}
        return s;
    }

    /** Hentikan semua app pihak ketiga kecuali whitelist/launcher/keyboard. */
    public static void killBackground(Context c) {
        StringBuilder wl = new StringBuilder(" ");
        for (String p : protectedPkgs(c)) wl.append(p).append(' ');
        sh("for p in $(pm list packages -3 | cut -d: -f2); do case \"" + wl + "\" in *\" $p \"*) ;; *) am force-stop $p;; esac; done");
    }

    // ---------- 7. zRAM ----------
    public static long zramBytes() { try { return Long.parseLong(cat("/sys/block/zram0/disksize")); } catch (Exception e) { return -1; } }

    public static boolean setZram(Context c, int gb) {
        long bytes = gb * 1024L * 1024L * 1024L;
        String z = "/sys/block/zram0";
        Res r = su("alg=$(sed -n 's/.*\\[\\(.*\\)\\].*/\\1/p' " + z + "/comp_algorithm);"
            + "swapoff /dev/block/zram0;"
            + "echo 1 > " + z + "/reset;"
            + "[ -n \"$alg\" ] && echo $alg > " + z + "/comp_algorithm;"
            + "echo " + bytes + " > " + z + "/disksize;"
            + "mkswap /dev/block/zram0 >/dev/null;"
            + "swapon /dev/block/zram0");
        boolean ok = zramBytes() == bytes;
        if (ok) sp(c).edit().putInt("zram", gb).apply();
        return ok;
    }

    // ---------- 9. DNS (Private DNS) ----------
    private static boolean online() {
        try { InetAddress.getByName("www.google.com"); return true; } catch (Throwable t) { return false; }
    }
    private static void putGlobal(Context c, String k, String v) {
        try { Settings.Global.putString(c.getContentResolver(), k, v); }
        catch (Throwable t) { sh("settings put global " + k + " " + v); }
    }

    /** @return true jika DNS aktif & jaringan tetap berfungsi. Jika gagal, otomatis kembali ke Otomatis. */
    public static boolean setDns(Context c, int idx) {
        boolean wasOnline = online();
        if (idx == 0) { putGlobal(c, "private_dns_mode", "opportunistic"); sp(c).edit().putInt("dns", 0).apply(); return true; }
        putGlobal(c, "private_dns_specifier", DNS[idx][1]);
        putGlobal(c, "private_dns_mode", "hostname");
        if (!wasOnline) { sp(c).edit().putInt("dns", idx).apply(); return true; }
        for (int i = 0; i < 4; i++) {
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            if (online()) { sp(c).edit().putInt("dns", idx).apply(); return true; }
        }
        putGlobal(c, "private_dns_mode", "opportunistic");
        sp(c).edit().putInt("dns", 0).apply();
        return false;
    }

    // ---------- Terapkan ulang saat boot ----------
    public static void applyAll(Context c) {
        SharedPreferences s = sp(c);
        if (s.contains("tap_disabled")) setTapRotationDisabled(c, s.getBoolean("tap_disabled", false));
        if (s.contains("driver")) setDriver(c, s.getInt("driver", 0));
        if (s.contains("perf")) applyPerformance(c, s.getInt("perf", 1));
        else {
            for (Node n : detectNodes()) {
                String v = s.getString("man." + n.path, null);
                if (v == null) continue;
                String[] a = v.split(",");
                applyNode(n, a[0], parse(a[1], n.freqs.get(0)), parse(a[2], n.freqs.get(n.freqs.size() - 1)));
            }
        }
        if (s.getBoolean("thermal_off", false)) setThermalDisabled(c, true);
        int z = s.getInt("zram", 0);
        if (z > 0 && zramBytes() != z * 1024L * 1024L * 1024L) setZram(c, z);
    }
}
