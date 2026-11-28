package com.senza.addons;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Banner XOS kustom. Hook smali cukup memanggil SenzaBanner.apply(cardView). */
public final class SenzaBanner {
    private SenzaBanner() {}

    private static File file(Context c) { return new File(c.getFilesDir(), "senza_banner.png"); }

    public static boolean exists(Context c) { return file(c).exists(); }

    public static boolean saveFrom(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = c.getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o); in.close();
            int s = 1; while (o.outWidth / s > 1600) s *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = s;
            in = c.getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o); in.close();
            if (b == null) return false;
            FileOutputStream out = new FileOutputStream(file(c));
            b.compress(Bitmap.CompressFormat.PNG, 95, out); out.close();
            return true;
        } catch (Throwable t) { return false; }
    }

    public static void reset(Context c) { file(c).delete(); }

    public static Drawable load(Context c) {
        try {
            if (!file(c).exists()) return null;
            Bitmap b = BitmapFactory.decodeFile(file(c).getAbsolutePath());
            return b == null ? null : new BitmapDrawable(c.getResources(), b);
        } catch (Throwable t) { return null; }
    }

    /** Dipanggil dari smali: set latar kartu XOS bila banner kustom ada. Aman jika tidak ada. */
    public static void apply(View card) {
        try {
            if (card == null) return;
            Drawable d = load(card.getContext());
            if (d != null) card.setBackground(d);
        } catch (Throwable ignored) {}
    }
}
