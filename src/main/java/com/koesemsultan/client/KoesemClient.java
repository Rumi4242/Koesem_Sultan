package com.koesemsultan.client;

import com.koesemsultan.entity.ModEntities;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class KoesemClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.KOESEM_SULTAN, KoesemRenderer::new);

        // Client-Modus: /kosem rufen | weg | warten | sag <Text>
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                ClientCommandManager.literal("kosem")
                        .then(ClientCommandManager.literal("rufen").executes(ctx -> {
                            ClientCompanion.INSTANCE.start();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("weg").executes(ctx -> {
                            ClientCompanion.INSTANCE.stop();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("warten").executes(ctx -> {
                            ClientCompanion.INSTANCE.toggleWait();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("premium")
                                .executes(ctx -> premium(ctx.getSource(), null))
                                .then(ClientCommandManager.literal("an").executes(ctx -> premium(ctx.getSource(), true)))
                                .then(ClientCommandManager.literal("aus").executes(ctx -> premium(ctx.getSource(), false))))
                        .then(ClientCommandManager.literal("sag")
                                .then(ClientCommandManager.argument("text", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            ClientCompanion.INSTANCE.talk(StringArgumentType.getString(ctx, "text"));
                                            return 1;
                                        })))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> ClientCompanion.INSTANCE.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ClientCompanion.INSTANCE.onDisconnect());
    }

    private static int premium(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource src, Boolean on) {
        if (on != null) {
            com.koesemsultan.config.KoesemConfig.get().premium = on;
            com.koesemsultan.config.KoesemConfig.save();
        }
        src.sendFeedback(net.minecraft.network.chat.Component.literal("Kösem: " + com.koesemsultan.ai.Ai.status())
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        return 1;
    }
}
