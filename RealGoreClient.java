package dev.realgore;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public class RealGoreClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        GoreConfig.load();
        ClientTickEvents.END_CLIENT_TICK.register(GoreManager::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("realgore", "gore_overlay"), ScreenGore::render);
    }
}
