package com.koesemsultan;

import com.koesemsultan.ai.ChatListener;
import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.ModEntities;
import com.koesemsultan.item.ModItems;
import com.koesemsultan.voice.SpeechCollector;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class KoesemMod implements ModInitializer {
    public static final String MOD_ID = "koesem_sultan";
    public static final Logger LOG = LoggerFactory.getLogger("KoesemSultan");
    public static volatile MinecraftServer SERVER;

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        KoesemConfig.load();
        ModItems.init();
        ModEntities.init();
        KoesemCommands.init();
        ChatListener.init();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> SERVER = server);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            SpeechCollector.clear();
            SERVER = null;
        });

        if (!KoesemConfig.get().hasKey()) {
            LOG.warn("Kein KI-Schlüssel in config/koesem_sultan.json eingetragen (kostenlos: geminiApiKey von aistudio.google.com/apikey) – Kösem Sultan kann noch nicht sprechen.");
        }
    }
}
