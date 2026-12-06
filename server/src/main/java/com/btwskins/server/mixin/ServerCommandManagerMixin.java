package com.btwskins.server.mixin;

import com.btwskins.server.CommandSkin;
import net.minecraft.src.CommandHandler;
import net.minecraft.src.ServerCommandManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Registers /skin when the Minecraft 1.6.4 ServerCommandManager initializes.
 */
@Mixin(ServerCommandManager.class)
public class ServerCommandManagerMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void btwSkins$onRegisterCommands(CallbackInfo ci) {
        ((CommandHandler) (Object) this).registerCommand(new CommandSkin());
    }
}
