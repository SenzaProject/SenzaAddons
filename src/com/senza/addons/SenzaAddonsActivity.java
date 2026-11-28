package com.senza.addons;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SenzaAddonsActivity extends Activity {
    private static final int REQ_BANNER = 77;
    private SharedPreferences sp;
    private int bg, card, tx, sub, accent = 0xFF8B5CF6;
    private LinearLayout root, cpuBox;
    private TextView loadingNote;

    interface Pick { void on(int idx); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = SenzaCore.sp(this);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF000000 : 0xFFF2F2F2; card = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        tx = dark ? 0xFFFFFFFF : 0xFF000000; sub = dark ? 0xFF9A9AA0 : 0xFF6E6E73;
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        if (!dark) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(bg);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int sb = 0; int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) sb = getResources().getDimensionPixelSize(id);
        root.setPadding(dp(16), sb + dp(8), dp(16), dp(40));
        sv.addView(root);
        setContentView(sv);

        TextView back = text("←  Senza Addon's", 22, tx, true);
        back.setPadding(0, dp(8), 0, dp(12));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        root.addView(back);
        addLogo();
        build();
        if (sp.getBoolean("sleep", false)) startSvc();
        SenzaCore.async(new Runnable() { public void run() {
            final boolean r = SenzaCore.hasRoot();
            if (!r) ui(new Runnable() { public void run() { toast("Akses root belum diberikan. Beri izin root ke Settings (uid system)."); }});
        }});
    }

    // ---------------- UI ----------------
    private void build() {
        // Tap rotation
        LinearLayout g = group("Layar");
        g.addView(switchRow("Disable Tap Rotation", "Matikan tombol saran rotasi layar", sp.getBoolean("tap_disabled", false),
            new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton v, boolean on) {
                SenzaCore.setTapRotationDisabled(SenzaAddonsActivity.this, on); }}));

        // Performance
        g = group("Performa");
        final String[] pm = {"Hemat", "Seimbang", "Performa"};
        g.addView(choiceRow("Mode Performance", pm[sp.getInt("perf", 1)], pm, new Pick() { public void on(final int i) {
            toast("Menerapkan…");
            SenzaCore.async(new Runnable() { public void run() {
                SenzaCore.applyPerformance(SenzaAddonsActivity.this, i);
                ui(new Runnable() { public void run() { recreate(); }}); }});
        }}));
        g.addView(choiceRow("Driver Grafis Game", SenzaCore.DRIVERS[sp.getInt("driver", 0)], SenzaCore.DRIVERS, new Pick() { public void on(final int i) {
            SenzaCore.async(new Runnable() { public void run() { SenzaCore.setDriver(SenzaAddonsActivity.this, i);
                ui(new Runnable() { public void run() { toast("Driver diterapkan. Mulai ulang game."); recreate(); }}); }});
        }}));
        g.addView(note("Driver berlaku untuk app yang dibuka setelah ini. Game yang memilih API sendiri (GLES/Vulkan) tetap mengikuti pilihannya."));

        // CPU & GPU
        g = group("CPU & GPU (manual)");
        cpuBox = new LinearLayout(this); cpuBox.setOrientation(LinearLayout.VERTICAL);
        g.addView(cpuBox); loadingNote = note("Memuat…"); g.addView(loadingNote);
        loadNodes();

        // Thermal
        g = group("Thermal");
        g.addView(switchRow("Disable Thermal Throttling", "Risiko panas berlebih. Gunakan hati-hati.", sp.getBoolean("thermal_off", false),
            new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(final CompoundButton v, final boolean on) {
                if (on && !sp.getBoolean("thermal_off", false)) {
                    new AlertDialog.Builder(SenzaAddonsActivity.this).setTitle("Matikan thermal throttling?")
                        .setMessage("HP bisa menjadi sangat panas dan baterai cepat rusak. Lanjutkan?")
                        .setNegativeButton("Batal", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { v.setChecked(false); }})
                        .setPositiveButton("Lanjut", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { setThermal(true); }})
                        .setOnCancelListener(new DialogInterface.OnCancelListener() { public void onCancel(DialogInterface d) { v.setChecked(false); }})
                        .show();
                } else if (!on) setThermal(false);
            }}));

        // Banner
        g = group("Banner XOS");
        g.addView(buttonRow("Pilih banner dari Gallery", new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("image/*");
            startActivityForResult(i, REQ_BANNER); }}));
        g.addView(buttonRow("Kembalikan banner bawaan", new View.OnClickListener() { public void onClick(View v) {
            SenzaBanner.reset(SenzaAddonsActivity.this); toast("Banner dikembalikan"); }}));
        g.addView(note("Buka ulang halaman Ponsel saya untuk melihat hasilnya."));

        // Memori
        g = group("Memori & Aplikasi");
        g.addView(buttonRow("Kill semua app latar belakang", new View.OnClickListener() { public void onClick(View v) {
            toast("Menghentikan app…");
            SenzaCore.async(new Runnable() { public void run() { SenzaCore.killBackground(SenzaAddonsActivity.this);
                ui(new Runnable() { public void run() { toast("Selesai"); }}); }});
        }}));
        g.addView(buttonRow("Whitelist app", new View.OnClickListener() { public void onClick(View v) { showWhitelist(); }}));
        final String[] zr = {"6 GB", "7 GB", "8 GB"};
        int zg = sp.getInt("zram", 0);
        LinearLayout zrow = choiceRow("zRAM", zg >= 6 ? zg + " GB" : "Bawaan", zr, new Pick() { public void on(final int i) {
            toast("Mengatur zRAM… (bisa beberapa detik)");
            SenzaCore.async(new Runnable() { public void run() {
                final boolean ok = SenzaCore.setZram(SenzaAddonsActivity.this, 6 + i);
                ui(new Runnable() { public void run() { toast(ok ? "zRAM " + (6 + i) + " GB aktif" : "Gagal mengatur zRAM"); if (ok) recreate(); }}); }});
        }});
        g.addView(zrow);

        // Mode tidur
        g = group("Mode Tidur");
        g.addView(switchRow("Mode Tidur", "Layar mati → hentikan semua app kecuali whitelist. Notifikasi app lain tidak akan muncul.", sp.getBoolean("sleep", false),
            new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton v, boolean on) {
                sp.edit().putBoolean("sleep", on).apply();
                if (on) { startSvc(); toast("Tambahkan app penting (WhatsApp, alarm, musik) ke Whitelist"); }
            }}));

        // DNS
        g = group("DNS");
        String[] names = new String[SenzaCore.DNS.length];
        for (int i = 0; i < names.length; i++) names[i] = SenzaCore.DNS[i][0];
        g.addView(choiceRow("DNS Pribadi", names[sp.getInt("dns", 0)], names, new Pick() { public void on(final int i) {
            toast("Menguji DNS…");
            SenzaCore.async(new Runnable() { public void run() {
                final boolean ok = SenzaCore.setDns(SenzaAddonsActivity.this, i);
                ui(new Runnable() { public void run() {
                    toast(ok ? "DNS diterapkan" : "DNS tidak merespons, dikembalikan ke Otomatis"); recreate(); }}); }});
        }}));
    }

    private void setThermal(final boolean on) {
        SenzaCore.async(new Runnable() { public void run() { SenzaCore.setThermalDisabled(SenzaAddonsActivity.this, on); }});
    }

    private void loadNodes() {
        SenzaCore.async(new Runnable() { public void run() {
            final List<SenzaCore.Node> nodes = SenzaCore.detectNodes();
            ui(new Runnable() { public void run() {
                cpuBox.removeAllViews();
                if (nodes.isEmpty()) { cpuBox.addView(note("Node CPU/GPU tidak ditemukan atau akses root ditolak.")); }
                for (final SenzaCore.Node n : nodes) addNodeRows(n);
                ((LinearLayout) cpuBox.getParent()).removeView(loadingNote);
            }});
        }});
    }

    private void addNodeRows(final SenzaCore.Node n) {
        cpuBox.addView(text(n.name, 14, accent, true));
        String[] man = sp.getString("man." + n.path, ",,").split(",", -1);
        final String[] govs = n.govs.toArray(new String[0]);
        final String[] fr = new String[n.freqs.size()];
        for (int i = 0; i < fr.length; i++) fr[i] = SenzaCore.fmtFreq(n, n.freqs.get(i));
        cpuBox.addView(choiceRow("Governor", man[0].isEmpty() ? "—" : man[0], govs, new Pick() { public void on(final int i) {
            SenzaCore.async(new Runnable() { public void run() { SenzaCore.applyManual(SenzaAddonsActivity.this, n, govs[i], null, null);
                ui(new Runnable() { public void run() { recreate(); }}); }}); }}));
        cpuBox.addView(choiceRow("Frekuensi minimum", man.length > 1 && !man[1].isEmpty() ? fmt(n, man[1]) : "—", fr, new Pick() { public void on(final int i) {
            SenzaCore.async(new Runnable() { public void run() { SenzaCore.applyManual(SenzaAddonsActivity.this, n, null, n.freqs.get(i), null);
                ui(new Runnable() { public void run() { recreate(); }}); }}); }}));
        cpuBox.addView(choiceRow("Frekuensi maksimum", man.length > 2 && !man[2].isEmpty() ? fmt(n, man[2]) : "—", fr, new Pick() { public void on(final int i) {
            SenzaCore.async(new Runnable() { public void run() { SenzaCore.applyManual(SenzaAddonsActivity.this, n, null, null, n.freqs.get(i));
                ui(new Runnable() { public void run() { recreate(); }}); }}); }}));
    }

    private String fmt(SenzaCore.Node n, String v) { try { return SenzaCore.fmtFreq(n, Long.parseLong(v)); } catch (Exception e) { return v; } }

    private void showWhitelist() {
        final PackageManager pm = getPackageManager();
        final List<ApplicationInfo> apps = new ArrayList<>();
        for (ApplicationInfo a : pm.getInstalledApplications(0))
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0) apps.add(a);
        Collections.sort(apps, new Comparator<ApplicationInfo>() { public int compare(ApplicationInfo a, ApplicationInfo b) {
            return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()); }});
        final Set<String> wl = new HashSet<>(sp.getStringSet("wl", new HashSet<String>()));
        String[] labels = new String[apps.size()]; boolean[] chk = new boolean[apps.size()];
        for (int i = 0; i < labels.length; i++) { labels[i] = apps.get(i).loadLabel(pm).toString(); chk[i] = wl.contains(apps.get(i).packageName); }
        new AlertDialog.Builder(this).setTitle("Whitelist (tidak dihentikan)")
            .setMultiChoiceItems(labels, chk, new DialogInterface.OnMultiChoiceClickListener() { public void onClick(DialogInterface d, int i, boolean on) {
                if (on) wl.add(apps.get(i).packageName); else wl.remove(apps.get(i).packageName); }})
            .setPositiveButton("Simpan", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                sp.edit().putStringSet("wl", wl).apply(); toast("Whitelist disimpan"); }})
            .setNegativeButton("Batal", null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BANNER && res == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri u = data.getData();
            SenzaCore.async(new Runnable() { public void run() {
                final boolean ok = SenzaBanner.saveFrom(SenzaAddonsActivity.this, u);
                ui(new Runnable() { public void run() { toast(ok ? "Banner disimpan" : "Gagal membaca gambar"); }}); }});
        }
    }

    private void startSvc() { try { startService(new Intent(this, SenzaService.class)); } catch (Throwable ignored) {} }

    // ---------------- helpers ----------------
    private void ui(Runnable r) { runOnUiThread(r); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }
    private TextView note(String s) { TextView t = text(s, 12, sub, false); t.setPadding(0, dp(6), 0, dp(6)); return t; }

    private LinearLayout group(String title) {
        TextView h = text(title, 13, sub, false); h.setPadding(dp(8), dp(18), 0, dp(6)); root.addView(h);
        LinearLayout g = new LinearLayout(this); g.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setColor(card); d.setCornerRadius(dp(24)); g.setBackground(d);
        g.setPadding(dp(18), dp(8), dp(18), dp(8)); root.addView(g); return g;
    }

    private LinearLayout rowBase() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(14), 0, dp(14)); return r;
    }

    private LinearLayout switchRow(String title, String desc, boolean on, CompoundButton.OnCheckedChangeListener l) {
        LinearLayout r = rowBase();
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 16, tx, false)); if (desc != null) col.addView(text(desc, 12, sub, false));
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch s = new Switch(this); s.setChecked(on); s.setOnCheckedChangeListener(l); r.addView(s);
        return r;
    }

    private LinearLayout choiceRow(final String title, String value, final String[] opts, final Pick p) {
        LinearLayout r = rowBase();
        TextView t = text(title, 16, tx, false);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(value + "  ›", 14, sub, false); r.addView(v);
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View x) {
            new AlertDialog.Builder(SenzaAddonsActivity.this).setTitle(title)
                .setItems(opts, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { p.on(i); }}).show(); }});
        return r;
    }

    private LinearLayout buttonRow(String title, View.OnClickListener l) {
        LinearLayout r = rowBase(); r.addView(text(title, 16, accent, false)); r.setOnClickListener(l); return r;
    }

    private void addLogo() {
        try {
            InputStream in = getAssets().open("senza_logo.png");
            Bitmap bm = BitmapFactory.decodeStream(in); in.close();
            ImageView iv = new ImageView(this); iv.setImageBitmap(bm);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(72), dp(72)); lp.gravity = Gravity.CENTER_HORIZONTAL;
            root.addView(iv, lp);
        } catch (Throwable ignored) {}
    }
}
