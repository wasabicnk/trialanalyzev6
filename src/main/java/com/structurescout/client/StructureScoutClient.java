package com.structurescout.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StructureScoutClient implements ClientModInitializer {
    public static final String MOD_ID = "structurescout";
    public static final Logger LOG = LoggerFactory.getLogger("StructureScout");

    private static int cfgTimer;

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }

    @Override
    public void onInitializeClient() {
        ScoutConfig.load();

        KeyMapping.Category cat = KeyMapping.Category.register(id("main"));
        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.structurescout.toggle", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, cat));
        KeyMapping reset = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.structurescout.rescan", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++cfgTimer % 40 == 0) ScoutConfig.reloadIfChanged();
            if (ScoutCommand.pendingOpen) { ScoutCommand.pendingOpen = false; ConfigScreen.open(mc); }
            try {
                Scanner.tick(mc);
            } catch (Throwable t) {
                LOG.error("Scanner error, skipping this tick", t);
            }
            while (toggle.consumeClick()) { ScoutConfig.get().enabled = !ScoutConfig.get().enabled; ScoutConfig.save(); }
            while (reset.consumeClick()) Scanner.reset();
        });

        // "/scout ..." is handled on the client and never sent to the server
        ClientSendMessageEvents.ALLOW_COMMAND.register(ScoutCommand::allowSend);

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("hud"), HudRenderer::render);
    }
}
