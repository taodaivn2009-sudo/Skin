package com.btwskins.client.mixin;

import com.btwskins.client.ClientSkinManager;
import com.btwskins.common.SkinPacketCodec;
import com.btwskins.common.SkinProtocol;
import net.minecraft.src.NetClientHandler;
import net.minecraft.src.Packet;
import net.minecraft.src.Packet1Login;
import net.minecraft.src.Packet250CustomPayload;
import net.minecraft.src.Packet255KickDisconnect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;

/**
 * Handles opt-in HELLO handshake on login, receives BtwSkin packets from server,
 * and schedules cache/VRAM cleanup on disconnect.
 */
@Mixin(NetClientHandler.class)
public abstract class NetClientHandlerMixin {

    @Shadow
    public abstract void addToSendQueue(Packet packet);

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void btwSkins$onHandleLogin(Packet1Login packet, CallbackInfo ci) {
        ClientSkinManager.getInstance().scheduleClearAll();
        try {
            byte[] helloPayload = SkinPacketCodec.encodeHello(SkinProtocol.PROTOCOL_VERSION);
            this.addToSendQueue(new Packet250CustomPayload(SkinProtocol.CHANNEL, helloPayload));
        } catch (IOException e) {
            System.err.println("[BtwSkinsClient] Failed to send HELLO handshake: " + e.getMessage());
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void btwSkins$onHandleCustomPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        if (packet != null && SkinProtocol.CHANNEL.equals(packet.channel)) {
            ClientSkinManager.getInstance().handleServerPacket(packet.data);
            ci.cancel();
        }
    }

    @Inject(method = "disconnect", at = @At("HEAD"))
    private void btwSkins$onDisconnect(CallbackInfo ci) {
        ClientSkinManager.getInstance().scheduleClearAll();
    }

    @Inject(method = "quitWithPacket", at = @At("HEAD"))
    private void btwSkins$onQuitWithPacket(Packet packet, CallbackInfo ci) {
        ClientSkinManager.getInstance().scheduleClearAll();
    }

    @Inject(method = "handleKickDisconnect", at = @At("HEAD"))
    private void btwSkins$onKickDisconnect(Packet255KickDisconnect packet, CallbackInfo ci) {
        ClientSkinManager.getInstance().scheduleClearAll();
    }
}
