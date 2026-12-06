package com.btwskins.server;

import net.fabricmc.api.DedicatedServerModInitializer;

/**
 * Dedicated server entrypoint for BTW SkinsRestorer.
 */
public class BtwSkinsServerMod implements DedicatedServerModInitializer {

    @Override
    public void onInitializeServer() {
        ServerSkinManager.getInstance().initialize();
        System.out.println("[BtwSkinsServer] Initialized BTW SkinsRestorer Server for Minecraft 1.6.4 (BTW CE 3.1.1).");
    }
}
