package com.btwskins.server;

import com.btwskins.common.SkinProtocol;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists player skin selections in config/btw-skins/players.json
 * and caches validated PNG files in config/btw-skins/cache/<sha256>.png with TTL.
 */
public class SkinStorage {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type PLAYER_MAP_TYPE = new TypeToken<Map<String, PlayerSkinRecord>>() {
    }.getType();

    private final File playersFile;
    private final File cacheDir;
    private final Map<String, PlayerSkinRecord> records = new ConcurrentHashMap<>();
    private final Object ioLock = new Object();

    public SkinStorage(File baseDir) {
        this.playersFile = new File(baseDir, "players.json");
        this.cacheDir = new File(baseDir, "cache");
        if (!this.cacheDir.exists()) {
            this.cacheDir.mkdirs();
        }
    }

    public void load() {
        synchronized (ioLock) {
            records.clear();
            if (!playersFile.exists() || !playersFile.isFile()) {
                return;
            }
            try (InputStreamReader reader = new InputStreamReader(new FileInputStream(playersFile), StandardCharsets.UTF_8)) {
                Map<String, PlayerSkinRecord> loaded = GSON.fromJson(reader, PLAYER_MAP_TYPE);
                if (loaded != null) {
                    for (Map.Entry<String, PlayerSkinRecord> entry : loaded.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            records.put(SkinProtocol.normalizeUsername(entry.getKey()), entry.getValue());
                        }
                    }
                }
            } catch (Exception e) {
                System.err.println("[BtwSkinsServer] Failed to read players.json: " + e.getMessage());
            }
        }
    }

    public void save() {
        synchronized (ioLock) {
            File parent = playersFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Map<String, PlayerSkinRecord> snapshot = new HashMap<>(records);
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(playersFile), StandardCharsets.UTF_8)) {
                GSON.toJson(snapshot, writer);
            } catch (IOException e) {
                System.err.println("[BtwSkinsServer] Failed to save players.json: " + e.getMessage());
            }
        }
    }

    public PlayerSkinRecord getRecord(String username) {
        return records.get(SkinProtocol.normalizeUsername(username));
    }

    public void putRecord(String username, PlayerSkinRecord record) {
        String key = SkinProtocol.normalizeUsername(username);
        if (record == null) {
            records.remove(key);
        } else {
            records.put(key, record);
        }
        save();
    }

    public void writeCachedPng(String sha256, byte[] pngBytes) {
        if (sha256 == null || sha256.isEmpty() || pngBytes == null) {
            return;
        }
        String safeHash = sanitizeHash(sha256);
        File file = new File(cacheDir, safeHash + ".png");
        synchronized (ioLock) {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(pngBytes);
            } catch (IOException e) {
                System.err.println("[BtwSkinsServer] Failed to write cached PNG " + safeHash + ": " + e.getMessage());
            }
        }
    }

    public byte[] readCachedPng(String sha256) {
        if (sha256 == null || sha256.isEmpty()) {
            return null;
        }
        File file = new File(cacheDir, sanitizeHash(sha256) + ".png");
        if (!file.exists() || !file.isFile()) {
            return null;
        }
        try {
            return Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            return null;
        }
    }

    public boolean isRecordFresh(PlayerSkinRecord record, long ttlMillis) {
        if (record == null || record.updatedAtMs <= 0L) {
            return false;
        }
        return (System.currentTimeMillis() - record.updatedAtMs) < ttlMillis;
    }

    private static String sanitizeHash(String sha256) {
        return sha256.replaceAll("[^a-fA-F0-9]", "");
    }

    public static final class PlayerSkinRecord {
        /** One of: AUTO, NAME, URL, CLEARED */
        public String mode;
        /** Username (for NAME/AUTO) or direct URL (for URL). */
        public String target;
        /** Resolved provider label (mojang, elyby, littleskin, url, none). */
        public String source;
        /** SHA-256 hex digest of cached PNG. */
        public String sha256;
        /** Epoch millis when this skin was last fetched from origin. */
        public long updatedAtMs;

        public PlayerSkinRecord() {
        }

        public PlayerSkinRecord(String mode, String target, String source, String sha256, long updatedAtMs) {
            this.mode = mode;
            this.target = target;
            this.source = source;
            this.sha256 = sha256;
            this.updatedAtMs = updatedAtMs;
        }
    }
}
