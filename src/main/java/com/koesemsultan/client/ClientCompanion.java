package com.koesemsultan.client;

import com.google.gson.JsonObject;
import com.koesemsultan.KoesemMod;
import com.koesemsultan.ai.Ai;
import com.koesemsultan.ai.AudioUtil;
import com.koesemsultan.ai.Persona;
import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.entity.ModEntities;
import com.koesemsultan.voice.ClientVoiceHandler;
import com.koesemsultan.voice.KoesemVoicePlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.audiochannel.ClientStaticAudioChannel;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * CLIENT-MODUS: Kösem Sultan existiert nur bei dir.
 * - Funktioniert auf jedem Server mit Simple Voice Chat (der Server braucht die Mod nicht).
 * - Nur du siehst sie.
 * - Sie hört dich und die Leute in deiner Voice-Chat-Gruppe.
 * - Ihre Stimme wird in dein Mikrofon gemischt, so hören die anderen sie über dich.
 */
public final class ClientCompanion implements ClientVoiceHandler {
    public static final ClientCompanion INSTANCE = new ClientCompanion();

    private static final int CLIENT_ENTITY_ID = -19021589;
    private static final UUID LOCAL_CHANNEL_ID = UUID.fromString("6b6f6573-656d-2d73-756c-74616e2d6c6f");
    private static final int SAMPLE_RATE = 48000;
    private static final int FRAME = 960;
    private static final long SILENCE_MS = 700;
    private static final int MIN_SAMPLES = SAMPLE_RATE / 2;
    private static final int MAX_SAMPLES = SAMPLE_RATE * 15;

    private static final String[] NAMES = {"kösem", "kosem", "koesem", "kösen", "sultan", "valide"};
    private static final String[] WAIT_WORDS = {"warte", "bleib", "bleibe", "stehen bleiben", "bekle", "dur ", "dur.", "otur"};
    private static final String[] FOLLOW_WORDS = {"folge", "folg mir", "komm mit", "komm her", "gel ", "gel.", "takip", "benimle gel"};

    private volatile boolean active;
    private volatile boolean waiting;
    private volatile UUID ownUuid;
    private volatile VoicechatClientApi lastApi;
    private volatile ClientStaticAudioChannel localChannel;
    private KoesemEntity entity; // nur Haupt-Thread

    private final List<JsonObject> history = new ArrayList<>();
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private final ConcurrentLinkedQueue<short[]> outFrames = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Buf> buffers = new ConcurrentHashMap<>();

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> daemon(r, "Koesem-ClientBrain"));
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "Koesem-ClientSpeech"));

    private ClientCompanion() {
        timer.scheduleAtFixedRate(this::flushSilent, 100, 100, TimeUnit.MILLISECONDS);
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    // ================================================================ Befehle

    public void start() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!Ai.canThink()) {
            say(Component.translatable("koesem_sultan.msg.no_key").withStyle(ChatFormatting.RED));
            return;
        }
        ownUuid = mc.player.getUUID();
        active = true;
        waiting = false;
        KoesemVoicePlugin.CLIENT = this;
        despawn();
        spawn();
        say(Component.literal("Kösem Sultan begleitet dich (Client-Modus – nur du siehst sie, deine Gruppe hört sie).")
                .withStyle(ChatFormatting.GOLD));
    }

    public void stop() {
        active = false;
        KoesemVoicePlugin.CLIENT = null;
        outFrames.clear();
        buffers.clear();
        despawn();
        say(Component.literal("Kösem Sultan hat sich zurückgezogen.").withStyle(ChatFormatting.GOLD));
    }

    public void toggleWait() {
        setWaiting(!waiting);
        say(Component.translatable(waiting ? "koesem_sultan.msg.waiting" : "koesem_sultan.msg.following")
                .withStyle(ChatFormatting.GOLD));
    }

    /** Text an sie, nur lokal (nicht im Server-Chat). */
    public void talk(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null) {
            say(Component.literal("Rufe sie zuerst mit /kosem rufen.").withStyle(ChatFormatting.RED));
            return;
        }
        say(Component.literal("<" + mc.player.getGameProfile().getName() + " → Kösem> " + text).withStyle(ChatFormatting.GRAY));
        UUID me = mc.player.getUUID();
        worker.submit(() -> handleText(me, text, true, false));
    }

    public void onDisconnect() {
        active = false;
        KoesemVoicePlugin.CLIENT = null;
        outFrames.clear();
        buffers.clear();
        entity = null;
        localChannel = null;
        synchronized (history) {
            history.clear();
        }
    }

    /** Jeden Client-Tick: sorgt dafür, dass sie in deiner aktuellen Welt existiert. */
    public void tick() {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            entity = null;
            return;
        }
        if (entity == null || entity.isRemoved() || entity.level() != mc.level) spawn();
    }

    // ================================================================ Entity (nur bei dir sichtbar)

    private void spawn() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) return;
        KoesemEntity e = ModEntities.KOESEM_SULTAN.create(level);
        if (e == null) return;
        e.setId(CLIENT_ENTITY_ID);
        double yaw = Math.toRadians(p.getYRot());
        double bx = p.getX() + Math.sin(yaw) * 2.0;
        double bz = p.getZ() - Math.cos(yaw) * 2.0;
        e.moveTo(bx, p.getY(), bz, p.getYRot(), 0f);
        e.setClientOwner(p.getUUID(), p.getGameProfile().getName());
        e.setWaiting(waiting);
        e.clientTicker = () -> follow(e);
        level.addEntity(e);
        entity = e;
    }

    private void despawn() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.removeEntity(CLIENT_ENTITY_ID, Entity.RemovalReason.DISCARDED);
        entity = null;
    }

    private void setWaiting(boolean w) {
        waiting = w;
        Minecraft.getInstance().execute(() -> {
            if (entity != null) entity.setWaiting(w);
        });
    }

    /** Läuft im Tick der Entity: gemächlich hinter dir her. */
    private void follow(KoesemEntity e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || e.level() != p.level()) return;

        double dx = p.getX() - e.getX();
        double dz = p.getZ() - e.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);

        if (dist > 28 || Math.abs(p.getY() - e.getY()) > 10) {
            double yaw = Math.toRadians(p.getYRot());
            e.setPos(p.getX() + Math.sin(yaw) * 2.0, p.getY(), p.getZ() - Math.cos(yaw) * 2.0);
            return;
        }

        double speed = 0;
        if (!e.isWaiting() && !e.isSpeaking() && dist > 3.0) speed = Math.min(0.12 + (dist - 3.0) * 0.03, 0.34);

        double nx = e.getX(), nz = e.getZ();
        if (speed > 0 && dist > 0.001) {
            nx += dx / dist * speed;
            nz += dz / dist * speed;
        }
        e.setPos(nx, groundY(e.level(), nx, nz, e.getY()), nz);

        if (dist > 0.001) {
            float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90f;
            e.setYRot(yaw);
            e.setYHeadRot(yaw);
            e.yBodyRot = Mth.approachDegrees(e.yBodyRot, yaw, 12f);
        }
    }

    private static double groundY(Level level, double x, double z, double fromY) {
        int start = Mth.floor(fromY) + 2;
        for (int y = start; y > start - 10; y--) {
            BlockPos pos = BlockPos.containing(x, y - 1, z);
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                double top = pos.getY() + shape.max(Direction.Axis.Y);
                if (top <= fromY + 1.1) return top;
            }
        }
        return fromY;
    }

    // ================================================================ Voice Chat (Mikrofon-Thread)

    private static final class Buf {
        short[] data = new short[SAMPLE_RATE * 2];
        int size;
        long last;
        boolean group;

        void append(short[] s) {
            if (size + s.length > data.length) data = Arrays.copyOf(data, Math.max(data.length * 2, size + s.length));
            System.arraycopy(s, 0, data, size, s.length);
            size += s.length;
        }

        short[] take() {
            short[] out = Arrays.copyOf(data, size);
            size = 0;
            return out;
        }
    }

    @Override
    public void onOwnMicrophone(VoicechatClientApi api, short[] pcm) {
        lastApi = api;
        UUID me = ownUuid;
        if (!active || me == null) return;
        collect(me, false, pcm);
    }

    @Override
    public void onOtherPlayer(VoicechatClientApi api, UUID speaker, boolean group, short[] pcm) {
        lastApi = api;
        if (!active || speaker == null || speaker.equals(ownUuid)) return;
        collect(speaker, group || api.getGroup() != null, pcm);
    }

    /** Echo-Schutz: solange sie spricht (+1,5 s) wird nichts aufgenommen. */
    private volatile long quietUntil;
    private volatile String lastReply = "";

    private void collect(UUID who, boolean group, short[] pcm) {
        if (System.currentTimeMillis() < quietUntil || !outFrames.isEmpty()) {
            Buf old = buffers.get(who);
            if (old != null) synchronized (old) { old.size = 0; }
            return;
        }
        Buf b = buffers.computeIfAbsent(who, k -> new Buf());
        synchronized (b) {
            b.group = group;
            if (pcm == null || pcm.length == 0) {
                finish(who, b);
                return;
            }
            b.append(pcm);
            b.last = System.currentTimeMillis();
            if (b.size >= MAX_SAMPLES) finish(who, b);
        }
    }

    private void flushSilent() {
        long now = System.currentTimeMillis();
        buffers.forEach((id, b) -> {
            synchronized (b) {
                if (b.size > 0 && now - b.last > SILENCE_MS) finish(id, b);
            }
        });
    }

    private void finish(UUID who, Buf b) {
        if (b.size == 0) return;
        boolean group = b.group;
        short[] pcm = b.take();
        if (pcm.length < MIN_SAMPLES || rms(pcm) < 250) return;
        worker.submit(() -> {
            try {
                String text = Ai.transcribe(AudioUtil.toWav(pcm, SAMPLE_RATE));
                if (isNoise(text) || com.koesemsultan.ai.KoesemBrain.isEcho(text, lastReply)) return;
                handleText(who, text, false, group);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem (Client) konnte nicht zuhören: {}", e.getMessage());
            }
        });
    }

    @Override
    public void onMerge(MergeClientSoundEvent event) {
        short[] frame = outFrames.poll();
        if (frame == null) return;
        quietUntil = System.currentTimeMillis() + 1500;
        // An die anderen: in dein Mikrofon gemischt
        event.mergeAudio(frame);
        // Für dich selbst: lokal abspielen
        try {
            ClientStaticAudioChannel ch = localChannel;
            if (ch == null) {
                ch = event.getVoicechat().createStaticAudioChannel(LOCAL_CHANNEL_ID);
                localChannel = ch;
            }
            ch.play(frame);
        } catch (Exception e) {
            KoesemMod.LOG.warn("Kösem (Client) konnte nicht lokal abspielen: {}", e.getMessage());
        }
    }

    // ================================================================ Denken + Antworten (Hintergrund-Thread)

    private void handleText(UUID who, String text, boolean direct, boolean group) {
        if (!busy.compareAndSet(false, true)) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            KoesemConfig cfg = KoesemConfig.get();
            String lower = " " + text.toLowerCase(Locale.ROOT) + " ";
            boolean isOwner = who.equals(ownUuid);
            boolean named = containsAny(lower, NAMES);

            if (!direct) {
                if (isOwner && cfg.ownerMustSayName && !named) return;
                if (!isOwner && group && cfg.groupMembersMustSayName && !named) return;
                if (!isOwner && !group && cfg.othersMustSayName && !named) return;
            }

            String action = "";
            if (isOwner) {
                if (containsAny(lower, WAIT_WORDS)) {
                    setWaiting(true);
                    action = " [Du bleibst daraufhin an Ort und Stelle stehen.]";
                } else if (containsAny(lower, FOLLOW_WORDS)) {
                    setWaiting(false);
                    action = " [Du folgst ihm daraufhin wieder.]";
                }
            }

            String ownerName = mc.player != null ? mc.player.getGameProfile().getName() : "Paşa";
            String name = nameOf(who);
            String role = isOwner ? " (dein Pascha)" : group ? " (aus der Sprachgruppe deines Paschas " + ownerName + ")" : " (ein Fremder)";
            String situation = mc.submit(this::situation).get();
            String userLine = "[Lage: " + situation + "]" + action + "\n" + name + role + ": " + text;

            List<JsonObject> messages = new ArrayList<>();
            messages.add(msg("system", Persona.systemPrompt(ownerName, com.koesemsultan.ai.Ai.premiumActive())));
            synchronized (history) {
                messages.addAll(history);
            }
            messages.add(msg("user", userLine));
            String reply = Ai.chat(messages);
            if (reply.isBlank()) return;

            synchronized (history) {
                history.add(msg("user", userLine));
                history.add(msg("assistant", reply));
                int max = Math.max(2, cfg.effectiveMemory());
                while (history.size() > max) history.remove(0);
            }

            short[] voice = null;
            try {
                voice = Ai.speak(reply);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem (Client) konnte nicht sprechen, antworte nur im Chat: {}", e.getMessage());
            }
            int ticks = voice == null ? 40 : (int) (voice.length / (double) SAMPLE_RATE * 20) + 10;
            lastReply = reply;
            if (voice != null) quietUntil = System.currentTimeMillis() + (long) (voice.length / 48.0) + 1500;

            mc.execute(() -> {
                say(Component.literal("[Kösem Sultan] ").withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(reply).withStyle(ChatFormatting.WHITE)));
                if (entity != null) entity.startSpeaking(ticks, null);
            });
            if (voice != null) enqueue(voice);
        } catch (Exception e) {
            KoesemMod.LOG.warn("Kösem (Client) konnte nicht antworten: {}", e.getMessage());
        } finally {
            busy.set(false);
        }
    }

    private void enqueue(short[] pcm) {
        for (int i = 0; i < pcm.length; i += FRAME) {
            short[] frame = new short[FRAME];
            System.arraycopy(pcm, i, frame, 0, Math.min(FRAME, pcm.length - i));
            outFrames.add(frame);
        }
    }

    /** Läuft auf dem Haupt-Thread. */
    private String situation() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) return "unbekannt";
        long time = level.getDayTime() % 24000;
        String daytime = time < 1000 ? "Morgendämmerung" : time < 6000 ? "Vormittag" : time < 12000 ? "Nachmittag"
                : time < 13500 ? "Abenddämmerung" : "Nacht";
        String weather = level.isThundering() ? "Gewitter" : level.isRaining() ? "Regen" : "klar";
        String biome = level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("unbekannt");
        String dim = level.dimension().location().getPath();
        String group = "";
        VoicechatClientApi api = lastApi;
        if (api != null) {
            Group g = api.getGroup();
            if (g != null) group = ", ihr seid in der Sprachgruppe \"" + g.getName() + "\"";
        }
        return daytime + ", Wetter " + weather + ", Ort " + biome + " (" + dim + "), "
                + p.getGameProfile().getName() + " hat " + Math.round(p.getHealth()) + "/20 Leben" + group
                + ", Server-Modus: nur dein Pascha sieht dich, die anderen hören dich über seine Stimme";
    }

    private String nameOf(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(id);
            if (info != null) return info.getProfile().getName();
        }
        return "Ein Unbekannter";
    }

    private static void say(Component c) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.gui.getChat().addMessage(c);
        });
    }

    private static boolean isNoise(String text) {
        if (text == null) return true;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.length() < 2) return true;
        return t.contains("untertitel") || t.contains("altyazı") || t.contains("abone ol")
                || t.equals("danke.") || t.equals("teşekkürler.") || t.contains("amara.org");
    }

    private static boolean containsAny(String text, String[] words) {
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    private static double rms(short[] pcm) {
        double sum = 0;
        for (short s : pcm) sum += (double) s * s;
        return Math.sqrt(sum / pcm.length);
    }

    private static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }
}
