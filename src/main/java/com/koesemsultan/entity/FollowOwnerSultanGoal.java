package com.koesemsultan.entity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Folgt dem Besitzer in ruhigem Tempo; ist er zu weit weg, kommt sie nach (Teleport). */
public class FollowOwnerSultanGoal extends Goal {
    private final KoesemEntity koesem;
    private final double speed;
    private final float startDistance;
    private final float teleportDistance;
    private ServerPlayer owner;
    private int recalcTimer;

    public FollowOwnerSultanGoal(KoesemEntity koesem, double speed, float startDistance, float teleportDistance) {
        this.koesem = koesem;
        this.speed = speed;
        this.startDistance = startDistance;
        this.teleportDistance = teleportDistance;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (koesem.isWaiting() || koesem.isSpeaking()) return false;
        ServerPlayer o = koesem.getOwner();
        if (o == null || o.isSpectator() || o.level() != koesem.level()) return false;
        if (koesem.distanceToSqr(o) < startDistance * startDistance) return false;
        this.owner = o;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return owner != null && owner.isAlive() && !koesem.isWaiting() && !koesem.isSpeaking()
                && owner.level() == koesem.level()
                && koesem.distanceToSqr(owner) > 2.5 * 2.5;
    }

    @Override
    public void start() {
        recalcTimer = 0;
    }

    @Override
    public void stop() {
        owner = null;
        koesem.getNavigation().stop();
    }

    @Override
    public void tick() {
        koesem.getLookControl().setLookAt(owner, 10f, koesem.getMaxHeadXRot());
        if (--recalcTimer > 0) return;
        recalcTimer = adjustedTickDelay(10);

        if (koesem.distanceToSqr(owner) > teleportDistance * teleportDistance && owner.onGround()) {
            koesem.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            koesem.getNavigation().stop();
        } else {
            koesem.getNavigation().moveTo(owner, speed);
        }
    }
}
