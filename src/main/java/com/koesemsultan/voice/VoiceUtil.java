package com.koesemsultan.voice;

import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.entity.KoesemRegistry;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class VoiceUtil {
    private VoiceUtil() {}

    @Nullable
    public static Group groupOf(VoicechatServerApi api, @Nullable UUID player) {
        if (player == null) return null;
        VoicechatConnection c = api.getConnectionOf(player);
        return c == null ? null : c.getGroup();
    }

    /** Ihre Gruppe = die Voice-Chat-Gruppe ihres Besitzers. */
    @Nullable
    public static Group groupOf(VoicechatServerApi api, KoesemEntity koesem) {
        return groupOf(api, koesem.getOwnerUuid());
    }

    public static boolean sameGroup(@Nullable Group a, @Nullable Group b) {
        return a != null && b != null && a.getId().equals(b.getId());
    }

    /**
     * Welche Kösem hört diesen Spieler?
     * 1. Eine, deren Besitzer in derselben Voice-Chat-Gruppe ist (egal wie weit weg)
     * 2. Sonst die nächste in Hörweite
     */
    @Nullable
    public static KoesemEntity findListeningKoesem(VoicechatServerApi api, ServerPlayer player) {
        Group speakerGroup = groupOf(api, player.getUUID());
        if (speakerGroup != null) {
            for (KoesemEntity k : KoesemRegistry.all()) {
                if (k.isAlive() && sameGroup(speakerGroup, groupOf(api, k))) return k;
            }
        }
        String dim = player.level().dimension().location().toString();
        return KoesemRegistry.nearest(dim, player.getX(), player.getY(), player.getZ(),
                KoesemConfig.get().hearingRange);
    }
}
