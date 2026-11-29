package com.koesemsultan.voice;

import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.ServerLevel;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Spielt Kösems Stimme (48 kHz PCM) über Simple Voice Chat ab. */
public final class KoesemSpeaker {
    private KoesemSpeaker() {}

    public static void speak(KoesemEntity koesem, MinecraftServer server, short[] pcm48k) {
        VoicechatServerApi api = KoesemVoicePlugin.API;
        if (api == null || pcm48k.length == 0) return;
        ServerLevel level = api.fromServerLevel(koesem.level());

        Group group = VoiceUtil.groupOf(api, koesem);
        if (group != null) {
            // Ihr Besitzer ist in einer Gruppe -> sie spricht in die Gruppe, jeder dort hört sie
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                VoicechatConnection c = api.getConnectionOf(p.getUUID());
                if (c == null || !VoiceUtil.sameGroup(group, c.getGroup())) continue;
                StaticAudioChannel channel = api.createStaticAudioChannel(UUID.randomUUID(), level, c);
                if (channel != null) play(api, channel, pcm48k);
            }
        } else {
            // Keine Gruppe -> normale Umgebungsstimme an ihrer Position
            LocationalAudioChannel channel = api.createLocationalAudioChannel(
                    UUID.randomUUID(), level, api.createPosition(koesem.cx, koesem.cy + 1.6, koesem.cz));
            if (channel != null) {
                channel.setDistance((float) Math.max(16.0, KoesemConfig.get().hearingRange + 8.0));
                play(api, channel, pcm48k);
            }
        }
    }

    private static void play(VoicechatServerApi api, AudioChannel channel, short[] pcm) {
        OpusEncoder encoder = api.createEncoder();
        AudioPlayer player = api.createAudioPlayer(channel, encoder, pcm);
        player.setOnStopped(encoder::close);
        player.startPlaying();
    }
}
