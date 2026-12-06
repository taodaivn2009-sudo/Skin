package com.btwskins.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Binary encoder/decoder for BtwSkin Packet250CustomPayload frames.
 * Strictly enforces MC 1.6.4's 32767-byte Packet250CustomPayload limit.
 */
public final class SkinPacketCodec {

    private SkinPacketCodec() {
    }

    public static byte[] encodeHello(int protocolVersion) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeByte(SkinProtocol.PACKET_HELLO);
            out.writeInt(protocolVersion);
        }
        return baos.toByteArray();
    }

    public static byte[] encodeRequestResync() throws IOException {
        return new byte[]{SkinProtocol.PACKET_REQUEST_RESYNC};
    }

    public static byte[] encodeSkinData(String username, String sha256, byte[] pngBytes) throws IOException {
        if (username == null || username.isEmpty() || username.length() > SkinProtocol.MAX_USERNAME_LENGTH) {
            throw new IOException("Invalid username length for SKIN_DATA packet");
        }
        if (sha256 == null || sha256.length() > SkinProtocol.MAX_HASH_LENGTH) {
            throw new IOException("Invalid SHA-256 hash for SKIN_DATA packet");
        }
        if (pngBytes == null || pngBytes.length == 0) {
            throw new IOException("PNG payload cannot be empty");
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream(pngBytes.length + 128);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeByte(SkinProtocol.PACKET_SKIN_DATA);
            out.writeUTF(username);
            out.writeUTF(sha256);
            out.writeInt(pngBytes.length);
            out.write(pngBytes);
        }

        byte[] payload = baos.toByteArray();
        if (payload.length > SkinProtocol.MAX_PACKET_BYTES) {
            throw new IOException("Encoded SKIN_DATA packet exceeds 32767-byte MC 1.6.4 limit: " + payload.length);
        }
        return payload;
    }

    public static byte[] encodeSkinClear(String username) throws IOException {
        if (username == null || username.isEmpty() || username.length() > SkinProtocol.MAX_USERNAME_LENGTH) {
            throw new IOException("Invalid username length for SKIN_CLEAR packet");
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream(48);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeByte(SkinProtocol.PACKET_SKIN_CLEAR);
            out.writeUTF(username);
        }
        return baos.toByteArray();
    }

    public static DecodedPacket decode(byte[] data, int maxPngBytes) throws IOException {
        if (data == null || data.length == 0) {
            throw new IOException("Empty BtwSkin packet");
        }
        if (data.length > SkinProtocol.MAX_PACKET_BYTES) {
            throw new IOException("Packet exceeds maximum allowed size: " + data.length);
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            byte opcode = in.readByte();
            switch (opcode) {
                case SkinProtocol.PACKET_HELLO: {
                    int version = in.readInt();
                    return new DecodedPacket(opcode, version, null, null, null);
                }
                case SkinProtocol.PACKET_REQUEST_RESYNC: {
                    return new DecodedPacket(opcode, 0, null, null, null);
                }
                case SkinProtocol.PACKET_SKIN_CLEAR: {
                    String username = in.readUTF();
                    if (username.isEmpty() || username.length() > SkinProtocol.MAX_USERNAME_LENGTH) {
                        throw new IOException("Invalid username in SKIN_CLEAR");
                    }
                    return new DecodedPacket(opcode, 0, username, null, null);
                }
                case SkinProtocol.PACKET_SKIN_DATA: {
                    String username = in.readUTF();
                    if (username.isEmpty() || username.length() > SkinProtocol.MAX_USERNAME_LENGTH) {
                        throw new IOException("Invalid username in SKIN_DATA");
                    }
                    String sha256 = in.readUTF();
                    if (sha256.length() > SkinProtocol.MAX_HASH_LENGTH) {
                        throw new IOException("Invalid hash length in SKIN_DATA");
                    }
                    int pngLen = in.readInt();
                    int effectiveCap = Math.min(maxPngBytes, SkinProtocol.MAX_PACKET_BYTES);
                    if (pngLen <= 0 || pngLen > effectiveCap || pngLen > in.available()) {
                        throw new IOException("Invalid PNG payload length in SKIN_DATA: " + pngLen);
                    }
                    byte[] pngBytes = new byte[pngLen];
                    in.readFully(pngBytes);
                    return new DecodedPacket(opcode, 0, username, sha256, pngBytes);
                }
                default:
                    throw new IOException("Unknown BtwSkin opcode: " + opcode);
            }
        }
    }

    public static final class DecodedPacket {
        private final byte opcode;
        private final int protocolVersion;
        private final String username;
        private final String sha256;
        private final byte[] pngBytes;

        public DecodedPacket(byte opcode, int protocolVersion, String username, String sha256, byte[] pngBytes) {
            this.opcode = opcode;
            this.protocolVersion = protocolVersion;
            this.username = username;
            this.sha256 = sha256;
            this.pngBytes = pngBytes;
        }

        public byte getOpcode() {
            return opcode;
        }

        public int getProtocolVersion() {
            return protocolVersion;
        }

        public String getUsername() {
            return username;
        }

        public String getSha256() {
            return sha256;
        }

        public byte[] getPngBytes() {
            return pngBytes;
        }
    }
}
