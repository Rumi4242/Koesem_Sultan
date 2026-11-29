package com.koesemsultan.entity;

import com.google.gson.JsonObject;
import com.koesemsultan.ai.KoesemBrain;
import com.koesemsultan.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class KoesemEntity extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> WAITING =
            SynchedEntityData.defineId(KoesemEntity.class, EntityDataSerializers.BOOLEAN);
    /** Wird an alle Spieler übertragen, damit die Sprech-Animation läuft. */
    private static final EntityDataAccessor<Boolean> SPEAKING =
            SynchedEntityData.defineId(KoesemEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable private UUID ownerUuid;
    @Nullable private String ownerName;
    private int speakingTicks;

    /** Gesprächsverlauf (nur Server). Zugriff synchronisiert über die Liste selbst. */
    public final List<JsonObject> history = new ArrayList<>();
    /** Verhindert, dass sie mehrere Antworten gleichzeitig vorbereitet. */
    public final AtomicBoolean busy = new AtomicBoolean(false);

    // Position-Cache für den Voice-Chat-Thread
    public volatile double cx, cy, cz;
    public volatile String dimension = "";

    public KoesemEntity(EntityType<? extends KoesemEntity> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SULTAN_STAB));
        this.setDropChance(EquipmentSlot.MAINHAND, 0f);
        this.setCustomName(Component.literal("Kösem Sultan").withStyle(ChatFormatting.GOLD));
        this.setCustomNameVisible(true);
        this.setPersistenceRequired();
        this.getNavigation().setCanFloat(true);
        if (this.getNavigation() instanceof GroundPathNavigation nav) nav.setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)   // gemächlich, sie geht am Stab
                .add(Attributes.FOLLOW_RANGE, 40.0)
                .add(Attributes.ARMOR, 4.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WAITING, false);
        builder.define(SPEAKING, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new FollowOwnerSultanGoal(this, 1.0, 5.0f, 28.0f));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 10.0f));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    // ---------------- Besitzer ----------------

    public void setOwner(Player player) {
        this.ownerUuid = player.getUUID();
        this.ownerName = player.getGameProfile().getName();
    }

    @Nullable public UUID getOwnerUuid() { return ownerUuid; }

    public String getOwnerName() { return ownerName == null ? "Paşa" : ownerName; }

    @Nullable
    public ServerPlayer getOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getServer().getPlayerList().getPlayer(ownerUuid);
    }

    public boolean isOwner(Player p) {
        return ownerUuid != null && ownerUuid.equals(p.getUUID());
    }

    // ---------------- Zustand ----------------

    public boolean isWaiting() { return this.entityData.get(WAITING); }

    public void setWaiting(boolean waiting) {
        this.entityData.set(WAITING, waiting);
        if (waiting) this.getNavigation().stop();
    }

    /** Funktioniert auf Server und Client (synchronisiert). */
    public boolean isSpeaking() { return this.entityData.get(SPEAKING); }

    /** Echo-Schutz: bis zu diesem Zeitpunkt (ms) hört sie nicht zu, weil sie selbst gerade spricht. */
    public volatile long quietUntil;

    public boolean isListening() {
        return System.currentTimeMillis() >= quietUntil;
    }

    /** Ihre letzte Antwort – damit sie nicht auf ihr eigenes Echo antwortet. */
    public volatile String lastReply = "";

    /** Bleibt stehen und schaut den Sprecher an, solange sie redet. */
    public void startSpeaking(int ticks, @Nullable Player lookAt) {
        this.speakingTicks = ticks;
        this.entityData.set(SPEAKING, ticks > 0);
        this.getNavigation().stop();
        if (lookAt != null) this.getLookControl().setLookAt(lookAt, 30f, 30f);
    }

    /**
     * Nur im Client-Modus gesetzt (Kösem existiert nur bei dir, nicht auf dem Server):
     * bewegt sie jeden Tick hinter dir her.
     */
    @Nullable public transient Runnable clientTicker;

    /** Nur Client-Modus: wer ihr Pascha ist. */
    public void setClientOwner(UUID uuid, String name) {
        this.ownerUuid = uuid;
        this.ownerName = name;
    }

    @Override
    public void tick() {
        Runnable ticker = this.clientTicker;
        if (ticker != null) ticker.run();
        super.tick();
        if (!level().isClientSide) {
            cx = getX();
            cy = getY();
            cz = getZ();
            dimension = level().dimension().location().toString();
            KoesemRegistry.track(this);
        }
        if (speakingTicks > 0 && (!level().isClientSide || ticker != null)) {
            speakingTicks--;
            if (speakingTicks == 0) this.entityData.set(SPEAKING, false);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!level().isClientSide) KoesemRegistry.untrack(this);
    }

    // ---------------- Interaktion ----------------

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (ownerUuid == null) setOwner(player);

        if (isOwner(player) && player.isShiftKeyDown()) {
            setWaiting(!isWaiting());
            player.displayClientMessage(Component.translatable(
                    isWaiting() ? "koesem_sultan.msg.waiting" : "koesem_sultan.msg.following")
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.SUCCESS;
        }

        if (player instanceof ServerPlayer sp) KoesemBrain.greet(this, sp);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Der eigene Pascha kann sie nicht verletzen
        if (source.getEntity() != null && ownerUuid != null && ownerUuid.equals(source.getEntity().getUUID())) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // ---------------- Speichern ----------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        if (ownerName != null) tag.putString("OwnerName", ownerName);
        tag.putBoolean("Waiting", isWaiting());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        if (tag.contains("OwnerName")) ownerName = tag.getString("OwnerName");
        setWaiting(tag.getBoolean("Waiting"));
    }
}
