package com.btwskins.server.mixin;

import com.btwskins.server.ServerSkinManager;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gracefully shuts down worker threads and persists player skin data on server stop.
 */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void btwSkins$onStopServer(CallbackInfo ci) {
        ServerSkinManager.getInstance().shutdown();
    }
}
