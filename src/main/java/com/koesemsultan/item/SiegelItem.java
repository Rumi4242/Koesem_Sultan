package com.koesemsultan.item;

import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.entity.KoesemRegistry;
import com.koesemsultan.entity.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public class SiegelItem extends Item {
    public SiegelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            // Jeder Spieler hat genau eine Kösem Sultan – die alte verschwindet.
            List<KoesemEntity> old = KoesemRegistry.ownedBy(player.getUUID());
            old.forEach(KoesemEntity::discard);

            KoesemEntity koesem = ModEntities.KOESEM_SULTAN.create(serverLevel);
            if (koesem != null) {
                koesem.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot() + 180f, 0f);
                koesem.setOwner(player);
                serverLevel.addFreshEntity(koesem);
                player.sendSystemMessage(Component.translatable("koesem_sultan.msg.summoned").withStyle(ChatFormatting.GOLD));
            }
            player.getCooldowns().addCooldown(this, 40);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
