package dev.vesper.client.voice;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.vesper.Vesper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * High-performance, asynchronous HTTP client communicating with the local
 * Vesper Voice Microservice (Faster-Whisper STT and Kokoro-82M TTS).
 */
public class VesperVoiceClient {
	private static final VesperVoiceClient INSTANCE = new VesperVoiceClient();
	private static final Gson GSON = new Gson();

	private static final Pattern MINECRAFT_FORMATTING_PATTERN = Pattern.compile("§[0-9a-fk-orA-FK-OR]");
	private static final Pattern ACTION_TAG_PATTERN = Pattern.compile("\\[Action:[^\\]]*\\]", Pattern.CASE_INSENSITIVE);
	private static final Pattern ASTERISK_EXPRESSION_PATTERN = Pattern.compile("\\*[^*]+\\*");
	private static final Pattern MARKDOWN_PATTERN = Pattern.compile("[#*`_~]");

	private final HttpClient httpClient;

	public static VesperVoiceClient getInstance() {
		return INSTANCE;
	}

	private VesperVoiceClient() {
		this.httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(4))
			.build();
	}

	/**
	 * Tests connectivity to the local voice service.
	 */
	public CompletableFuture<Boolean> checkHealth(String serviceUrl) {
		String target = (serviceUrl != null && !serviceUrl.isBlank()) ? serviceUrl.replaceAll("/+$", "") : "http://localhost:5050";
		HttpRequest request = HttpRequest.newBuilder()
			.uri(URI.create(target + "/health"))
			.timeout(Duration.ofSeconds(3))
			.GET()
			.build();

		return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> response.statusCode() == 200)
			.exceptionally(ex -> false);
	}

	/**
	 * Transcribes recorded 16kHz mono WAV audio to text using Faster-Whisper.
	 */
	public CompletableFuture<String> transcribeAudio(String serviceUrl, byte[] wavBytes) {
		String target = (serviceUrl != null && !serviceUrl.isBlank()) ? serviceUrl.replaceAll("/+$", "") : "http://localhost:5050";
		String boundary = "----VesperVoiceBoundary" + UUID.randomUUID().toString().replace("-", "");

		byte[] body = buildMultipartBody(boundary, "file", "audio.wav", "audio/wav", wavBytes);

		HttpRequest request = HttpRequest.newBuilder()
			.uri(URI.create(target + "/v1/audio/transcriptions"))
			.timeout(Duration.ofSeconds(15))
			.header("Content-Type", "multipart/form-data; boundary=" + boundary)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body))
			.build();

		return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> {
				if (response.statusCode() != 200) {
					throw new RuntimeException("Voice service STT failed with status " + response.statusCode() + ": " + response.body());
				}
				JsonObject json = GSON.fromJson(response.body(), JsonObject.class);
				if (json != null && json.has("text")) {
					return json.get("text").getAsString().trim();
				}
				return "";
			});
	}

	/**
	 * Synthesizes spoken English speech using Kokoro-82M ONNX TTS into 24kHz 16-bit WAV audio bytes.
	 */
	public CompletableFuture<byte[]> synthesizeSpeech(String serviceUrl, String text, String voice, double speed) {
		String target = (serviceUrl != null && !serviceUrl.isBlank()) ? serviceUrl.replaceAll("/+$", "") : "http://localhost:5050";
		JsonObject payload = new JsonObject();
		payload.addProperty("input", text);
		payload.addProperty("voice", (voice != null && !voice.isBlank()) ? voice : "af_heart");
		payload.addProperty("speed", speed > 0 ? speed : 1.0);

		HttpRequest request = HttpRequest.newBuilder()
			.uri(URI.create(target + "/v1/audio/speech"))
			.timeout(Duration.ofSeconds(20))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
			.build();

		return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
			.thenApply(response -> {
				if (response.statusCode() != 200) {
					String errText = new String(response.body(), StandardCharsets.UTF_8);
					throw new RuntimeException("Voice service TTS failed with status " + response.statusCode() + ": " + errText);
				}
				return response.body();
			});
	}

	/**
	 * Cleans dialogue response text for natural TTS synthesis, removing Minecraft color codes,
	 * AI action tags, and droid sound cues like *beep* or *chirp*.
	 */
	public static String cleanDialogueForSpeech(String rawText) {
		if (rawText == null || rawText.isBlank()) {
			return "";
		}

		String cleaned = rawText;
		cleaned = MINECRAFT_FORMATTING_PATTERN.matcher(cleaned).replaceAll("");
		cleaned = ACTION_TAG_PATTERN.matcher(cleaned).replaceAll("");
		cleaned = ASTERISK_EXPRESSION_PATTERN.matcher(cleaned).replaceAll("");
		cleaned = MARKDOWN_PATTERN.matcher(cleaned).replaceAll("");
		cleaned = cleaned.replaceAll("\\s+", " ").trim();

		return cleaned;
	}

	private static byte[] buildMultipartBody(String boundary, String fieldName, String filename, String mimeType, byte[] fileBytes) {
		byte[] header = ("--" + boundary + "\r\n"
			+ "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + filename + "\"\r\n"
			+ "Content-Type: " + mimeType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);

		byte[] footer = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);

		byte[] combined = new byte[header.length + fileBytes.length + footer.length];
		System.arraycopy(header, 0, combined, 0, header.length);
		System.arraycopy(fileBytes, 0, combined, header.length, fileBytes.length);
		System.arraycopy(footer, 0, combined, header.length + fileBytes.length, footer.length);
		return combined;
	}
}

