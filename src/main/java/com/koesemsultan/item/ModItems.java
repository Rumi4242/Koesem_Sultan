package com.koesemsultan.item;

import com.koesemsultan.KoesemMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public final class ModItems {
    /** Ihr Gehstab – hält sie immer in der Hand. */
    public static final Item SULTAN_STAB = Registry.register(BuiltInRegistries.ITEM, KoesemMod.id("sultan_stab"),
            new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    /** Siegel: Rechtsklick ruft Kösem Sultan herbei. */
    public static final Item SULTAN_SIEGEL = Registry.register(BuiltInRegistries.ITEM, KoesemMod.id("sultan_siegel"),
            new SiegelItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    private ModItems() {}

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(SULTAN_SIEGEL);
            entries.accept(SULTAN_STAB);
        });
    }
}
