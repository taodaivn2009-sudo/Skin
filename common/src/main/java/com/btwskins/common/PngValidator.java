package com.btwskins.common;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Validates raw PNG byte arrays directly from their PNG signature and IHDR header.
 * Runs safely without AWT or headless display dependencies on dedicated servers.
 */
public final class PngValidator {

    private static final byte[] PNG_SIGNATURE = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final int MIN_PNG_BYTES = 33;

    private PngValidator() {
    }

    public static ValidatedPng validate(byte[] data, int maxBytes) throws IllegalArgumentException {
        if (data == null || data.length < MIN_PNG_BYTES) {
            throw new IllegalArgumentException("Du lieu anh khong phai PNG hop le (qua ngan).");
        }
        int safeCap = Math.min(maxBytes, SkinProtocol.MAX_PACKET_BYTES - 256);
        if (data.length > safeCap) {
            throw new IllegalArgumentException(
                    "Dung luong skin vuot qua gioi han (" + data.length + " > " + safeCap + " bytes)."
            );
        }

        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (data[i] != PNG_SIGNATURE[i]) {
                throw new IllegalArgumentException("Dinh dang file khong phai PNG (sai magic header).");
            }
        }

        int ihdrLength = readIntBE(data, 8);
        if (ihdrLength != 13) {
            throw new IllegalArgumentException("Header IHDR cua PNG khong hop le.");
        }

        if (data[12] != 'I' || data[13] != 'H' || data[14] != 'D' || data[15] != 'R') {
            throw new IllegalArgumentException("Chunk dau tien cua PNG khong phai IHDR.");
        }

        int width = readIntBE(data, 16);
        int height = readIntBE(data, 20);
        boolean validDim = (width == 64 && height == 32) || (width == 64 && height == 64);
        if (!validDim) {
            throw new IllegalArgumentException(
                    "Kich thuoc skin phai la 64x32 hoac 64x64 (hien tai: " + width + "x" + height + ")."
            );
        }

        String hash = sha256Hex(data);
        return new ValidatedPng(width, height, hash, data);
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static int readIntBE(byte[] b, int offset) {
        return ((b[offset] & 0xFF) << 24)
                | ((b[offset + 1] & 0xFF) << 16)
                | ((b[offset + 2] & 0xFF) << 8)
                | (b[offset + 3] & 0xFF);
    }

    public static final class ValidatedPng {
        private final int width;
        private final int height;
        private final String sha256;
        private final byte[] bytes;

        public ValidatedPng(int width, int height, String sha256, byte[] bytes) {
            this.width = width;
            this.height = height;
            this.sha256 = sha256;
            this.bytes = bytes;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public String getSha256() {
            return sha256;
        }

        public byte[] getBytes() {
            return bytes;
        }
    }
}
