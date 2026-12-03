package com.annixammu.sparksfullyrpg;

import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

final class LivePatchReceiver {
    private static final String RELEASES =
        "https://github.com/ANNIX-AMMU/SparksFullyRPG-M/releases/";
    private static final String STARTER =
        "https://raw.githubusercontent.com/ANNIX-AMMU/SparksFullyRPG-M/refs/heads/prototype/ember-road/resources/live-patch/starter/v1/";
    private static final String STARTER_TAG = "rpg-data-starter-v1";
    private static final long STARTER_MAX = 1_048_576L;
    private static final String MANIFEST = "rpg-patch-manifest.json";
    private static final long PATCH_MAX = 70_000_000_000L;
    private static final long MESH_MIN = 20_000_000_000L;
    private static final long PART_SIZE = 1_000_000_000L;
    private static final int MANIFEST_LIMIT = 64 * 1024;
    private final File root;
    private final AtomicFile active;

    interface Progress { void report(String message, long bytes, long total); }

    LivePatchReceiver(File filesDir) {
        root = new File(filesDir, "live-patch");
        active = new AtomicFile(new File(root, "active.json"));
    }

    String install(Progress progress) throws Exception {
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Cannot create patch directory.");
        boolean starter = false;
        byte[] bytes;
        try {
            bytes = remoteManifest(RELEASES + "latest/download/" + MANIFEST);
        } catch (FileNotFoundException noResourceRelease) {
            starter = true;
            bytes = remoteManifest(STARTER + MANIFEST);
        }
        JSONObject manifest = new JSONObject(new String(bytes, "UTF-8"));
        String tag = manifest.getString("tag");
        long seq = manifest.getLong("sequence");
        long total = manifest.getLong("total_bytes");
        long minMesh = starter ? 4096L : MESH_MIN;
        boolean validChannel = starter
            ? STARTER_TAG.equals(tag) && seq == 0 && total <= STARTER_MAX
            : tag.matches("rpg-data-[A-Za-z0-9][A-Za-z0-9._-]{0,70}") &&
              seq >= 1 && seq <= 9_007_199_254_740_991L && total <= PATCH_MAX;
        if (manifest.getInt("schema") != 1 || !validChannel || total <= minMesh) {
            throw new IOException("Unsupported patch manifest.");
        }

        JSONObject files = manifest.getJSONObject("files");
        JSONObject mesh = files.getJSONObject("mesh");
        JSONObject resources = files.getJSONObject("resources");
        long meshSize = mesh.getLong("bytes");
        long resourceSize = resources.getLong("bytes");
        if (meshSize < minMesh || meshSize >= total || resourceSize != total - meshSize) {
            throw new IOException("Patch payload sizes do not match.");
        }
        List<Part> parts = new ArrayList<>();
        readParts(parts, mesh, "mesh", meshSize);
        readParts(parts, resources, "resources", resourceSize);

        byte[] existing;
        try { existing = active.readFully(); }
        catch (FileNotFoundException missing) { existing = null; }
        if (existing != null) {
            long installed = new JSONObject(new String(existing, "UTF-8")).getLong("sequence");
            if (installed >= seq) return "Already on the latest installed resource patch.";
        }

        // The manifest digest keeps changed staging data separate from installed data.
        String id = hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        File staging = new File(root, id);
        if (!staging.isDirectory() && !staging.mkdir()) throw new IOException("Cannot create patch staging.");
        long missing = 0;
        List<Part> pending = new ArrayList<>();
        for (Part part : parts) {
            progress.report("Checking " + part.name, 0, 0);
            File file = new File(staging, part.name);
            if (!valid(file, part)) {
                if (file.exists() && !file.delete()) throw new IOException("Cannot replace damaged chunk.");
                File partial = new File(staging, part.name + ".partial");
                if (partial.exists() && !partial.delete()) throw new IOException("Cannot clear incomplete chunk.");
                missing += part.bytes;
                pending.add(part);
            }
        }
        if (staging.getUsableSpace() < missing + 8_388_608L) {
            throw new IOException("Need " + missing + " bytes of free storage, plus working space.");
        }
        String patchBase = starter ? STARTER : RELEASES + "download/" + tag + "/";
        long downloaded = total - missing;
        for (int i = 0; i < pending.size(); i++) {
            Part part = pending.get(i);
            String status = "Downloading chunk " + (i + 1) + " of " + pending.size();
            progress.report(status, downloaded, total);
            download(patchBase, staging, part, progress, status, downloaded, total);
            downloaded += part.bytes;
        }
        progress.report("Activating verified resources", downloaded, total);
        FileOutputStream pointer = active.startWrite();
        try {
            pointer.write(bytes);
            active.finishWrite(pointer);
        } catch (IOException failure) {
            active.failWrite(pointer);
            throw failure;
        }
        return starter ? "Ember Road starter resource patch installed." : "Resource patch " + tag + " installed.";
    }

    private static void readParts(List<Part> parts, JSONObject file, String prefix, long size)
        throws Exception {
        JSONArray entries = file.getJSONArray("parts");
        if (entries.length() != (size + PART_SIZE - 1) / PART_SIZE) {
            throw new IOException("Incorrect number of " + prefix + " chunks.");
        }
        long remaining = size;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            String name = String.format(Locale.ROOT, "%s-%03d.bin", prefix, i);
            String hash = entry.getString("sha256");
            long length = Math.min(PART_SIZE, remaining);
            if (!name.equals(entry.getString("name")) || !hash.matches("[0-9a-f]{64}") ||
                length != entry.getLong("bytes")) throw new IOException("Invalid chunk metadata.");
            parts.add(new Part(name, length, hash));
            remaining -= length;
        }
    }

    private static byte[] remoteManifest(String address) throws Exception {
        HttpsURLConnection connection = open(address);
        try (InputStream in = connection.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1;) {
                if (n > MANIFEST_LIMIT - out.size()) throw new IOException("Patch manifest is too large.");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally { connection.disconnect(); }
    }

    private static HttpsURLConnection open(String address) throws Exception {
        URL url = new URL(address);
        for (int i = 0; i < 6; i++) {
            String host = url.getHost();
            if (!url.getProtocol().equals("https") || url.getUserInfo() != null ||
                (url.getPort() != -1 && url.getPort() != 443) ||
                !(host.equals("github.com") || host.equals("release-assets.githubusercontent.com") ||
                  host.equals("objects.githubusercontent.com") || host.equals("raw.githubusercontent.com"))) throw new IOException("Untrusted release URL.");
            HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(20_000);
            connection.setReadTimeout(30_000);
            try {
                int status = connection.getResponseCode();
                if (status == 200) return connection;
                String next = connection.getHeaderField("Location");
                if (status < 300 || status >= 400 || next == null) {
                    if (status == 404) throw new FileNotFoundException("GitHub resource file is missing.");
                    throw new IOException("GitHub returned HTTP " + status);
                }
                url = new URL(url, next);
            } catch (Exception failure) {
                connection.disconnect();
                throw failure;
            }
            connection.disconnect();
        }
        throw new IOException("Too many release redirects.");
    }

    private static void download(String patchBase, File staging, Part part, Progress progress,
                                 String status, long previous, long total) throws Exception {
        File temporary = new File(staging, part.name + ".partial");
        File target = new File(staging, part.name);
        HttpsURLConnection connection = open(patchBase + part.name);
        try {
            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(temporary)) {
                if (!part.hash.equals(readHash(in, out, part.bytes, progress, status, previous, total))) {
                    throw new IOException("Checksum mismatch for " + part.name);
                }
                out.getFD().sync();
            }
            if (!temporary.renameTo(target)) throw new IOException("Could not save verified chunk.");
        } finally {
            connection.disconnect();
            temporary.delete();
        }
    }

    private static boolean valid(File file, Part part) throws Exception {
        if (!file.isFile() || file.length() != part.bytes) return false;
        try (InputStream in = new FileInputStream(file)) {
            return part.hash.equals(readHash(in, null, part.bytes, null, null, 0, 0));
        }
    }

    private static String readHash(InputStream in, OutputStream out, long length, Progress progress,
                                   String status, long previous, long total) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[256 * 1024];
        long read = 0;
        long lastUpdate = System.nanoTime();
        for (int n; (n = in.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Download cancelled.");
            if (n > length - read) throw new IOException("Chunk exceeded its declared size.");
            digest.update(buffer, 0, n);
            if (out != null) out.write(buffer, 0, n);
            read += n;
            if (progress != null && read < length) {
                long now = System.nanoTime();
                if (now - lastUpdate >= 250_000_000L) {
                    progress.report(status, previous + read, total);
                    lastUpdate = now;
                }
            }
        }
        if (read != length) throw new IOException("Chunk ended early.");
        return hex(digest.digest());
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            int b = value & 255;
            result.append(Character.forDigit(b >>> 4, 16));
            result.append(Character.forDigit(b & 15, 16));
        }
        return result.toString();
    }

    private static final class Part {
        final String name;
        final long bytes;
        final String hash;
        Part(String name, long bytes, String hash) {
            this.name = name; this.bytes = bytes; this.hash = hash;
        }
    }
}
