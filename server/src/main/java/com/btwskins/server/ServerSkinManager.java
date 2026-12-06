package com.btwskins.server;

import com.btwskins.common.PngValidator;
import com.btwskins.common.SkinPacketCodec;
import com.btwskins.common.SkinProtocol;
import net.minecraft.server.MinecraftServer;
import net.minecraft.src.ChatMessageComponent;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.EnumChatFormatting;
import net.minecraft.src.ICommandSender;
import net.minecraft.src.Packet250CustomPayload;
import net.minecraft.src.ServerConfigurationManager;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Central coordinator for server-side skin resolution, opt-in client tracking,
 * cooldown enforcement, caching, and live Packet250CustomPayload synchronization.
 */
public class ServerSkinManager {

    private static final ServerSkinManager INSTANCE = new ServerSkinManager();

    private final File configDir = new File("config", "btw-skins");
    private final File configFile = new File(configDir, "config.json");

    private volatile ServerConfig config;
    private SkinStorage storage;
    private final SkinFetcher fetcher = new SkinFetcher();
    private ExecutorService executor;

    /** Normalized usernames of online players whose client sent HELLO on channel BtwSkin. */
    private final Set<String> optInClients = ConcurrentHashMap.newKeySet();

    /** Active resolved skins of currently online players (normalizedUsername -> ActiveSkin). */
    private final Map<String, ActiveSkin> onlineSkins = new ConcurrentHashMap<>();

    /** Per-player command cooldown timestamps in epoch millis. */
    private final Map<String, Long> lastChangeTimes = new ConcurrentHashMap<>();

    private volatile boolean initialized = false;

    private ServerSkinManager() {
    }

    public static ServerSkinManager getInstance() {
        return INSTANCE;
    }

    public synchronized void initialize() {
        if (initialized) {
            return;
        }
        if (!configDir.exists()) {
            configDir.mkdirs();
        }
        this.config = ServerConfig.loadOrCreate(configFile);
        this.storage = new SkinStorage(configDir);
        this.storage.load();
        this.executor = createExecutor(this.config.workerThreads);
        this.initialized = true;
    }

    public synchronized void reloadConfig() {
        ensureInitialized();
        this.config = ServerConfig.loadOrCreate(configFile);
    }

    public synchronized void shutdown() {
        if (storage != null) {
            storage.save();
        }
        optInClients.clear();
        onlineSkins.clear();
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
            executor = null;
        }
        initialized = false;
    }

    public ServerConfig getConfig() {
        ensureInitialized();
        return config;
    }

    private void ensureInitialized() {
        if (!initialized) {
            initialize();
        }
    }

    private ExecutorService createExecutor(int threads) {
        AtomicInteger counter = new AtomicInteger(1);
        return Executors.newFixedThreadPool(Math.max(1, threads), new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "BtwSkins-Worker-" + counter.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        });
    }

    /**
     * Handles incoming BtwSkin packets from a client.
     * Clients without the mod never send this packet and continue playing normally.
     */
    public void handleClientPacket(EntityPlayerMP player, byte[] data) {
        if (player == null || data == null) {
            return;
        }
        ensureInitialized();
        try {
            SkinPacketCodec.DecodedPacket packet = SkinPacketCodec.decode(data, config.maxPngBytes);
            String norm = SkinProtocol.normalizeUsername(player.username);
            if (packet.getOpcode() == SkinProtocol.PACKET_HELLO) {
                optInClients.add(norm);
                sendAllOnlineSkinsTo(player);
            } else if (packet.getOpcode() == SkinProtocol.PACKET_REQUEST_RESYNC) {
                optInClients.add(norm);
                sendAllOnlineSkinsTo(player);
            }
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Ignored malformed BtwSkin packet from "
                    + player.username + ": " + e.getMessage());
        }
    }

    /**
     * Triggered when any player joins the server.
     * Resolves their saved skin or auto-detects via Mojang -> Ely.by -> LittleSkin asynchronously.
     */
    public void onPlayerJoin(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        ensureInitialized();
        final String username = player.username;
        final String norm = SkinProtocol.normalizeUsername(username);
        final ServerConfig cfg = this.config;

        SkinStorage.PlayerSkinRecord record = storage.getRecord(norm);
        if (record != null && "CLEARED".equalsIgnoreCase(record.mode)) {
            onlineSkins.put(norm, ActiveSkin.cleared(username));
            broadcastSkinClear(username);
            return;
        }

        // Try fresh disk cache immediately before hitting remote APIs
        if (record != null && record.sha256 != null && storage.isRecordFresh(record, cfg.getCacheTtlMillis())) {
            byte[] cached = storage.readCachedPng(record.sha256);
            if (cached != null) {
                try {
                    PngValidator.ValidatedPng validated = PngValidator.validate(cached, cfg.maxPngBytes);
                    ActiveSkin active = ActiveSkin.loaded(username, validated.getSha256(), validated.getBytes());
                    onlineSkins.put(norm, active);
                    broadcastSkinData(active);
                    return;
                } catch (IllegalArgumentException ignored) {
                    // Cache corrupted or over new size cap; re-fetch asynchronously below
                }
            }
        }

        // Resolve asynchronously on worker pool so server tick never stalls
        executor.submit(() -> resolveAndApplyAsync(username, record, cfg));
    }

    private void resolveAndApplyAsync(String username, SkinStorage.PlayerSkinRecord existing, ServerConfig cfg) {
        String norm = SkinProtocol.normalizeUsername(username);
        String mode = (existing != null && existing.mode != null) ? existing.mode : "AUTO";
        String target = (existing != null && existing.target != null && !existing.target.isEmpty())
                ? existing.target : username;

        SkinFetcher.FetchResult result;
        if ("URL".equalsIgnoreCase(mode)) {
            result = fetcher.fetchByDirectUrl(target, cfg);
        } else {
            result = fetcher.fetchByName(target, cfg);
        }

        if (result.isSuccess()) {
            PngValidator.ValidatedPng png = result.png;
            storage.writeCachedPng(png.getSha256(), png.getBytes());
            storage.putRecord(norm, new SkinStorage.PlayerSkinRecord(
                    mode, target, result.source, png.getSha256(), System.currentTimeMillis()
            ));
            ActiveSkin active = ActiveSkin.loaded(username, png.getSha256(), png.getBytes());
            onlineSkins.put(norm, active);
            broadcastSkinData(active);
        } else if (existing != null && existing.sha256 != null) {
            // Remote lookup temporarily failed -> fall back to stale disk cache if present
            byte[] stale = storage.readCachedPng(existing.sha256);
            if (stale != null) {
                try {
                    PngValidator.ValidatedPng validated = PngValidator.validate(stale, cfg.maxPngBytes);
                    ActiveSkin active = ActiveSkin.loaded(username, validated.getSha256(), validated.getBytes());
                    onlineSkins.put(norm, active);
                    broadcastSkinData(active);
                } catch (IllegalArgumentException ignored) {
                    // Ignore stale invalid cache
                }
            }
        }
    }

    public void onPlayerQuit(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        String norm = SkinProtocol.normalizeUsername(player.username);
        optInClients.remove(norm);
        onlineSkins.remove(norm);
    }

    public long getRemainingCooldownSeconds(String username, boolean isOp) {
        ensureInitialized();
        if (isOp || config.cooldownSeconds <= 0) {
            return 0;
        }
        String norm = SkinProtocol.normalizeUsername(username);
        Long last = lastChangeTimes.get(norm);
        if (last == null) {
            return 0;
        }
        long elapsedMs = System.currentTimeMillis() - last;
        long requiredMs = config.cooldownSeconds * 1000L;
        if (elapsedMs >= requiredMs) {
            return 0;
        }
        return (requiredMs - elapsedMs + 999L) / 1000L;
    }

    public void markCooldown(String username) {
        lastChangeTimes.put(SkinProtocol.normalizeUsername(username), System.currentTimeMillis());
    }

    public void applySkinByNameAsync(String targetPlayerName, String skinLookupName,
                                     ICommandSender feedbackTarget, boolean bypassCache) {
        ensureInitialized();
        final ServerConfig cfg = this.config;
        final String normTarget = SkinProtocol.normalizeUsername(targetPlayerName);

        sendFeedback(feedbackTarget, EnumChatFormatting.YELLOW,
                "[Skin] Dang tim skin '" + skinLookupName + "' cho " + targetPlayerName + "...");

        executor.submit(() -> {
            SkinFetcher.FetchResult result = fetcher.fetchByName(skinLookupName, cfg);
            if (!result.isSuccess()) {
                sendFeedback(feedbackTarget, EnumChatFormatting.RED,
                        "[Skin] That bai: " + result.errorMessage);
                return;
            }
            PngValidator.ValidatedPng png = result.png;
            storage.writeCachedPng(png.getSha256(), png.getBytes());
            storage.putRecord(normTarget, new SkinStorage.PlayerSkinRecord(
                    "NAME", skinLookupName, result.source, png.getSha256(), System.currentTimeMillis()
            ));

            ActiveSkin active = ActiveSkin.loaded(targetPlayerName, png.getSha256(), png.getBytes());
            if (isPlayerOnline(targetPlayerName)) {
                onlineSkins.put(normTarget, active);
                broadcastSkinData(active);
            }

            sendFeedback(feedbackTarget, EnumChatFormatting.GREEN,
                    "[Skin] Da ap dung skin '" + skinLookupName + "' (" + result.source
                            + ", " + png.getWidth() + "x" + png.getHeight() + ") cho " + targetPlayerName + "!");
        });
    }

    public void applySkinByUrlAsync(String targetPlayerName, String url, ICommandSender feedbackTarget) {
        ensureInitialized();
        final ServerConfig cfg = this.config;
        if (!cfg.allowUrlSkins) {
            sendFeedback(feedbackTarget, EnumChatFormatting.RED,
                    "[Skin] Tinh nang /skin url hien dang bi tat tren server.");
            return;
        }
        final String normTarget = SkinProtocol.normalizeUsername(targetPlayerName);

        sendFeedback(feedbackTarget, EnumChatFormatting.YELLOW,
                "[Skin] Dang tai va kiem duyet anh PNG tu URL cho " + targetPlayerName + "...");

        executor.submit(() -> {
            SkinFetcher.FetchResult result = fetcher.fetchByDirectUrl(url, cfg);
            if (!result.isSuccess()) {
                sendFeedback(feedbackTarget, EnumChatFormatting.RED,
                        "[Skin] Khong the ap dung URL: " + result.errorMessage);
                return;
            }
            PngValidator.ValidatedPng png = result.png;
            storage.writeCachedPng(png.getSha256(), png.getBytes());
            storage.putRecord(normTarget, new SkinStorage.PlayerSkinRecord(
                    "URL", url, "url", png.getSha256(), System.currentTimeMillis()
            ));

            ActiveSkin active = ActiveSkin.loaded(targetPlayerName, png.getSha256(), png.getBytes());
            if (isPlayerOnline(targetPlayerName)) {
                onlineSkins.put(normTarget, active);
                broadcastSkinData(active);
            }

            sendFeedback(feedbackTarget, EnumChatFormatting.GREEN,
                    "[Skin] Da ap dung skin tu URL (" + png.getWidth() + "x" + png.getHeight()
                            + ", " + png.getBytes().length + " bytes) cho " + targetPlayerName + "!");
        });
    }

    public void clearPlayerSkin(String targetPlayerName, ICommandSender feedbackTarget) {
        ensureInitialized();
        String normTarget = SkinProtocol.normalizeUsername(targetPlayerName);
        storage.putRecord(normTarget, new SkinStorage.PlayerSkinRecord(
                "CLEARED", "", "none", "", System.currentTimeMillis()
        ));
        if (isPlayerOnline(targetPlayerName)) {
            onlineSkins.put(normTarget, ActiveSkin.cleared(targetPlayerName));
            broadcastSkinClear(targetPlayerName);
        }
        sendFeedback(feedbackTarget, EnumChatFormatting.GREEN,
                "[Skin] Da xoa skin tuy chinh cua " + targetPlayerName + " (ve Steve mac dinh).");
    }

    public void forceUpdateSkinAsync(String targetPlayerName, ICommandSender feedbackTarget) {
        ensureInitialized();
        String normTarget = SkinProtocol.normalizeUsername(targetPlayerName);
        SkinStorage.PlayerSkinRecord record = storage.getRecord(normTarget);

        if (record != null && "URL".equalsIgnoreCase(record.mode) && record.target != null && !record.target.isEmpty()) {
            applySkinByUrlAsync(targetPlayerName, record.target, feedbackTarget);
            return;
        }

        String lookupName = (record != null && "NAME".equalsIgnoreCase(record.mode)
                && record.target != null && !record.target.isEmpty())
                ? record.target
                : targetPlayerName;
        applySkinByNameAsync(targetPlayerName, lookupName, feedbackTarget, true);
    }

    private void sendAllOnlineSkinsTo(EntityPlayerMP recipient) {
        for (ActiveSkin skin : onlineSkins.values()) {
            if (skin.cleared) {
                sendSkinClearToPlayer(recipient, skin.username);
            } else if (skin.pngBytes != null) {
                sendSkinDataToPlayer(recipient, skin);
            }
        }
    }

    private void broadcastSkinData(ActiveSkin skin) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        byte[] payload;
        try {
            payload = SkinPacketCodec.encodeSkinData(skin.username, skin.sha256, skin.pngBytes);
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Cannot encode SKIN_DATA for " + skin.username + ": " + e.getMessage());
            return;
        }
        broadcastRawToOptInClients(server.getConfigurationManager(), payload);
    }

    private void broadcastSkinClear(String username) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        byte[] payload;
        try {
            payload = SkinPacketCodec.encodeSkinClear(username);
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Cannot encode SKIN_CLEAR for " + username + ": " + e.getMessage());
            return;
        }
        broadcastRawToOptInClients(server.getConfigurationManager(), payload);
    }

    @SuppressWarnings("unchecked")
    private void broadcastRawToOptInClients(ServerConfigurationManager scm, byte[] payload) {
        List<EntityPlayerMP> players = (List<EntityPlayerMP>) scm.playerEntityList;
        for (EntityPlayerMP p : players) {
            if (p != null && optInClients.contains(SkinProtocol.normalizeUsername(p.username))) {
                sendRawPacket(p, payload);
            }
        }
    }

    private void sendSkinDataToPlayer(EntityPlayerMP recipient, ActiveSkin skin) {
        try {
            byte[] payload = SkinPacketCodec.encodeSkinData(skin.username, skin.sha256, skin.pngBytes);
            sendRawPacket(recipient, payload);
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Failed to send SKIN_DATA to " + recipient.username + ": " + e.getMessage());
        }
    }

    private void sendSkinClearToPlayer(EntityPlayerMP recipient, String targetUsername) {
        try {
            byte[] payload = SkinPacketCodec.encodeSkinClear(targetUsername);
            sendRawPacket(recipient, payload);
        } catch (IOException e) {
            System.err.println("[BtwSkinsServer] Failed to send SKIN_CLEAR to " + recipient.username + ": " + e.getMessage());
        }
    }

    private void sendRawPacket(EntityPlayerMP recipient, byte[] payload) {
        if (recipient == null || recipient.playerNetServerHandler == null) {
            return;
        }
        try {
            Packet250CustomPayload packet = new Packet250CustomPayload(SkinProtocol.CHANNEL, payload);
            recipient.playerNetServerHandler.sendPacket(packet);
        } catch (Exception e) {
            System.err.println("[BtwSkinsServer] Error sending packet to " + recipient.username + ": " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private boolean isPlayerOnline(String username) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return false;
        }
        String norm = SkinProtocol.normalizeUsername(username);
        for (EntityPlayerMP p : (List<EntityPlayerMP>) server.getConfigurationManager().playerEntityList) {
            if (p != null && SkinProtocol.normalizeUsername(p.username).equals(norm)) {
                return true;
            }
        }
        return false;
    }

    public static void sendFeedback(ICommandSender sender, EnumChatFormatting color, String message) {
        if (sender == null) {
            return;
        }
        try {
            ChatMessageComponent component = ChatMessageComponent.createFromText(message);
            if (color != null) {
                component.setColor(color);
            }
            sender.sendChatToPlayer(component);
        } catch (Exception e) {
            System.out.println(message);
        }
    }

    private static final class ActiveSkin {
        final String username;
        final boolean cleared;
        final String sha256;
        final byte[] pngBytes;

        private ActiveSkin(String username, boolean cleared, String sha256, byte[] pngBytes) {
            this.username = username;
            this.cleared = cleared;
            this.sha256 = sha256;
            this.pngBytes = pngBytes;
        }

        static ActiveSkin loaded(String username, String sha256, byte[] pngBytes) {
            return new ActiveSkin(username, false, sha256, pngBytes);
        }

        static ActiveSkin cleared(String username) {
            return new ActiveSkin(username, true, null, null);
        }
    }
}
