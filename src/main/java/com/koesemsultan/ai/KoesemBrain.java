package com.koesemsultan.ai;

import com.google.gson.JsonObject;
import com.koesemsultan.KoesemMod;
import com.koesemsultan.config.KoesemConfig;
import com.koesemsultan.entity.KoesemEntity;
import com.koesemsultan.voice.KoesemSpeaker;
import com.koesemsultan.voice.KoesemVoicePlugin;
import com.koesemsultan.voice.VoiceUtil;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Hören -> Verstehen -> Antworten -> Sprechen. Alles Netzwerk läuft im Hintergrund. */
public final class KoesemBrain {
    private static final ExecutorService WORKER = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Koesem-Brain");
        t.setDaemon(true);
        return t;
    });

    private static final String[] NAMES = {"kösem", "kosem", "koesem", "kösen", "sultan", "valide"};
    private static final String[] WAIT_WORDS = {"warte", "bleib", "bleibe", "stehen bleiben", "bekle", "dur ", "dur.", "otur"};
    private static final String[] FOLLOW_WORDS = {"folge", "folg mir", "komm mit", "komm her", "gel ", "gel.", "takip", "benimle gel"};

    private KoesemBrain() {}

    // ------------------------------------------------------------------ Eingänge

    /** Aus dem Voice Chat (anderer Thread). */
    public static void onSpeech(UUID speakerId, short[] pcm48k) {
        MinecraftServer server = KoesemMod.SERVER;
        VoicechatServerApi api = KoesemVoicePlugin.API;
        if (server == null || api == null || !KoesemConfig.get().hasKey()) return;

        WORKER.submit(() -> {
            try {
                ServerPlayer speaker = server.submit(() -> server.getPlayerList().getPlayer(speakerId)).get();
                if (speaker == null) return;
                KoesemEntity koesem = VoiceUtil.findListeningKoesem(api, speaker);
                if (koesem == null || koesem.busy.get()) return;

                String text = Ai.transcribe(AudioUtil.toWav(pcm48k, 48000));
                if (isNoise(text) || isEcho(text, koesem.lastReply)) return;
                handle(server, koesem, speaker, text, false);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem konnte nicht zuhören: {}", e.getMessage());
            }
        });
    }

    /** Aus dem Text-Chat. */
    public static void onChat(KoesemEntity koesem, ServerPlayer speaker, String text) {
        MinecraftServer server = speaker.getServer();
        if (server == null || !KoesemConfig.get().hasKey()) return;
        WORKER.submit(() -> {
            try {
                handle(server, koesem, speaker, text, true);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem konnte nicht antworten: {}", e.getMessage());
            }
        });
    }

    /** Rechtsklick auf sie. */
    public static void greet(KoesemEntity koesem, ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        if (!KoesemConfig.get().hasKey()) {
            player.sendSystemMessage(Component.translatable("koesem_sultan.msg.no_key").withStyle(ChatFormatting.RED));
            return;
        }
        WORKER.submit(() -> {
            try {
                handle(server, koesem, player,
                        "*" + player.getGameProfile().getName() + " tritt an dich heran und verneigt sich (Rechtsklick).*", true);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem konnte nicht grüßen: {}", e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ Ablauf

    private static void handle(MinecraftServer server, KoesemEntity koesem, ServerPlayer speaker,
                               String text, boolean directlyAddressed) throws Exception {
        if (!koesem.busy.compareAndSet(false, true)) return;
        try {
            // 1) Auf dem Server-Thread: prüfen, ob sie gemeint ist, Befehle ausführen, Lage erfassen
            String userLine = server.submit(() -> prepare(koesem, speaker, text, directlyAddressed)).get();
            if (userLine == null) return;

            // 2) KI-Antwort
            List<JsonObject> messages = new ArrayList<>();
            messages.add(msg("system", Persona.systemPrompt(koesem.getOwnerName(), Ai.premiumActive())));
            synchronized (koesem.history) {
                messages.addAll(koesem.history);
            }
            messages.add(msg("user", userLine));
            String reply = Ai.chat(messages);
            if (reply.isBlank()) return;

            synchronized (koesem.history) {
                koesem.history.add(msg("user", userLine));
                koesem.history.add(msg("assistant", reply));
                int max = Math.max(2, KoesemConfig.get().effectiveMemory());
                while (koesem.history.size() > max) koesem.history.remove(0);
            }

            // 3) Stimme erzeugen (wenn das nicht klappt, z. B. Tageslimit erreicht: nur Chat)
            short[] voice = null;
            try {
                voice = Ai.speak(reply);
            } catch (Exception e) {
                KoesemMod.LOG.warn("Kösem konnte nicht sprechen, antworte nur im Chat: {}", e.getMessage());
            }
            int ticks = voice == null ? 40 : (int) (voice.length / 48000.0 * 20) + 10;
            koesem.lastReply = reply;
            // Echo-Schutz: während sie spricht + 1,5 s danach nicht zuhören
            koesem.quietUntil = System.currentTimeMillis() + (voice == null ? 0 : (long) (voice.length / 48.0)) + 1500;
            boolean voiced = voice != null;

            // 4) Sprechen + im Chat anzeigen
            server.execute(() -> {
                if (!koesem.isAlive()) return;
                koesem.startSpeaking(ticks, speaker);
                if (KoesemConfig.get().showRepliesInChat || !voiced) showInChat(server, koesem, reply);
            });
            if (voiced) KoesemSpeaker.speak(koesem, server, voice);
        } finally {
            koesem.busy.set(false);
        }
    }

    /** Läuft auf dem Server-Thread. Gibt null zurück, wenn sie nicht antworten soll. */
    private static String prepare(KoesemEntity koesem, ServerPlayer speaker, String text, boolean direct) {
        if (!koesem.isAlive()) return null;
        String lower = " " + text.toLowerCase(Locale.ROOT) + " ";
        boolean isOwner = koesem.isOwner(speaker);
        boolean named = containsAny(lower, NAMES);
        KoesemConfig cfg = KoesemConfig.get();

        if (!direct) {
            boolean inGroup = !isOwner && inOwnersGroup(koesem, speaker);
            if (isOwner && cfg.ownerMustSayName && !named) return null;
            if (inGroup && cfg.groupMembersMustSayName && !named) return null;
            if (!isOwner && !inGroup && cfg.othersMustSayName && !named) return null;
        }

        String action = "";
        if (isOwner) {
            if (containsAny(lower, WAIT_WORDS)) {
                koesem.setWaiting(true);
                action = " [Du bleibst daraufhin an Ort und Stelle stehen.]";
            } else if (containsAny(lower, FOLLOW_WORDS)) {
                koesem.setWaiting(false);
                action = " [Du folgst ihm daraufhin wieder.]";
            }
        }

        String who = speaker.getGameProfile().getName() + (isOwner ? " (dein Pascha)"
                : inOwnersGroup(koesem, speaker) ? " (aus der Sprachgruppe deines Paschas " + koesem.getOwnerName() + ")" : " (ein Fremder)");
        return "[Lage: " + situation(koesem, speaker) + "]" + action + "\n" + who + ": " + text;
    }

    private static String situation(KoesemEntity koesem, ServerPlayer speaker) {
        ServerLevel level = (ServerLevel) koesem.level();
        long time = level.getDayTime() % 24000;
        String daytime = time < 1000 ? "Morgendämmerung" : time < 6000 ? "Vormittag" : time < 12000 ? "Nachmittag"
                : time < 13500 ? "Abenddämmerung" : "Nacht";
        String weather = level.isThundering() ? "Gewitter" : level.isRaining() ? "Regen" : "klar";
        BlockPos pos = koesem.blockPosition();
        String biome = level.getBiome(pos).unwrapKey().map(k -> k.location().getPath()).orElse("unbekannt");
        String dim = level.dimension().location().getPath();
        int hp = Math.round(speaker.getHealth());
        String group = "";
        VoicechatServerApi api = KoesemVoicePlugin.API;
        if (api != null) {
            Group g = VoiceUtil.groupOf(api, koesem);
            if (g != null) group = ", ihr seid in der Sprachgruppe \"" + g.getName() + "\"";
        }
        return daytime + ", Wetter " + weather + ", Ort " + biome + " (" + dim + "), "
                + speaker.getGameProfile().getName() + " hat " + hp + "/20 Leben" + group;
    }

    private static void showInChat(MinecraftServer server, KoesemEntity koesem, String reply) {
        Component line = Component.literal("[Kösem Sultan] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(reply).withStyle(ChatFormatting.WHITE));
        VoicechatServerApi api = KoesemVoicePlugin.API;
        Group group = api == null ? null : VoiceUtil.groupOf(api, koesem);
        double range = KoesemConfig.get().hearingRange + 8;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean inGroup = group != null && VoiceUtil.sameGroup(group, VoiceUtil.groupOf(api, p.getUUID()));
            boolean near = p.level() == koesem.level() && p.distanceToSqr(koesem) <= range * range;
            if (inGroup || near) p.sendSystemMessage(line);
        }
    }

    // ------------------------------------------------------------------ Helfer

    /** Klingt das Gehörte wie ihre eigene letzte Antwort (Echo über Lautsprecher)? */
    public static boolean isEcho(String heard, String lastReply) {
        if (heard == null || lastReply == null || lastReply.isBlank()) return false;
        java.util.Set<String> a = words(heard), b = words(lastReply);
        if (a.isEmpty()) return false;
        int common = 0;
        for (String w : a) if (b.contains(w)) common++;
        return common >= 3 && common >= a.size() * 0.5;
    }

    private static java.util.Set<String> words(String s) {
        java.util.Set<String> set = new java.util.HashSet<>();
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if (w.length() > 2) set.add(w);
        return set;
    }

    /** Ist der Sprecher in derselben Voice-Chat-Gruppe wie Kösems Besitzer? */
    private static boolean inOwnersGroup(KoesemEntity koesem, ServerPlayer speaker) {
        VoicechatServerApi api = KoesemVoicePlugin.API;
        if (api == null) return false;
        Group g = VoiceUtil.groupOf(api, koesem);
        return g != null && VoiceUtil.sameGroup(g, VoiceUtil.groupOf(api, speaker.getUUID()));
    }

    private static boolean isNoise(String text) {
        if (text == null) return true;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.length() < 2) return true;
        // Typische "Halluzinationen" der Spracherkennung bei Rauschen
        return t.contains("untertitel") || t.contains("altyazı") || t.contains("abone ol")
                || t.equals("danke.") || t.equals("teşekkürler.") || t.contains("amara.org");
    }

    private static boolean containsAny(String text, String[] words) {
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    private static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }
}
