package com.annixammu.sparksfullyrpg;

import android.content.res.AssetManager;
import android.util.AtomicFile;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;
import java.io.DataInputStream;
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
    private static final int MAX_TEXTURE = 24 * 1024;
    private final File root;
    private final AssetManager assets;

    InstalledMeshPack(File filesDir, AssetManager assets) {
        this.assets = assets;
        root = new File(filesDir, "live-patch");
    }

    @JavascriptInterface
    public String readScene(String scene) {
        return readInstalled(scene, "mesh", "WOMP-MESH-1", MAX_MESH);
    }

    @JavascriptInterface
    public String readTexture(String scene) {
        if (scene == null || scene.length() > 40) return null;
        String installed = readInstalled(scene, "resources", "WOMP-TEXTURE-1", MAX_TEXTURE);
        if (installed != null) return installed;
        try (DataInputStream in = new DataInputStream(assets.open("ember-road.resources.pack"))) {
            byte[] header = new byte[HEADER];
            in.readFully(header);
            JSONObject entry = findEntry(header, "WOMP-TEXTURE-1", scene);
            if (entry == null) return null;
            long offset = entry.getLong("offset");
            int length = entry.getInt("bytes");
            if (offset < HEADER || offset > 256 * 1024L || length < 1 || length > MAX_TEXTURE) return null;
            while (offset > HEADER) {
                long skipped = in.skip(offset - HEADER);
                if (skipped == 0) return null;
                offset -= skipped;
            }
            byte[] texture = new byte[length];
            in.readFully(texture);
            return new String(texture, StandardCharsets.UTF_8);
        } catch (Exception failure) {
            return null;
        }
    }

    private String readInstalled(String scene, String kind, String format, int limit) {
        if (scene == null || scene.length() > 40) return null;
        try {
            byte[] bytes = new AtomicFile(new File(root, "active.json")).readFully();
            JSONObject manifest = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            long size = manifest.getJSONObject("files").getJSONObject(kind).getLong("bytes");
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder directory = new StringBuilder(64);
            for (byte value : hash) {
                int n = value & 255;
                directory.append(Character.forDigit(n >>> 4, 16)).append(Character.forDigit(n & 15, 16));
            }
            File pack = new File(root, directory.toString());
            JSONObject entry = findEntry(readRange(pack, kind, 0, HEADER), format, scene);
            if (entry == null) return null;
            long offset = entry.getLong("offset");
            long length = entry.getLong("bytes");
            if (length < 1 || length > limit || offset < HEADER || offset > size - length) return null;
            return new String(readRange(pack, kind, offset, (int) length), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            return null;
        }
    }

    private static JSONObject findEntry(byte[] bytes, String format, String scene) throws Exception {
        String header = new String(bytes, StandardCharsets.UTF_8);
        int newline = header.indexOf('\n');
        if (newline < 0) return null;
        JSONObject catalog = new JSONObject(header.substring(0, newline));
        if (!format.equals(catalog.getString("format"))) return null;
        return catalog.getJSONObject("scenes").optJSONObject(scene);
    }

    static byte[] readRange(File directory, String kind, long offset, int length) throws IOException {
        byte[] result = new byte[length];
        int position = 0;
        while (position < length) {
            long within = offset % CHUNK;
            int amount = (int) Math.min(length - position, CHUNK - within);
            String name = String.format(Locale.ROOT, "%s-%03d.bin", kind, offset / CHUNK);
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
