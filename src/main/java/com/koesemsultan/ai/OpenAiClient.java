package com.koesemsultan.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.koesemsultan.config.KoesemConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/** OpenAI-kompatible APIs: Groq (kostenlos), OpenAI (kostenpflichtig) oder lokale Server wie Ollama. */
public final class OpenAiClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private OpenAiClient() {}

    /** Zugangsdaten für einen OpenAI-kompatiblen Anbieter. */
    public record Endpoint(String base, String key) {}

    public static Endpoint groq() {
        return new Endpoint("https://api.groq.com/openai/v1", KoesemConfig.get().groqApiKey.trim());
    }

    public static Endpoint openai() {
        KoesemConfig cfg = KoesemConfig.get();
        return new Endpoint(cfg.apiBase, cfg.openaiApiKey.trim());
    }

    /** Sprache -> Text (erkennt Deutsch und Türkisch automatisch). */
    public static String transcribe(Endpoint ep, String model, byte[] wav) throws IOException, InterruptedException {
        String boundary = "----KoesemBoundary" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, boundary, "model", model);
        field(body, boundary, "prompt", "Kösem Sultan, Valide Sultan, Sultanım, Paşam, Minecraft. Deutsch oder Türkisch.");
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\n"
                + "Content-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(wav);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder(URI.create(ep.base() + "/audio/transcriptions"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + ep.key())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        check(res.statusCode(), res.body());
        JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
        return json.has("text") ? json.get("text").getAsString().trim() : "";
    }

    /** Gesprächsverlauf -> Antwort von Kösem Sultan. */
    public static String chat(Endpoint ep, String model, List<JsonObject> messages) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("max_completion_tokens", cfg.maxReplyTokens);
        body.addProperty("temperature", 0.85);
        JsonArray arr = new JsonArray();
        messages.forEach(arr::add);
        body.add("messages", arr);

        HttpRequest req = HttpRequest.newBuilder(URI.create(ep.base() + "/chat/completions"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + ep.key())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        check(res.statusCode(), res.body());
        String content = JsonParser.parseString(res.body()).getAsJsonObject()
                .getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString().trim();
        // Manche Modelle (z. B. qwen) schreiben Gedanken in <think>…</think>
        return content.replaceAll("(?s)<think>.*?</think>", "").trim();
    }

    /** Text -> Stimme (nur OpenAI) als 48 kHz Mono PCM. */
    public static short[] speak(String text) throws IOException, InterruptedException {
        return speak(KoesemConfig.get().textToSpeechModel, text);
    }

    public static short[] speak(String model, String text) throws IOException, InterruptedException {
        KoesemConfig cfg = KoesemConfig.get();
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("voice", cfg.voice);
        body.addProperty("input", text);
        body.addProperty("instructions", cfg.voiceStyle);
        body.addProperty("response_format", "pcm"); // 24 kHz, 16 bit, mono, little endian

        HttpRequest req = HttpRequest.newBuilder(URI.create(cfg.apiBase + "/audio/speech"))
                .timeout(Duration.ofSeconds(40))
                .header("Authorization", "Bearer " + cfg.openaiApiKey.trim())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        check(res.statusCode(), new String(res.body(), StandardCharsets.UTF_8));
        return AudioUtil.upsample24to48(AudioUtil.bytesToShorts(res.body()));
    }

    private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void check(int status, String body) throws IOException {
        if (status / 100 != 2) {
            throw new IOException("API-Fehler " + status + ": " + (body.length() > 400 ? body.substring(0, 400) : body));
        }
    }
}
