package com.koesemsultan.ai;

import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.entity.KoesemRegistry;
import com.koesemsultan.voice.KoesemVoicePlugin;
import com.koesemsultan.voice.VoiceUtil;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;

import java.util.Locale;

/** Man kann ihr auch im Chat schreiben, z. B. "Kösem, wo finde ich Diamanten?" */
public final class ChatListener {
    private ChatListener() {}

    public static void init() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            String text = message.signedContent();
            String lower = text.toLowerCase(Locale.ROOT);
            if (!(lower.contains("kösem") || lower.contains("koesem") || lower.contains("kosem")
                    || lower.contains("sultan") || lower.contains("valide"))) return;

            KoesemEntity koesem = KoesemVoicePlugin.API != null
                    ? VoiceUtil.findListeningKoesem(KoesemVoicePlugin.API, sender)
                    : KoesemRegistry.nearest(sender.level().dimension().location().toString(),
                        sender.getX(), sender.getY(), sender.getZ(), KoesemConfig.get().hearingRange);
            if (koesem != null) KoesemBrain.onChat(koesem, sender, text);
        });
    }
}
