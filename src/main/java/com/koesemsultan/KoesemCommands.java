package com.koesemsultan;

import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.entity.KoesemRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Set;

/** /koesem rufen  – holt sie zu dir (auch aus anderen Dimensionen)
 *  /koesem warten – sie bleibt stehen / folgt wieder
 *  /koesem reload – Konfiguration neu laden (nur OP)
 *  /koesem premium [an|aus] – Premium-Modus anzeigen / umschalten (nur OP) */
public final class KoesemCommands {
    private KoesemCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> dispatcher.register(
                Commands.literal("koesem")
                        .then(Commands.literal("rufen").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            List<KoesemEntity> mine = KoesemRegistry.ownedBy(p.getUUID());
                            if (mine.isEmpty()) {
                                p.sendSystemMessage(Component.translatable("koesem_sultan.msg.not_found").withStyle(ChatFormatting.RED));
                                return 0;
                            }
                            for (KoesemEntity k : mine) {
                                k.setWaiting(false);
                                k.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), Set.of(), p.getYRot() + 180f, 0f);
                            }
                            p.sendSystemMessage(Component.translatable("koesem_sultan.msg.called").withStyle(ChatFormatting.GOLD));
                            return 1;
                        }))
                        .then(Commands.literal("warten").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            for (KoesemEntity k : KoesemRegistry.ownedBy(p.getUUID())) {
                                k.setWaiting(!k.isWaiting());
                                p.displayClientMessage(Component.translatable(
                                        k.isWaiting() ? "koesem_sultan.msg.waiting" : "koesem_sultan.msg.following")
                                        .withStyle(ChatFormatting.GOLD), true);
                            }
                            return 1;
                        }))
                        .then(Commands.literal("premium")
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() -> Component.literal("Kösem: " + com.koesemsultan.ai.Ai.status()).withStyle(ChatFormatting.GOLD), false);
                                    return 1;
                                })
                                .then(Commands.literal("an").requires(s -> s.hasPermission(2)).executes(ctx -> setPremium(ctx.getSource(), true)))
                                .then(Commands.literal("aus").requires(s -> s.hasPermission(2)).executes(ctx -> setPremium(ctx.getSource(), false))))
                        .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(ctx -> {
                            KoesemConfig.load();
                            ctx.getSource().sendSuccess(() -> Component.literal("Kösem-Sultan-Konfiguration neu geladen."), true);
                            return 1;
                        }))));
    }

    private static int setPremium(net.minecraft.commands.CommandSourceStack src, boolean on) {
        KoesemConfig.get().premium = on;
        KoesemConfig.save();
        src.sendSuccess(() -> Component.literal("Kösem: " + com.koesemsultan.ai.Ai.status()).withStyle(ChatFormatting.GOLD), true);
        return 1;
    }
}
