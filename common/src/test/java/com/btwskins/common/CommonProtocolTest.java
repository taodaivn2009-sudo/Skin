package com.btwskins.common;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class CommonProtocolTest {

    @Test
    void testHelloAndClearRoundTrip() throws Exception {
        byte[] hello = SkinPacketCodec.encodeHello(SkinProtocol.PROTOCOL_VERSION);
        SkinPacketCodec.DecodedPacket decodedHello = SkinPacketCodec.decode(hello, SkinProtocol.DEFAULT_MAX_PNG_BYTES);
        assertEquals(SkinProtocol.PACKET_HELLO, decodedHello.getOpcode());
        assertEquals(SkinProtocol.PROTOCOL_VERSION, decodedHello.getProtocolVersion());

        byte[] clear = SkinPacketCodec.encodeSkinClear("Steve");
        SkinPacketCodec.DecodedPacket decodedClear = SkinPacketCodec.decode(clear, SkinProtocol.DEFAULT_MAX_PNG_BYTES);
        assertEquals(SkinProtocol.PACKET_SKIN_CLEAR, decodedClear.getOpcode());
        assertEquals("Steve", decodedClear.getUsername());
    }

    @Test
    void testPngValidationAndSkinDataPacket() throws Exception {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 20; y < 32; y++) {
            for (int x = 44; x < 47; x++) {
                img.setRGB(x, y, 0xFF3388CC);
            }
        }
        // Leave x=54..55 transparent -> Alex 3px slim arm
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        byte[] pngBytes = out.toByteArray();

        PngValidator.ValidatedPng validated = PngValidator.validate(pngBytes, SkinProtocol.DEFAULT_MAX_PNG_BYTES);
        assertEquals(64, validated.getWidth());
        assertEquals(64, validated.getHeight());
        assertEquals(64, validated.getSha256().length());

        byte[] packet = SkinPacketCodec.encodeSkinData("AlexPlayer", validated.getSha256(), pngBytes);
        assertTrue(packet.length <= SkinProtocol.MAX_PACKET_BYTES);

        SkinPacketCodec.DecodedPacket decoded = SkinPacketCodec.decode(packet, SkinProtocol.DEFAULT_MAX_PNG_BYTES);
        assertEquals(SkinProtocol.PACKET_SKIN_DATA, decoded.getOpcode());
        assertEquals("AlexPlayer", decoded.getUsername());
        assertEquals(validated.getSha256(), decoded.getSha256());
        assertArrayEquals(pngBytes, decoded.getPngBytes());
    }

    @Test
    void testAlexArmExpansionToLegacy64x32() {
        BufferedImage alex = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        // Paint Alex 3px arm front (44..46, 20..31) and back (51..53, 20..31)
        for (int y = 20; y < 32; y++) {
            for (int x = 44; x < 47; x++) {
                alex.setRGB(x, y, 0xFFCC8844);
            }
            for (int x = 51; x < 54; x++) {
                alex.setRGB(x, y, 0xFFAA6622);
            }
        }
        // Paint jacket pixel over torso
        alex.setRGB(20, 36, 0xFF112233);

        assertTrue(SkinConverter.isSlimAlexArm(alex));

        BufferedImage legacy = SkinConverter.toLegacy64x32(alex);
        assertEquals(64, legacy.getWidth());
        assertEquals(32, legacy.getHeight());
        // Column 47 (expanded front) and 55 (expanded back) should be filled, never transparent
        assertEquals(0xFFCC8844, legacy.getRGB(47, 25));
        assertEquals(0xFFAA6622, legacy.getRGB(55, 25));
        // Jacket baked onto torso (20, 20)
        assertEquals(0xFF112233, legacy.getRGB(20, 20));
    }

    @Test
    void testInvalidPngDimensionsRejected() throws Exception {
        BufferedImage bad = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(bad, "png", out);
        assertThrows(IllegalArgumentException.class,
                () -> PngValidator.validate(out.toByteArray(), SkinProtocol.DEFAULT_MAX_PNG_BYTES));
    }
}
