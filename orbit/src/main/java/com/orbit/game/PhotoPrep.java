package com.orbit.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Profil fotoğrafı seçilince: telefonun çektiği fotoğraf (HEIC/HEIF dahil, çok büyük ya da yan duran) uygulamanın
 * kendi önbelleğinde en fazla 1024 px'lik, doğru yöne çevrilmiş bir JPEG'e dönüştürülür ve oyuna o verilir.
 * Böylece WebView'in açamadığı biçimler de kullanılabilir. Dosya yalnızca uygulamanın önbelleğinde durur, paylaşılmaz.
 */
final class PhotoPrep {
    private static final int MAX = 1024;

    private PhotoPrep() { }

    static Uri prepare(Context c, Uri src) {
        if (src == null) return null;
        try {
            Bitmap bmp = Build.VERSION.SDK_INT >= 28 ? decodeNew(c, src) : decodeOld(c, src);
            if (bmp == null) return null;
            File dir = new File(c.getCacheDir(), "photo");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                f.delete();
            File out = new File(dir, "pick-" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream os = new FileOutputStream(out)) {
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 90, os)) return null;
            } finally {
                bmp.recycle();
            }
            return FileProvider.getUriForFile(c, c.getPackageName() + ".photos", out);
        } catch (Throwable e) {
            return null;
        }
    }

    // Android 9+: ImageDecoder HEIC/HEIF'i açar ve EXIF yönünü kendiliğinden uygular
    private static Bitmap decodeNew(Context c, Uri src) throws Exception {
        ImageDecoder.Source s = ImageDecoder.createSource(c.getContentResolver(), src);
        return ImageDecoder.decodeBitmap(s, (dec, info, so) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            float k = Math.min(1f, (float) MAX / Math.max(1, Math.max(w, h)));
            dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
            dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    // Android 7–8: önce boyut okunur, küçültülerek açılır, EXIF yönü elle uygulanır
    private static Bitmap decodeOld(Context c, Uri src) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(src)) { BitmapFactory.decodeStream(in, null, o); }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= MAX) sample *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sample;
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(src)) { b = BitmapFactory.decodeStream(in, null, d); }
        if (b == null) return null;
        int deg = 0;
        try (InputStream in = c.getContentResolver().openInputStream(src)) {
            int or = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            deg = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignored) { }
        float k = Math.min(1f, (float) MAX / Math.max(b.getWidth(), b.getHeight()));
        if (deg == 0 && k >= 1f) return b;
        Matrix m = new Matrix();
        m.postScale(k, k);
        m.postRotate(deg);
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        return r;
    }
}
