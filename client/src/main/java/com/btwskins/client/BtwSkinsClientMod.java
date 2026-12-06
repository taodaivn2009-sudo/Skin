package com.btwskins.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Client entrypoint for BTW SkinsRestorer.
 */
public class BtwSkinsClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientSkinManager.getInstance().initialize();
        System.out.println("[BtwSkinsClient] Initialized BTW SkinsRestorer Client for Minecraft 1.6.4 (BTW CE 3.1.1).");
    }
}
