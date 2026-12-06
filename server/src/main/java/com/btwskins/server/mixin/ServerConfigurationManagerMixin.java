package com.btwskins.server.mixin;

import com.btwskins.server.ServerSkinManager;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.ServerConfigurationManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks player login and logout to resolve skins and manage opt-in client tracking.
 */
@Mixin(ServerConfigurationManager.class)
public class ServerConfigurationManagerMixin {

    @Inject(method = "playerLoggedIn", at = @At("TAIL"))
    private void btwSkins$onPlayerLoggedIn(EntityPlayerMP player, CallbackInfo ci) {
        ServerSkinManager.getInstance().onPlayerJoin(player);
    }

    @Inject(method = "playerLoggedOut", at = @At("HEAD"))
    private void btwSkins$onPlayerLoggedOut(EntityPlayerMP player, CallbackInfo ci) {
        ServerSkinManager.getInstance().onPlayerQuit(player);
    }
}
