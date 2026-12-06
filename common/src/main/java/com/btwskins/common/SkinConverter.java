package com.btwskins.common;

import java.awt.image.BufferedImage;

/**
 * Converts modern 64x64 Minecraft skins cleanly into legacy 64x32 skins compatible with
 * Minecraft 1.6.4's Steve ModelBiped without modifying RenderPlayer or ModelBiped.
 *
 * Key guarantees:
 *  - 64x32 skins are kept intact (normalized to ARGB with opaque base regions).
 *  - 64x64 skins bake outer jacket/pants/sleeve layers cleanly onto base regions.
 *  - Slim Alex 3px arms are automatically detected and expanded/padded onto the 4px Steve
 *    arm UV layout so zero black vertical stripes appear on 1.6.4 player models.
 */
public final class SkinConverter {

    private SkinConverter() {
    }

    /**
     * Converts a 64x32 or 64x64 BufferedImage into a clean 64x32 TYPE_INT_ARGB legacy skin.
     */
    public static BufferedImage toLegacy64x32(BufferedImage source) {
        if (source == null) {
            throw new IllegalArgumentException("Source skin image cannot be null");
        }
        int width = source.getWidth();
        int height = source.getHeight();
        if (width != 64 || (height != 32 && height != 64)) {
            throw new IllegalArgumentException("Unsupported skin dimensions: " + width + "x" + height);
        }

        BufferedImage output = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);

        // Copy top 64x32 (head, hat, right leg, torso, right arm)
        copyRect(source, 0, 0, output, 0, 0, 64, 32);

        if (height == 64) {
            boolean slimAlex = isSlimAlexArm(source);

            // If Alex 3px slim arm is detected, remap the 3px arm faces to 4px Steve UV
            if (slimAlex) {
                BufferedImage expandedBaseArm = expandAlexArmToSteve(source, 40, 16);
                copyRect(expandedBaseArm, 0, 0, output, 40, 16, 16, 16);
            }

            // Bake modern 64x64 second-layer overlays onto the 64x32 base layers:
            // Right pants overlay (0,32 -> 0,16)
            blendRect(source, 0, 32, output, 0, 16, 16, 16);
            // Jacket overlay (16,32 -> 16,16)
            blendRect(source, 16, 32, output, 16, 16, 24, 16);
            // Right sleeve overlay (40,32 -> 40,16)
            if (slimAlex) {
                BufferedImage expandedSleeve = expandAlexArmToSteve(source, 40, 32);
                blendRect(expandedSleeve, 0, 0, output, 40, 16, 16, 16);
            } else {
                blendRect(source, 40, 32, output, 40, 16, 16, 16);
            }
        }

        // Enforce opaque alpha on base regions (1.6.4 renders transparent base pixels black),
        // while preserving transparency in the hat overlay region (32..63, 0..15).
        makeRegionOpaque(output, 0, 0, 32, 16);   // Head base
        makeRegionOpaque(output, 0, 16, 64, 16);  // Legs, Torso, Arms

        return output;
    }

    /**
     * Detects whether a 64x64 skin uses the slim Alex 3px arm layout.
     * In a 3px Alex arm UV at (40..55, 16..31), columns x=54 and x=55 for y=20..31 are unused
     * (transparent), whereas x=44..46 for y=20..31 contain the opaque arm front texture.
     */
    public static boolean isSlimAlexArm(BufferedImage img) {
        if (img.getWidth() != 64 || img.getHeight() != 64) {
            return false;
        }
        int unusedTransparent = 0;
        int unusedTotal = 0;
        for (int y = 20; y < 32; y++) {
            for (int x = 54; x < 56; x++) {
                unusedTotal++;
                int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha < 128) {
                    unusedTransparent++;
                }
            }
        }

        int armOpaque = 0;
        for (int y = 20; y < 32; y++) {
            for (int x = 44; x < 47; x++) {
                int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha >= 128) {
                    armOpaque++;
                }
            }
        }

        return unusedTransparent == unusedTotal && armOpaque >= 18;
    }

    /**
     * Expands a 3px Alex arm UV block (origin srcX, srcY) cleanly into a 16x16 Steve 4px arm block.
     *
     * Alex 3px layout (relative to origin):
     *   Top cap    : x=4..6,  y=0..3  (3x4) -> Steve x=4..7,  y=0..3  (4x4)
     *   Bottom cap : x=7..9,  y=0..3  (3x4) -> Steve x=8..11, y=0..3  (4x4)
     *   Outer side : x=0..3,  y=4..15 (4x12) -> Steve x=0..3,  y=4..15 (4x12)
     *   Front face : x=4..6,  y=4..15 (3x12) -> Steve x=4..7,  y=4..15 (4x12)
     *   Inner side : x=7..10, y=4..15 (4x12) -> Steve x=8..11, y=4..15 (4x12)
     *   Back face  : x=11..13,y=4..15 (3x12) -> Steve x=12..15,y=4..15 (4x12)
     */
    private static BufferedImage expandAlexArmToSteve(BufferedImage src, int srcX, int srcY) {
        BufferedImage arm = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);

        // Top cap (3x4 -> 4x4 by duplicating right edge column)
        for (int y = 0; y < 4; y++) {
            arm.setRGB(4, y, src.getRGB(srcX + 4, srcY + y));
            arm.setRGB(5, y, src.getRGB(srcX + 5, srcY + y));
            arm.setRGB(6, y, src.getRGB(srcX + 6, srcY + y));
            arm.setRGB(7, y, src.getRGB(srcX + 6, srcY + y));
        }

        // Bottom cap (3x4 -> 4x4)
        for (int y = 0; y < 4; y++) {
            arm.setRGB(8, y, src.getRGB(srcX + 7, srcY + y));
            arm.setRGB(9, y, src.getRGB(srcX + 8, srcY + y));
            arm.setRGB(10, y, src.getRGB(srcX + 9, srcY + y));
            arm.setRGB(11, y, src.getRGB(srcX + 9, srcY + y));
        }

        // Side/Front/Inner/Back faces (height 12, y=4..15)
        for (int y = 4; y < 16; y++) {
            // Outer side (4px unchanged: 0..3)
            for (int x = 0; x < 4; x++) {
                arm.setRGB(x, y, src.getRGB(srcX + x, srcY + y));
            }
            // Front face (3px -> 4px: 4..6 -> 4..7)
            arm.setRGB(4, y, src.getRGB(srcX + 4, srcY + y));
            arm.setRGB(5, y, src.getRGB(srcX + 5, srcY + y));
            arm.setRGB(6, y, src.getRGB(srcX + 6, srcY + y));
            arm.setRGB(7, y, src.getRGB(srcX + 6, srcY + y));

            // Inner side (4px shifted: 7..10 -> 8..11)
            for (int i = 0; i < 4; i++) {
                arm.setRGB(8 + i, y, src.getRGB(srcX + 7 + i, srcY + y));
            }

            // Back face (3px -> 4px: 11..13 -> 12..15)
            arm.setRGB(12, y, src.getRGB(srcX + 11, srcY + y));
            arm.setRGB(13, y, src.getRGB(srcX + 12, srcY + y));
            arm.setRGB(14, y, src.getRGB(srcX + 13, srcY + y));
            arm.setRGB(15, y, src.getRGB(srcX + 13, srcY + y));
        }

        return arm;
    }

    private static void copyRect(BufferedImage src, int sx, int sy, BufferedImage dst, int dx, int dy, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                dst.setRGB(dx + x, dy + y, src.getRGB(sx + x, sy + y));
            }
        }
    }

    private static void blendRect(BufferedImage src, int sx, int sy, BufferedImage dst, int dx, int dy, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int overlay = src.getRGB(sx + x, sy + y);
                int oa = (overlay >>> 24) & 0xFF;
                if (oa == 0) {
                    continue;
                }
                if (oa == 255) {
                    dst.setRGB(dx + x, dy + y, overlay);
                    continue;
                }
                int base = dst.getRGB(dx + x, dy + y);
                int br = (base >>> 16) & 0xFF;
                int bg = (base >>> 8) & 0xFF;
                int bb = base & 0xFF;

                int or = (overlay >>> 16) & 0xFF;
                int og = (overlay >>> 8) & 0xFF;
                int ob = overlay & 0xFF;

                int invA = 255 - oa;
                int r = (or * oa + br * invA) / 255;
                int g = (og * oa + bg * invA) / 255;
                int b = (ob * oa + bb * invA) / 255;
                dst.setRGB(dx + x, dy + y, (0xFF << 24) | (r << 16) | (g << 8) | b);
            }
        }
    }

    private static void makeRegionOpaque(BufferedImage img, int rx, int ry, int w, int h) {
        for (int y = ry; y < ry + h; y++) {
            for (int x = rx; x < rx + w; x++) {
                int argb = img.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a > 0 && a < 255) {
                    img.setRGB(x, y, argb | 0xFF000000);
                }
            }
        }
    }
}
