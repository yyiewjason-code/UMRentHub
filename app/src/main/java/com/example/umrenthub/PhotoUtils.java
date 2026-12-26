package com.example.umrenthub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Photo helper: shrinks a photo and turns it into text (Base64) so it can be stored
 * in a Firestore document, and turns it back into an image for display.
 * Max 800 px on the longest side at JPEG quality 60 -> roughly 50-150 KB per photo,
 * well under Firestore's 1 MB document limit.
 */
public final class PhotoUtils {

    private static final int MAX_SIDE = 800;
    private static final int JPEG_QUALITY = 60;

    private PhotoUtils() { }

    /** Scale down so the longest side is at most MAX_SIDE (keeps the aspect ratio). */
    public static Bitmap scaleDown(Bitmap source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longest = Math.max(width, height);
        if (longest <= MAX_SIDE) {
            return source;
        }
        float ratio = (float) MAX_SIDE / longest;
        return Bitmap.createScaledBitmap(source, Math.round(width * ratio), Math.round(height * ratio), true);
    }

    /** Bitmap -> compressed JPEG -> Base64 text for Firestore. */
    public static String toBase64(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        scaleDown(bitmap).compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    /** Base64 text from Firestore -> Bitmap for display. */
    public static Bitmap fromBase64(String data) {
        byte[] bytes = Base64.decode(data, Base64.NO_WRAP);
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
    }

    /** Loads a gallery photo without running out of memory (reads a smaller version first). */
    public static Bitmap fromUri(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) {
                throw new IOException("Could not read the selected image");
            }
            return bitmap;
        }
    }
}