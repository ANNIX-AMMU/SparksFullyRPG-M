package com.annixammu.sparksfullyrpg;

import android.util.AtomicFile;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

public final class InstalledMeshPack {
    private static final long CHUNK = 1_000_000_000L;
    private static final int HEADER = 4096;
    private static final int MAX_MESH = 512 * 1024;
    private final File root;

    InstalledMeshPack(File filesDir) {
        root = new File(filesDir, "live-patch");
    }

    @JavascriptInterface
    public String readScene(String scene) {
        if (scene == null || scene.length() > 40) return null;
        try {
            byte[] bytes = new AtomicFile(new File(root, "active.json")).readFully();
            JSONObject manifest = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            long size = manifest.getJSONObject("files").getJSONObject("mesh").getLong("bytes");
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder directory = new StringBuilder(64);
            for (byte value : hash) {
                int n = value & 255;
                directory.append(Character.forDigit(n >>> 4, 16)).append(Character.forDigit(n & 15, 16));
            }
            File pack = new File(root, directory.toString());
            String header = new String(readRange(pack, 0, HEADER), StandardCharsets.UTF_8);
            int newline = header.indexOf('\n');
            if (newline < 0) return null;
            JSONObject catalog = new JSONObject(header.substring(0, newline));
            if (!"WOMP-MESH-1".equals(catalog.getString("format"))) return null;
            JSONObject entry = catalog.getJSONObject("scenes").optJSONObject(scene);
            if (entry == null) return null;
            long offset = entry.getLong("offset");
            long length = entry.getLong("bytes");
            if (length < 1 || length > MAX_MESH || offset < HEADER || offset > size - length) return null;
            return new String(readRange(pack, offset, (int) length), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            return null;
        }
    }

    static byte[] readRange(File directory, long offset, int length) throws IOException {
        byte[] result = new byte[length];
        int position = 0;
        while (position < length) {
            long within = offset % CHUNK;
            int amount = (int) Math.min(length - position, CHUNK - within);
            String name = String.format(Locale.ROOT, "mesh-%03d.bin", offset / CHUNK);
            try (RandomAccessFile file = new RandomAccessFile(new File(directory, name), "r")) {
                file.seek(within);
                file.readFully(result, position, amount);
            }
            position += amount;
            offset += amount;
        }
        return result;
    }
}
