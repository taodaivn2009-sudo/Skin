package com.btwskins.client;

import com.btwskins.common.PngValidator;
import com.btwskins.common.SkinConverter;
import com.btwskins.common.SkinPacketCodec;
import com.btwskins.common.SkinProtocol;
import net.minecraft.src.AbstractClientPlayer;
import net.minecraft.src.Minecraft;
import net.minecraft.src.ResourceLocation;
import net.minecraft.src.TextureManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages client-side skin decoding (async worker), OpenGL texture upload/disposal
 * (main render thread), and TextureManager / AbstractClientPlayer integration.
 */
public class ClientSkinManager {

    private static final ClientSkinManager INSTANCE = new ClientSkinManager();
    private static final int MAX_UPLOADS_PER_TICK = 4;

    private ExecutorService decodeExecutor;
    private volatile boolean initialized = false;

    /** Active uploaded skins keyed by normalized username. */
    private final Map<String, ClientSkinEntry> activeSkins = new ConcurrentHashMap<>();

    /** Players explicitly cleared to default Steve via SKIN_CLEAR packet. */
    private final Set<String> clearedPlayers = ConcurrentHashMap.newKeySet();

    /** Pending decoded 64x32 images waiting for safe upload on the OpenGL render thread. */
    private final ConcurrentLinkedQueue<PendingUpload> uploadQueue = new ConcurrentLinkedQueue<>();

    /** Pending CLEAR events to execute texture disposal safely on the OpenGL render thread. */
    private final ConcurrentLinkedQueue<String> clearQueue = new ConcurrentLinkedQueue<>();

    /** Flag requesting a full VRAM/RAM wipe on the next render tick (used on disconnect). */
    private final AtomicBoolean pendingFullClear = new AtomicBoolean(false);

    /** Generation counter to discard stale async decodes after a disconnect/reconnect. */
    private final AtomicInteger sessionGeneration = new AtomicInteger(0);

    private ClientSkinManager() {
    }

    public static ClientSkinManager getInstance() {
        return INSTANCE;
    }

    public synchronized void initialize() {
        if (initialized) {
            return;
        }
        AtomicInteger counter = new AtomicInteger(1);
        this.decodeExecutor = Executors.newFixedThreadPool(2, new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "BtwSkins-Decode-" + counter.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        });
        this.initialized = true;
    }

    private void ensureInitialized() {
        if (!initialized) {
            initialize();
        }
    }

    /**
     * Handles incoming Packet250CustomPayload bytes on channel "BtwSkin".
     */
    public void handleServerPacket(byte[] data) {
        if (data == null || data.length == 0) {
            return;
        }
        ensureInitialized();
        try {
            SkinPacketCodec.DecodedPacket packet = SkinPacketCodec.decode(data, SkinProtocol.MAX_PACKET_BYTES);
            if (packet.getOpcode() == SkinProtocol.PACKET_SKIN_DATA) {
                enqueueDecodeAsync(packet.getUsername(), packet.getSha256(), packet.getPngBytes());
            } else if (packet.getOpcode() == SkinProtocol.PACKET_SKIN_CLEAR) {
                String norm = SkinProtocol.normalizeUsername(packet.getUsername());
                if (!norm.isEmpty()) {
                    clearedPlayers.add(norm);
                    clearQueue.add(norm);
                }
            }
        } catch (IOException e) {
            System.err.println("[BtwSkinsClient] Ignored invalid BtwSkin packet: " + e.getMessage());
        }
    }

    private void enqueueDecodeAsync(final String originalUsername, final String sha256, final byte[] pngBytes) {
        final String norm = SkinProtocol.normalizeUsername(originalUsername);
        if (norm.isEmpty() || pngBytes == null || pngBytes.length == 0) {
            return;
        }

        // Skip redundant decode if identical skin hash is already uploaded
        ClientSkinEntry existing = activeSkins.get(norm);
        if (existing != null && sha256 != null && sha256.equals(existing.sha256) && !clearedPlayers.contains(norm)) {
            return;
        }

        final int generation = sessionGeneration.get();
        decodeExecutor.submit(() -> {
            if (generation != sessionGeneration.get()) {
                return;
            }
            try {
                // Verify PNG header & 64x32 / 64x64 dimensions before ImageIO decoding
                PngValidator.ValidatedPng validated = PngValidator.validate(pngBytes, SkinProtocol.MAX_PACKET_BYTES - 256);
                BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(validated.getBytes()));
                if (decoded == null) {
                    return;
                }
                // Convert 64x64 (including Alex 3px arms + outer layers) to clean 64x32 legacy image
                BufferedImage legacy64x32 = SkinConverter.toLegacy64x32(decoded);
                if (generation != sessionGeneration.get()) {
                    return;
                }
                String effectiveHash = (sha256 != null && !sha256.isEmpty()) ? sha256 : validated.getSha256();
                uploadQueue.add(new PendingUpload(generation, norm, originalUsername, effectiveHash, legacy64x32));
            } catch (Exception e) {
                System.err.println("[BtwSkinsClient] Failed to decode skin for " + originalUsername + ": " + e.getMessage());
            }
        });
    }

    /**
     * Called at the head of Minecraft#runTick() on the main OpenGL thread.
     * Processes disconnects, skin clears, and bounded GL texture uploads cleanly.
     */
    public void onClientTick() {
        if (pendingFullClear.compareAndSet(true, false)) {
            clearAllOnRenderThread();
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        TextureManager textureManager = mc.getTextureManager();

        String clearNorm;
        while ((clearNorm = clearQueue.poll()) != null) {
            disposePlayerTexture(textureManager, clearNorm);
        }

        int currentGen = sessionGeneration.get();
        int uploadedThisTick = 0;
        PendingUpload pending;
        while (uploadedThisTick < MAX_UPLOADS_PER_TICK && (pending = uploadQueue.poll()) != null) {
            if (pending.generation != currentGen) {
                continue;
            }
            applyUploadedTexture(textureManager, pending);
            uploadedThisTick++;
        }
    }

    private void applyUploadedTexture(TextureManager textureManager, PendingUpload pending) {
        clearedPlayers.remove(pending.normalizedName);
        disposePlayerTexture(textureManager, pending.normalizedName);

        String shortHash = pending.sha256.length() > 12 ? pending.sha256.substring(0, 12) : pending.sha256;
        ResourceLocation customLoc = new ResourceLocation(
                "btwskins",
                "skins/" + pending.normalizedName + "_" + shortHash
        );
        ResourceLocation vanillaLoc = AbstractClientPlayer.getLocationSkin(pending.originalUsername);

        CustomSkinTexture texture = new CustomSkinTexture(pending.legacyImage);
        texture.uploadOnRenderThread();

        // Register in TextureManager under BOTH our custom ResourceLocation and the standard
        // AbstractClientPlayer skin location so third-party mods (minimaps, Chat Heads, etc.)
        // automatically render the updated skin without compatibility shims.
        textureManager.mapTextureObjects.put(customLoc, texture);
        textureManager.mapTextureObjects.put(vanillaLoc, texture);

        activeSkins.put(pending.normalizedName, new ClientSkinEntry(
                pending.originalUsername, pending.sha256, customLoc, vanillaLoc, texture
        ));
    }

    private void disposePlayerTexture(TextureManager textureManager, String normalizedName) {
        ClientSkinEntry old = activeSkins.remove(normalizedName);
        if (old == null) {
            return;
        }
        if (textureManager != null && textureManager.mapTextureObjects != null) {
            textureManager.mapTextureObjects.remove(old.customLocation);
            Object vanillaObj = textureManager.mapTextureObjects.get(old.vanillaLocation);
            if (vanillaObj == old.texture) {
                textureManager.mapTextureObjects.remove(old.vanillaLocation);
            }
        }
        old.texture.releaseOnRenderThread();
    }

    /**
     * Marks cache for disposal on the next render tick (safe from network/packet threads).
     */
    public void scheduleClearAll() {
        sessionGeneration.incrementAndGet();
        uploadQueue.clear();
        clearQueue.clear();
        clearedPlayers.clear();
        pendingFullClear.set(true);
    }

    /**
     * Immediately frees all GL textures and RAM caches on the main OpenGL render thread.
     */
    public void clearAllOnRenderThread() {
        sessionGeneration.incrementAndGet();
        uploadQueue.clear();
        clearQueue.clear();
        clearedPlayers.clear();

        Minecraft mc = Minecraft.getMinecraft();
        TextureManager textureManager = (mc != null) ? mc.getTextureManager() : null;

        for (String key : activeSkins.keySet().toArray(new String[0])) {
            disposePlayerTexture(textureManager, key);
        }
        activeSkins.clear();
    }

    /**
     * Resolves the ResourceLocation override for AbstractClientPlayer#getLocationSkin().
     * Returns null when no override is active so BTW CE default skin handling stays untouched.
     */
    public ResourceLocation resolveSkinLocation(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }
        String norm = SkinProtocol.normalizeUsername(username);
        if (clearedPlayers.contains(norm)) {
            return AbstractClientPlayer.locationStevePng;
        }
        ClientSkinEntry entry = activeSkins.get(norm);
        if (entry != null && entry.texture.isTextureUploaded()) {
            return entry.customLocation;
        }
        return null;
    }

    /**
     * Resolves the CustomSkinTexture override for AbstractClientPlayer#getTextureSkin()
     * and AbstractClientPlayer#getDownloadImageSkin().
     */
    public CustomSkinTexture resolveSkinTexture(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }
        String norm = SkinProtocol.normalizeUsername(username);
        if (clearedPlayers.contains(norm)) {
            return null;
        }
        ClientSkinEntry entry = activeSkins.get(norm);
        if (entry != null && entry.texture.isTextureUploaded()) {
            return entry.texture;
        }
        return null;
    }

    private static final class ClientSkinEntry {
        final String originalUsername;
        final String sha256;
        final ResourceLocation customLocation;
        final ResourceLocation vanillaLocation;
        final CustomSkinTexture texture;

        ClientSkinEntry(String originalUsername, String sha256,
                        ResourceLocation customLocation, ResourceLocation vanillaLocation,
                        CustomSkinTexture texture) {
            this.originalUsername = originalUsername;
            this.sha256 = sha256;
            this.customLocation = customLocation;
            this.vanillaLocation = vanillaLocation;
            this.texture = texture;
        }
    }

    private static final class PendingUpload {
        final int generation;
        final String normalizedName;
        final String originalUsername;
        final String sha256;
        final BufferedImage legacyImage;

        PendingUpload(int generation, String normalizedName, String originalUsername,
                      String sha256, BufferedImage legacyImage) {
            this.generation = generation;
            this.normalizedName = normalizedName;
            this.originalUsername = originalUsername;
            this.sha256 = sha256;
            this.legacyImage = legacyImage;
        }
    }
}
