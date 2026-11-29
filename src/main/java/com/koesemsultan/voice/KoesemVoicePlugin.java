package com.koesemsultan.voice;

import com.koesemsultan.KoesemMod;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;
import java.util.UUID;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import net.minecraft.server.level.ServerPlayer;

/** Simple-Voice-Chat-Plugin: hört Mikrofon-Pakete ab und gibt Kösems Stimme wieder. */
public class KoesemVoicePlugin implements VoicechatPlugin {
    public static volatile VoicechatServerApi API;
    /** Nur auf dem Client gesetzt (Client-Modus). */
    public static volatile ClientVoiceHandler CLIENT;

    @Override
    public String getPluginId() {
        return KoesemMod.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> {
            API = event.getVoicechat();
            KoesemMod.LOG.info("Kösem Sultan ist mit Simple Voice Chat verbunden.");
        });
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);

        // ---- Client-Modus (läuft nur, wenn auf dem Client ein Handler gesetzt ist) ----
        registration.registerEvent(ClientSoundEvent.class, event -> {
            ClientVoiceHandler h = CLIENT;
            if (h != null) h.onOwnMicrophone(event.getVoicechat(), event.getRawAudio());
        });
        registration.registerEvent(ClientReceiveSoundEvent.class, event -> {
            ClientVoiceHandler h = CLIENT;
            if (h == null) return;
            UUID speaker = event.getId();
            boolean group = event instanceof ClientReceiveSoundEvent.StaticSound;
            if (event instanceof ClientReceiveSoundEvent.EntitySound es) speaker = es.getEntityId();
            h.onOtherPlayer(event.getVoicechat(), speaker, group, event.getRawAudio());
        });
        registration.registerEvent(MergeClientSoundEvent.class, event -> {
            ClientVoiceHandler h = CLIENT;
            if (h != null) h.onMerge(event);
        });
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        VoicechatServerApi api = API;
        if (sender == null || api == null) return;
        if (!(sender.getPlayer().getPlayer() instanceof ServerPlayer player)) return;

        // Nur sammeln, wenn eine Kösem in Hörweite ist oder in der Gruppe "mithört"
        com.koesemsultan.entity.KoesemEntity k = VoiceUtil.findListeningKoesem(api, player);
        if (k == null || !k.isListening()) return; // spricht gerade -> Echo ignorieren

        SpeechCollector.onPacket(api, player.getUUID(), event.getPacket().getOpusEncodedData());
    }
}
