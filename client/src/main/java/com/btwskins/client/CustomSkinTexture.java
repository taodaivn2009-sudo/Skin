package com.btwskins.client;

import net.minecraft.src.AbstractClientPlayer;
import net.minecraft.src.ResourceManager;
import net.minecraft.src.TextureUtil;
import net.minecraft.src.ThreadDownloadImageData;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * GL4ES / ARM Mali-G68 friendly OpenGL texture wrapper that extends ThreadDownloadImageData
 * so third-party client mods (minimaps, chat heads, player head overlays) can inspect
 * AbstractClientPlayer#getTextureSkin() and #isTextureUploaded() seamlessly without
 * triggering remote HTTP downloads or touching RenderPlayer/ModelBiped.
 */
public class CustomSkinTexture extends ThreadDownloadImageData {

    private BufferedImage pendingImage;
    private volatile boolean uploaded = false;
    private volatile boolean disposed = false;

    public CustomSkinTexture(BufferedImage legacy64x32Image) {
        // Passing null URL/buffer avoids launching any background network thread.
        super((String) null, AbstractClientPlayer.locationStevePng, null);
        this.pendingImage = legacy64x32Image;
    }

    /**
     * Must be invoked on the main OpenGL render thread.
     * Allocates a crisp GL_NEAREST 2D texture and releases the BufferedImage immediately after upload.
     */
    public void uploadOnRenderThread() {
        if (disposed || uploaded) {
            return;
        }
        BufferedImage img = this.pendingImage;
        if (img == null) {
            return;
        }
        if (this.glTextureId == -1) {
            this.glTextureId = TextureUtil.glGenTextures();
        }
        // blur=false -> GL_NEAREST, clamp=false -> standard MC skin wrapping; no shaders needed.
        TextureUtil.uploadTextureImageAllocate(this.glTextureId, img, false, false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.glTextureId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

        this.uploaded = true;
        this.pendingImage = null;
    }

    @Override
    public int getGlTextureId() {
        if (!uploaded && !disposed && pendingImage != null) {
            uploadOnRenderThread();
        }
        if (this.glTextureId == -1) {
            return super.getGlTextureId();
        }
        return this.glTextureId;
    }

    @Override
    public void loadTexture(ResourceManager resourceManager) throws IOException {
        if (!uploaded && !disposed && pendingImage != null) {
            uploadOnRenderThread();
        }
    }

    @Override
    public boolean isTextureUploaded() {
        return this.uploaded && !this.disposed && this.glTextureId != -1;
    }

    /**
     * Deletes the underlying OpenGL texture object on the render thread to prevent VRAM leaks
     * across repeated skin changes or server disconnects (critical on mobile/GL4ES GPUs).
     */
    public void releaseOnRenderThread() {
        if (disposed) {
            return;
        }
        this.disposed = true;
        this.uploaded = false;
        this.pendingImage = null;
        if (this.glTextureId != -1) {
            try {
                GL11.glDeleteTextures(this.glTextureId);
            } catch (Throwable ignored) {
                // Safe guard if OpenGL context is already tearing down
            }
            this.glTextureId = -1;
        }
    }
}
