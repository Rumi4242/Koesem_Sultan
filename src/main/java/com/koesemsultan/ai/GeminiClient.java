package com.koesemsultan.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.koesemsultan.KoesemMod;
import com.koesemsultan.config.KoesemConfig;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/** Kostenlose Google-Gemini-API (Schlüssel aus aistudio.google.com). */
public final class GeminiClient {
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private GeminiClient() {}

    /** Sprache -> Text. */
    public static String transcribe(byte[] wav) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        JsonObject audio = new JsonObject();
        JsonObject inline = new JsonObject();
        inline.addProperty("mimeType", "audio/wav");
        inline.addProperty("data", Base64.getEncoder().encodeToString(wav));
        audio.add("inlineData", inline);

        JsonArray parts = new JsonArray();
        parts.add(text("Schreibe wörtlich auf, was in dieser Aufnahme gesagt wird (Deutsch oder Türkisch). "
                + "Gib NUR den gesagten Text aus, ohne Anführungszeichen oder Kommentar. "
                + "Wenn niemand spricht oder nur Rauschen zu hören ist, gib nichts aus."));
        parts.add(audio);

        JsonObject content = new JsonObject();
        content.addProperty("role", "user");
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);

        JsonObject body = new JsonObject();
        body.add("contents", contents);
        body.add("generationConfig", genConfig(0.0, 200));
        return extractText(postChat(body)).trim();
    }

    /** Gesprächsverlauf (OpenAI-Format) -> Antwort. */
    public static String chat(List<JsonObject> messages) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        JsonObject body = new JsonObject();
        JsonArray contents = new JsonArray();
        StringBuilder system = new StringBuilder();
        for (JsonObject m : messages) {
            String role = m.get("role").getAsString();
            String txt = m.get("content").getAsString();
            if (role.equals("system")) {
                system.append(txt).append('\n');
                continue;
            }
            JsonObject c = new JsonObject();
            c.addProperty("role", role.equals("assistant") ? "model" : "user");
            JsonArray p = new JsonArray();
            p.add(text(txt));
            c.add("parts", p);
            contents.add(c);
        }
        if (system.length() > 0) {
            JsonObject sys = new JsonObject();
            JsonArray p = new JsonArray();
            p.add(text(system.toString()));
            sys.add("parts", p);
            body.add("systemInstruction", sys);
        }
        body.add("contents", contents);
        body.add("generationConfig", genConfig(0.9, Math.max(cfg.maxReplyTokens, 200)));
        return extractText(postChat(body)).trim();
    }

    /** Text -> Stimme als 48 kHz Mono PCM. Probiert erst das Haupt-, dann das Ersatzmodell. */
    public static short[] speak(String text) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        try {
            return speakWith(cfg.geminiTtsModel, text);
        } catch (IOException e) {
            if (cfg.geminiTtsFallbackModel == null || cfg.geminiTtsFallbackModel.isBlank()) throw e;
            KoesemMod.LOG.warn("TTS mit {} fehlgeschlagen ({}), versuche {}", cfg.geminiTtsModel, e.getMessage(), cfg.geminiTtsFallbackModel);
            return speakWith(cfg.geminiTtsFallbackModel, text);
        }
    }

    private static short[] speakWith(String model, String text) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        JsonArray parts = new JsonArray();
        // Neuere TTS-Modelle (3.8+) lesen ALLES wörtlich vor – dort keine Regieanweisung mitschicken
        boolean verbatim = model.contains("3.8") || model.contains("-4") || cfg.geminiVoiceDirection == null
                || cfg.geminiVoiceDirection.isBlank();
        parts.add(text(verbatim ? text : cfg.geminiVoiceDirection + "\n\n" + text));
        JsonObject content = new JsonObject();
        content.addProperty("role", "user");
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);

        JsonObject prebuilt = new JsonObject();
        prebuilt.addProperty("voiceName", cfg.geminiVoice);
        JsonObject voiceConfig = new JsonObject();
        voiceConfig.add("prebuiltVoiceConfig", prebuilt);
        JsonObject speechConfig = new JsonObject();
        speechConfig.add("voiceConfig", voiceConfig);

        JsonObject gen = new JsonObject();
        JsonArray modalities = new JsonArray();
        modalities.add("AUDIO");
        gen.add("responseModalities", modalities);
        gen.add("speechConfig", speechConfig);

        JsonObject body = new JsonObject();
        body.add("contents", contents);
        body.add("generationConfig", gen);

        JsonObject res = post(model, body, 60);
        String b64 = null;
        String mime = "";
        for (JsonElement partEl : firstParts(res)) {
            JsonObject part = partEl.getAsJsonObject();
            if (part.has("inlineData")) {
                JsonObject inline = part.getAsJsonObject("inlineData");
                b64 = inline.get("data").getAsString();
                mime = inline.has("mimeType") ? inline.get("mimeType").getAsString() : "";
                break;
            }
        }
        if (b64 == null) throw new IOException("Gemini hat keine Audiodaten geliefert");
        byte[] bytes = Base64.getDecoder().decode(b64);
        if (mime.contains("wav") && bytes.length > 44) {
            byte[] raw = new byte[bytes.length - 44];
            System.arraycopy(bytes, 44, raw, 0, raw.length);
            bytes = raw;
        }
        int rate = 24000;
        int idx = mime.indexOf("rate=");
        if (idx >= 0) {
            try { rate = Integer.parseInt(mime.substring(idx + 5).replaceAll("[^0-9].*$", "")); } catch (NumberFormatException ignored) {}
        }
        return AudioUtil.resampleTo48k(AudioUtil.bytesToShorts(bytes), rate);
    }

    // ------------------------------------------------------------------

    private static JsonObject genConfig(double temperature, int maxTokens) {
        JsonObject gen = new JsonObject();
        gen.addProperty("temperature", temperature);
        gen.addProperty("maxOutputTokens", maxTokens);
        if (KoesemConfig.get().geminiDisableThinking) {
            JsonObject thinking = new JsonObject();
            thinking.addProperty("thinkingBudget", 0);
            gen.add("thinkingConfig", thinking);
        }
        return gen;
    }

    private static JsonObject text(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("text", t);
        return o;
    }

    private static JsonArray firstParts(JsonObject res) throws IOException {
        JsonArray candidates = res.getAsJsonArray("candidates");
        if (candidates == null || candidates.isEmpty()) throw new IOException("Gemini: keine Antwort " + shorten(res.toString()));
        JsonObject content = candidates.get(0).getAsJsonObject().getAsJsonObject("content");
        if (content == null || !content.has("parts")) return new JsonArray();
        return content.getAsJsonArray("parts");
    }

    private static String extractText(JsonObject res) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (JsonElement p : firstParts(res)) {
            JsonObject part = p.getAsJsonObject();
            if (part.has("thought") && part.get("thought").getAsBoolean()) continue;
            if (part.has("text")) sb.append(part.get("text").getAsString());
        }
        return sb.toString();
    }

    /** Fragt das Chat-Modell; ist es überlastet oder weg, automatisch das Ersatzmodell. */
    private static JsonObject postChat(JsonObject body) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        try {
            return post(cfg.geminiChatModel, body, 30);
        } catch (IOException e) {
            String fallback = cfg.geminiChatFallbackModel;
            if (fallback == null || fallback.isBlank() || fallback.equals(cfg.geminiChatModel)) throw e;
            String msg = String.valueOf(e.getMessage());
            boolean busy = e instanceof java.net.http.HttpTimeoutException || msg.contains("timed out")
                    || msg.contains("Fehler 503") || msg.contains("Fehler 500")
                    || msg.contains("Fehler 429") || msg.contains("Fehler 404");
            if (!busy) throw e;
            KoesemMod.LOG.warn("Gemini {} nicht verfügbar ({}), versuche {}", cfg.geminiChatModel, shorten(msg), fallback);
            return post(fallback, body, 30);
        }
    }

    private static JsonObject post(String model, JsonObject body, int timeoutSeconds) throws IOException, InterruptedException {
        String key = KoesemConfig.get().geminiApiKey.trim();
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + URLEncoder.encode(model, StandardCharsets.UTF_8) + ":generateContent"))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("x-goog-api-key", key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() / 100 != 2) {
            throw new IOException("Gemini-Fehler " + res.statusCode() + " (" + model + "): " + shorten(res.body()));
        }
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    private static String shorten(String s) {
        return s.length() > 400 ? s.substring(0, 400) : s;
    }
}
