package com.btwskins.common;

import java.util.Locale;

/**
 * Shared protocol constants for Server <-> Client communication over
 * Minecraft 1.6.4 Packet250CustomPayload.
 */
public final class SkinProtocol {

    /**
     * Custom payload channel name (<= 20 chars limit in MC 1.6.4).
     */
    public static final String CHANNEL = "BtwSkin";

    /**
     * Wire protocol version exchanged during opt-in HELLO handshake.
     */
    public static final int PROTOCOL_VERSION = 1;

    /**
     * Hard maximum byte length for Minecraft 1.6.4 Packet250CustomPayload (signed short max).
     */
    public static final int MAX_PACKET_BYTES = 32767;

    /**
     * Default safe maximum PNG payload size (24 KiB) leaving ample headroom
     * for opcode, username, and SHA-256 metadata inside Packet250CustomPayload.
     */
    public static final int DEFAULT_MAX_PNG_BYTES = 24 * 1024;

    /**
     * Maximum accepted username length in protocol frames.
     */
    public static final int MAX_USERNAME_LENGTH = 32;

    /**
     * Maximum accepted SHA-256 hex digest length.
     */
    public static final int MAX_HASH_LENGTH = 64;

    /** Client -> Server: opt-in handshake announcing protocol version. */
    public static final byte PACKET_HELLO = 0x01;

    /** Server -> Client: verified PNG skin bytes + SHA-256 hash for a player. */
    public static final byte PACKET_SKIN_DATA = 0x02;

    /** Server -> Client: revert player back to default Steve skin. */
    public static final byte PACKET_SKIN_CLEAR = 0x03;

    /** Client -> Server: request full resync of all online custom skins. */
    public static final byte PACKET_REQUEST_RESYNC = 0x04;

    private SkinProtocol() {
    }

    /**
     * Normalizes player usernames consistently across caches, disk storage, and packet maps.
     */
    public static String normalizeUsername(String username) {
        if (username == null) {
            return "";
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Validates standard Minecraft username characters (1-16 chars, ASCII letters/digits/underscore).
     */
    public static boolean isValidMinecraftUsername(String username) {
        if (username == null || username.isEmpty() || username.length() > 16) {
            return false;
        }
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
