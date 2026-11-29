package com.koesemsultan.entity;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Alle geladenen Kösem-Sultan-Entities – auch aus dem Voice-Chat-Thread lesbar. */
public final class KoesemRegistry {
    private static final Map<UUID, KoesemEntity> ACTIVE = new ConcurrentHashMap<>();

    private KoesemRegistry() {}

    static void track(KoesemEntity e) {
        ACTIVE.putIfAbsent(e.getUUID(), e);
    }

    static void untrack(KoesemEntity e) {
        ACTIVE.remove(e.getUUID());
    }

    public static Collection<KoesemEntity> all() {
        return ACTIVE.values();
    }

    public static List<KoesemEntity> ownedBy(UUID owner) {
        List<KoesemEntity> list = new ArrayList<>();
        for (KoesemEntity k : ACTIVE.values()) {
            if (owner.equals(k.getOwnerUuid())) list.add(k);
        }
        return list;
    }

    /** Nächste Kösem in Hörweite (gleiche Dimension). */
    @Nullable
    public static KoesemEntity nearest(String dimension, double x, double y, double z, double range) {
        KoesemEntity best = null;
        double bestDist = range * range;
        for (KoesemEntity k : ACTIVE.values()) {
            if (!k.isAlive() || !dimension.equals(k.dimension)) continue;
            double dx = k.cx - x, dy = k.cy - y, dz = k.cz - z;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestDist) {
                bestDist = d;
                best = k;
            }
        }
        return best;
    }
}
