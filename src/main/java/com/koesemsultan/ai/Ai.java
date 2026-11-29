package com.koesemsultan.ai;

import com.google.gson.JsonObject;
import com.koesemsultan.KoesemMod;
import com.koesemsultan.config.KoesemConfig;

import java.io.IOException;
import java.util.List;

/**
 * Wählt automatisch den Anbieter:
 *  - PREMIUM an + OpenAI-Key -> OpenAI mit den besten Modellen für alles (kostenpflichtig)
 *  - Groq-Key gesetzt   -> Groq für Hören + Denken (kostenlos, sehr schnell)
 *  - Gemini-Key gesetzt -> Gemini für alles, was noch fehlt, und für die Stimme (kostenlos)
 *  - OpenAI-Key gesetzt -> OpenAI (kostenpflichtig)
 * Fällt Premium aus (z. B. kein Guthaben), geht es automatisch gratis weiter.
 */
public final class Ai {
    private Ai() {}

    private static boolean set(String key) {
        return key != null && !key.isBlank() && !key.startsWith("HIER_");
    }

    public static boolean hasGroq() { return set(KoesemConfig.get().groqApiKey); }
    public static boolean hasGemini() { return set(KoesemConfig.get().geminiApiKey); }
    public static boolean hasOpenAi() { return set(KoesemConfig.get().openaiApiKey); }

    /** Premium eingeschaltet UND OpenAI-Schlüssel vorhanden. */
    public static boolean premiumActive() { return KoesemConfig.get().premium && hasOpenAi(); }

    private static boolean freeAvailable() { return hasGroq() || hasGemini(); }

    private static boolean fallback(Exception e) {
        boolean ok = KoesemConfig.get().premiumFallbackToFree && freeAvailable();
        KoesemMod.LOG.warn("Premium fehlgeschlagen{}: {}", ok ? ", nutze Gratis-Modus" : "", e.getMessage());
        return ok;
    }

    /** Kann sie hören und antworten? */
    public static boolean canThink() { return hasGroq() || hasGemini() || hasOpenAi(); }

    /** Kann sie sprechen? (Ohne Stimme antwortet sie nur im Chat.) */
    public static boolean canSpeak() { return hasGemini() || hasOpenAi(); }

    public static String transcribe(byte[] wav) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        if (premiumActive()) {
            try {
                return OpenAiClient.transcribe(OpenAiClient.openai(), cfg.premiumSpeechToTextModel, wav);
            } catch (IOException e) {
                if (!fallback(e)) throw e;
            }
        }
        return freeTranscribe(wav);
    }

    private static String freeTranscribe(byte[] wav) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        if (hasGroq()) return OpenAiClient.transcribe(OpenAiClient.groq(), cfg.groqSttModel, wav);
        if (hasGemini()) return GeminiClient.transcribe(wav);
        return OpenAiClient.transcribe(OpenAiClient.openai(), cfg.speechToTextModel, wav);
    }

    public static String chat(List<JsonObject> messages) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        if (premiumActive()) {
            try {
                return OpenAiClient.chat(OpenAiClient.openai(), cfg.premiumChatModel, messages);
            } catch (IOException e) {
                if (!fallback(e)) throw e;
            }
        }
        if (hasGroq()) return OpenAiClient.chat(OpenAiClient.groq(), cfg.groqChatModel, messages);
        if (hasGemini()) return GeminiClient.chat(messages);
        return OpenAiClient.chat(OpenAiClient.openai(), cfg.chatModel, messages);
    }

    /** Gibt null zurück, wenn keine Stimme verfügbar ist. */
    public static short[] speak(String text) throws IOException, InterruptedException {
        if (premiumActive()) {
            try {
                return OpenAiClient.speak(KoesemConfig.get().premiumTextToSpeechModel, text);
            } catch (IOException e) {
                if (!(KoesemConfig.get().premiumFallbackToFree && hasGemini())) throw e;
                KoesemMod.LOG.warn("Premium-Stimme fehlgeschlagen, nutze Gemini: {}", e.getMessage());
            }
        }
        if (hasGemini()) return GeminiClient.speak(text);
        if (hasOpenAi()) return OpenAiClient.speak(text);
        return null;
    }

    /** Kurzer Status für /koesem premium. */
    public static String status() {
        KoesemConfig cfg = KoesemConfig.get();
        if (premiumActive()) return "Premium AN (" + cfg.premiumChatModel + ", Gedächtnis " + cfg.effectiveMemory() + ")";
        if (cfg.premium) return "Premium eingeschaltet, aber kein openaiApiKey in config/koesem_sultan.json – läuft gratis";
        return "Gratis-Modus" + (hasGroq() ? " (Groq)" : hasGemini() ? " (Gemini)" : " (kein Schlüssel!)");
    }
}
