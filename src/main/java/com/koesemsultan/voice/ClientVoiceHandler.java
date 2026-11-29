package com.koesemsultan.voice;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;

import java.util.UUID;

/**
 * Brücke zum Client-Modus. Wird nur auf dem Client gesetzt (KoesemClient),
 * damit der Server nie Client-Klassen laden muss.
 */
public interface ClientVoiceHandler {
    /** Eigenes Mikrofon (nur während du sendest). Leeres Array = Ende. */
    void onOwnMicrophone(VoicechatClientApi api, short[] pcm);

    /** Stimme eines anderen Spielers, die bei dir ankommt. Leeres Array = Ende. */
    void onOtherPlayer(VoicechatClientApi api, UUID speaker, boolean group, short[] pcm);

    /** Alle 20 ms: hier wird Kösems Stimme in dein Mikrofon gemischt. */
    void onMerge(MergeClientSoundEvent event);
}
