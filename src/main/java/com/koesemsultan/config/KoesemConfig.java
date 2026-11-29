package com.koesemsultan.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.koesemsultan.KoesemMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Wird als config/koesem_sultan.json gespeichert (auf dem Server). */
public class KoesemConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static KoesemConfig INSTANCE = new KoesemConfig();

    // ---- KOSTENLOS: Google Gemini (aistudio.google.com/apikey) – reicht alleine für alles ----
    public String geminiApiKey = "HIER_DEINEN_GEMINI_KEY_EINTRAGEN";
    public String geminiChatModel = "gemini-3.6-flash";
    /** Wird benutzt, wenn das Hauptmodell überlastet oder nicht verfügbar ist (Fehler 429/500/503/404). */
    public String geminiChatFallbackModel = "gemini-3.5-flash-lite";
    public String geminiTtsModel = "gemini-3.1-flash-tts-preview";
    public String geminiTtsFallbackModel = "gemini-3.8-flash-tts";
    /** Gacrux = reife, ältere Frauenstimme. Andere: Kore, Sulafat, Vindemiatrix … */
    public String geminiVoice = "Gacrux";
    public String geminiVoiceDirection = "Sprich den folgenden Text als ältere, würdevolle osmanische Königinmutter: "
            + "tiefe, ruhige Stimme voller Autorität, langsam und bedacht, manchmal streng, manchmal warm. "
            + "Lies nur den Text nach dem Doppelpunkt vor:";
    public boolean geminiDisableThinking = true;

    // ---- OPTIONAL KOSTENLOS: Groq (console.groq.com/keys) – schneller und mehr Gespräche pro Tag ----
    public String groqApiKey = "";
    public String groqChatModel = "openai/gpt-oss-120b";
    public String groqSttModel = "whisper-large-v3-turbo";

    // ---- KOSTENPFLICHTIG (optional): OpenAI ----
    public String openaiApiKey = "";
    public String apiBase = "https://api.openai.com/v1";
    public String chatModel = "gpt-4.1-mini";
    public String speechToTextModel = "gpt-4o-mini-transcribe";
    public String textToSpeechModel = "gpt-4o-mini-tts";
    public String voice = "sage";
    public String voiceStyle = "Ältere, würdevolle Frau um die sechzig, tiefe und ruhige Stimme mit Autorität, "
            + "spricht langsam und bedacht wie eine mächtige Königinmutter, manchmal leicht streng, manchmal warm. "
            + "Bei Türkisch: gepflegtes, etwas altertümliches Istanbuler Türkisch.";

    // ---- PREMIUM (kostenpflichtig, optional): beste Qualität über OpenAI ----
    /** true = Premium an. Braucht openaiApiKey. Kostet pro Gespräch ein paar Cent-Bruchteile. */
    public boolean premium = false;
    public String premiumChatModel = "gpt-4.1";
    public String premiumSpeechToTextModel = "gpt-4o-transcribe";
    public String premiumTextToSpeechModel = "gpt-4o-mini-tts";
    /** Premium: sie merkt sich viel mehr vom Gespräch. */
    public int premiumMemoryMessages = 60;
    /** Premium: Wenn OpenAI ausfällt (kein Guthaben usw.), automatisch auf Gratis zurückfallen. */
    public boolean premiumFallbackToFree = true;

    // ---- Verhalten ----
    /** Wie weit sie Leute ohne Gruppe hören kann (Blöcke). */
    public double hearingRange = 20.0;
    /** Fremde Spieler müssen sie mit Namen ansprechen (Kösem / Sultan / Valide). */
    public boolean othersMustSayName = true;
    /** Leute in derselben Voice-Chat-Gruppe wie ihr Besitzer müssen ihren Namen sagen (false = sie hört allen zu). */
    public boolean groupMembersMustSayName = false;
    /** Auch der Besitzer muss ihren Namen sagen (sonst antwortet sie auf alles, was er sagt). */
    public boolean ownerMustSayName = false;
    /** Antworten zusätzlich im Chat anzeigen. */
    public boolean showRepliesInChat = true;
    /** Wie viele Nachrichten sie sich im Gespräch merkt. */
    public int memoryMessages = 14;
    /** Maximale Antwortlänge (Tokens). */
    public int maxReplyTokens = 1500;

    /** Wie viele Nachrichten sie sich gerade merkt (Premium = mehr). */
    public int effectiveMemory() {
        return com.koesemsultan.ai.Ai.premiumActive() ? Math.max(memoryMessages, premiumMemoryMessages) : memoryMessages;
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(INSTANCE), StandardCharsets.UTF_8);
        } catch (IOException e) {
            KoesemMod.LOG.error("Konnte Konfiguration nicht speichern", e);
        }
    }

    public static KoesemConfig get() {
        return INSTANCE;
    }

    public boolean hasKey() {
        return com.koesemsultan.ai.Ai.canThink();
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("koesem_sultan.json");
    }

    /** Bringt alte Configs auf den aktuellen Stand – u. a. zurück zur Stimme der Valide Sultan. */
    private static void migrate(KoesemConfig c) {
        KoesemConfig d = new KoesemConfig();
        if (c.geminiChatModel == null || c.geminiChatModel.isBlank() || "gemini-3.8-flash".equals(c.geminiChatModel)) {
            c.geminiChatModel = d.geminiChatModel;
        }
        if (c.geminiChatFallbackModel == null) c.geminiChatFallbackModel = d.geminiChatFallbackModel;
        // Version 1.2.0 hatte eine junge Stimme – wieder auf Kösem Sultan (ältere Königinmutter) setzen
        boolean youngGemini = "Leda".equals(c.geminiVoice)
                || (c.geminiVoiceDirection != null && c.geminiVoiceDirection.contains("junge"));
        if (youngGemini) {
            c.geminiVoice = d.geminiVoice;
            c.geminiVoiceDirection = d.geminiVoiceDirection;
        }
        boolean youngOpenAi = "coral".equals(c.voice)
                || (c.voiceStyle != null && c.voiceStyle.startsWith("Junge"));
        if (youngOpenAi) {
            c.voice = d.voice;
            c.voiceStyle = d.voiceStyle;
        }
    }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                KoesemConfig loaded = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), KoesemConfig.class);
                if (loaded != null) {
                    // Alte Version: Platzhalter für OpenAI entfernen
                    if (loaded.openaiApiKey != null && loaded.openaiApiKey.startsWith("HIER_")) loaded.openaiApiKey = "";
                    if (loaded.geminiApiKey == null) loaded.geminiApiKey = INSTANCE.geminiApiKey;
                    migrate(loaded);
                    INSTANCE = loaded;
                }
            }
            Files.writeString(p, GSON.toJson(INSTANCE), StandardCharsets.UTF_8); // ergänzt neue Felder
        } catch (IOException | RuntimeException e) {
            KoesemMod.LOG.error("Konnte Konfiguration nicht laden", e);
        }
    }
}
