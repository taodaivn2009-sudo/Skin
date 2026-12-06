package com.btwskins.server.mixin;

import com.btwskins.common.SkinProtocol;
import com.btwskins.server.ServerSkinManager;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.NetServerHandler;
import net.minecraft.src.Packet250CustomPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts incoming Packet250CustomPayload frames on channel "BtwSkin".
 */
@Mixin(NetServerHandler.class)
public class NetServerHandlerMixin {

    @Shadow
    public EntityPlayerMP playerEntity;

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void btwSkins$onHandleCustomPayload(Packet250CustomPayload packet, CallbackInfo ci) {
        if (packet != null && SkinProtocol.CHANNEL.equals(packet.channel)) {
            ServerSkinManager.getInstance().handleClientPacket(this.playerEntity, packet.data);
            ci.cancel();
        }
    }
}
