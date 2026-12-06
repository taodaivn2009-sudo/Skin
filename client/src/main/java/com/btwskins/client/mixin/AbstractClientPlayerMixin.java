package com.btwskins.client.mixin;

import com.btwskins.client.ClientSkinManager;
import com.btwskins.client.CustomSkinTexture;
import net.minecraft.src.AbstractClientPlayer;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.ResourceLocation;
import net.minecraft.src.ThreadDownloadImageData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Integrates custom server-provided skins directly into AbstractClientPlayer's
 * ResourceLocation and ThreadDownloadImageData hooks without modifying RenderPlayer
 * or ModelBiped, preserving BTW CE 3.1.1 armor/animations and enabling automatic
 * compatibility with minimaps and player-head HUD mods.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {

    @Inject(method = "getLocationSkin()Lnet/minecraft/src/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    private void btwSkins$getLocationSkin(CallbackInfoReturnable<ResourceLocation> cir) {
        String username = ((EntityPlayer) (Object) this).username;
        ResourceLocation override = ClientSkinManager.getInstance().resolveSkinLocation(username);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }

    @Inject(method = "getTextureSkin()Lnet/minecraft/src/ThreadDownloadImageData;", at = @At("HEAD"), cancellable = true)
    private void btwSkins$getTextureSkin(CallbackInfoReturnable<ThreadDownloadImageData> cir) {
        String username = ((EntityPlayer) (Object) this).username;
        CustomSkinTexture override = ClientSkinManager.getInstance().resolveSkinTexture(username);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }

    @Inject(
            method = "getDownloadImageSkin(Lnet/minecraft/src/ResourceLocation;Ljava/lang/String;)Lnet/minecraft/src/ThreadDownloadImageData;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void btwSkins$getDownloadImageSkin(
            ResourceLocation location,
            String username,
            CallbackInfoReturnable<ThreadDownloadImageData> cir
    ) {
        CustomSkinTexture override = ClientSkinManager.getInstance().resolveSkinTexture(username);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
