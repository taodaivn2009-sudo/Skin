package com.btwskins.client.mixin;

import com.btwskins.client.ClientSkinManager;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drains decoded skin textures onto the OpenGL render thread during runTick()
 * and releases all GL skin textures when unloading the world.
 */
@Mixin(Minecraft.class)
public class MinecraftMixin {

    @Inject(method = "runTick", at = @At("HEAD"))
    private void btwSkins$onRunTick(CallbackInfo ci) {
        ClientSkinManager.getInstance().onClientTick();
    }

    @Inject(method = "loadWorld(Lnet/minecraft/src/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void btwSkins$onLoadWorld(WorldClient world, String message, CallbackInfo ci) {
        if (world == null) {
            ClientSkinManager.getInstance().clearAllOnRenderThread();
        }
    }
}
