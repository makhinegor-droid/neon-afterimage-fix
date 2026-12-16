package dev.neonafterimage.client;

import net.fabricmc.api.ClientModInitializer;

public final class NeonAfterimageClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AfterimageStore.clear();
    }
}
