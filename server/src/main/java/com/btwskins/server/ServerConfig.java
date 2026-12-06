package com.btwskins.server;

import com.btwskins.common.SkinProtocol;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Server configuration persisted at config/btw-skins/config.json.
 * Compatible with Gson 2.2.2 shipped by Minecraft 1.6.4.
 */
public class ServerConfig {

    public List<String> providerOrder = new ArrayList<>(Arrays.asList("mojang", "elyby", "littleskin"));
    public String mojangProfileUrl = "https://api.mojang.com/users/profiles/minecraft/{username}";
    public String mojangSessionUrl = "https://sessionserver.mojang.com/session/minecraft/profile/{uuid}";
    public String elyBySkinUrl = "https://skinsystem.ely.by/skins/{username}.png";
    public String littleSkinRootUrl = "https://littleskin.cn/csl/";

    public boolean allowUrlSkins = true;
    public List<String> urlWhitelist = new ArrayList<>();
    public List<String> urlBlacklist = new ArrayList<>(Arrays.asList(
            "localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254"
    ));

    public int maxPngBytes = SkinProtocol.DEFAULT_MAX_PNG_BYTES;
    public int cooldownSeconds = 30;
    public int cacheTtlHours = 24;
    public int httpConnectTimeoutMs = 5000;
    public int httpReadTimeoutMs = 8000;
    public int maxRedirects = 5;
    public int workerThreads = 4;
    public String userAgent = "BtwSkinsRestorer/1.0 (Minecraft 1.6.4 BTW CE 3.1.1)";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static ServerConfig loadOrCreate(File configFile) {
        ServerConfig config = new ServerConfig();
        if (configFile.exists() && configFile.isFile()) {
            try (InputStreamReader reader = new InputStreamReader(new FileInputStream(configFile), StandardCharsets.UTF_8)) {
                ServerConfig loaded = GSON.fromJson(reader, ServerConfig.class);
                if (loaded != null) {
                    config = loaded;
                }
            } catch (Exception e) {
                System.err.println("[BtwSkinsServer] Failed to parse config.json, using defaults: " + e.getMessage());
            }
        }
        config.sanitize();
        config.save(configFile);
        return config;
    }

    public void save(File configFile) {
        File parent = configFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(configFile), StandardCharsets.UTF_8)) {
            GSON.toJson(this, writer);
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Could not save config.json: " + e.getMessage());
        }
    }

    public void sanitize() {
        if (providerOrder == null || providerOrder.isEmpty()) {
            providerOrder = new ArrayList<>(Arrays.asList("mojang", "elyby", "littleskin"));
        } else {
            List<String> normalized = new ArrayList<>();
            for (String p : providerOrder) {
                if (p != null && !p.trim().isEmpty()) {
                    normalized.add(p.trim().toLowerCase(Locale.ROOT));
                }
            }
            providerOrder = normalized.isEmpty()
                    ? new ArrayList<>(Arrays.asList("mojang", "elyby", "littleskin"))
                    : normalized;
        }
        if (mojangProfileUrl == null || mojangProfileUrl.trim().isEmpty()) {
            mojangProfileUrl = "https://api.mojang.com/users/profiles/minecraft/{username}";
        }
        if (mojangSessionUrl == null || mojangSessionUrl.trim().isEmpty()) {
            mojangSessionUrl = "https://sessionserver.mojang.com/session/minecraft/profile/{uuid}";
        }
        if (elyBySkinUrl == null || elyBySkinUrl.trim().isEmpty()) {
            elyBySkinUrl = "https://skinsystem.ely.by/skins/{username}.png";
        }
        if (littleSkinRootUrl == null || littleSkinRootUrl.trim().isEmpty()) {
            littleSkinRootUrl = "https://littleskin.cn/csl/";
        }
        if (!littleSkinRootUrl.endsWith("/")) {
            littleSkinRootUrl = littleSkinRootUrl + "/";
        }
        if (urlWhitelist == null) {
            urlWhitelist = new ArrayList<>();
        }
        if (urlBlacklist == null) {
            urlBlacklist = new ArrayList<>();
        }
        // Strictly clamp maxPngBytes so Packet250CustomPayload never overflows 32767 bytes
        if (maxPngBytes < 1024 || maxPngBytes > SkinProtocol.DEFAULT_MAX_PNG_BYTES) {
            maxPngBytes = SkinProtocol.DEFAULT_MAX_PNG_BYTES;
        }
        if (cooldownSeconds < 0) {
            cooldownSeconds = 0;
        }
        if (cacheTtlHours < 1) {
            cacheTtlHours = 24;
        }
        if (httpConnectTimeoutMs < 1000 || httpConnectTimeoutMs > 30000) {
            httpConnectTimeoutMs = 5000;
        }
        if (httpReadTimeoutMs < 1000 || httpReadTimeoutMs > 30000) {
            httpReadTimeoutMs = 8000;
        }
        if (maxRedirects < 0 || maxRedirects > 10) {
            maxRedirects = 5;
        }
        if (workerThreads < 1 || workerThreads > 16) {
            workerThreads = 4;
        }
        if (userAgent == null || userAgent.trim().isEmpty()) {
            userAgent = "BtwSkinsRestorer/1.0 (Minecraft 1.6.4 BTW CE 3.1.1)";
        }
    }

    public long getCacheTtlMillis() {
        return (long) cacheTtlHours * 3600L * 1000L;
    }

    public boolean isHostAllowedForUrlCommand(String host) {
        if (host == null || host.trim().isEmpty()) {
            return false;
        }
        String lowerHost = host.trim().toLowerCase(Locale.ROOT);
        for (String blocked : urlBlacklist) {
            if (blocked == null || blocked.trim().isEmpty()) {
                continue;
            }
            String b = blocked.trim().toLowerCase(Locale.ROOT);
            if (lowerHost.equals(b) || lowerHost.endsWith("." + b)) {
                return false;
            }
        }
        if (urlWhitelist != null && !urlWhitelist.isEmpty()) {
            for (String allowed : urlWhitelist) {
                if (allowed == null || allowed.trim().isEmpty()) {
                    continue;
                }
                String a = allowed.trim().toLowerCase(Locale.ROOT);
                if (lowerHost.equals(a) || lowerHost.endsWith("." + a)) {
                    return true;
                }
            }
            return false;
        }
        return true;
    }
}
