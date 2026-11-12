package dev.vesper.ai.ollama;

import com.google.gson.Gson;
import dev.vesper.Vesper;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Asynchronous, non-blocking HTTP client for communicating with local Ollama service.
 * Operates entirely on background executor threads to guarantee zero Minecraft tick-lag.
 */
public class OllamaClient {
	private static final Gson GSON = new Gson();
	private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	private final String baseUrl;
	private final int timeoutSeconds;

	public OllamaClient() {
		VesperConfigData config = VesperConfig.get();
		this.baseUrl = normalizeUrl(config.ollamaUrl);
		this.timeoutSeconds = Math.max(5, config.requestTimeoutSeconds);
	}

	public OllamaClient(String baseUrl, int timeoutSeconds) {
		this.baseUrl = normalizeUrl(baseUrl);
		this.timeoutSeconds = Math.max(5, timeoutSeconds);
	}

	private static String normalizeUrl(String url) {
		if (url == null || url.isBlank()) {
			return "http://localhost:11434";
		}
		String trimmed = url.trim();
		return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
	}

	/**
	 * Checks whether the Ollama server is reachable.
	 */
	public CompletableFuture<Boolean> checkConnection() {
		URI uri;
		try {
			uri = URI.create(baseUrl + "/api/tags");
		} catch (Exception e) {
			Vesper.LOGGER.error("Invalid Ollama URL: {}", baseUrl, e);
			return CompletableFuture.completedFuture(false);
		}

		HttpRequest request = HttpRequest.newBuilder()
			.uri(uri)
			.timeout(Duration.ofSeconds(5))
			.GET()
			.build();

		return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> response.statusCode() == 200)
			.exceptionally(ex -> {
				Vesper.LOGGER.debug("Ollama connection check failed: {}", ex.getMessage());
				return false;
			});
	}

	/**
	 * Retrieves the list of available models installed in Ollama.
	 */
	public CompletableFuture<OllamaModelList> listModels() {
		URI uri = URI.create(baseUrl + "/api/tags");
		HttpRequest request = HttpRequest.newBuilder()
			.uri(uri)
			.timeout(Duration.ofSeconds(timeoutSeconds))
			.GET()
			.build();

		return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> {
				if (response.statusCode() == 200) {
					return GSON.fromJson(response.body(), OllamaModelList.class);
				} else {
					Vesper.LOGGER.warn("Ollama /api/tags returned HTTP {}", response.statusCode());
					return new OllamaModelList(List.of());
				}
			})
			.exceptionally(ex -> {
				Vesper.LOGGER.error("Failed to query Ollama model list: {}", ex.getMessage());
				return new OllamaModelList(List.of());
			});
	}

	/**
	 * Sends conversation turns to Ollama asynchronously.
	 */
	public CompletableFuture<OllamaChatResponse> chat(List<OllamaChatMessage> messages) {
		return chat(messages, null);
	}

	/**
	 * Sends conversation turns and available tools to Ollama asynchronously.
	 */
	public CompletableFuture<OllamaChatResponse> chat(List<OllamaChatMessage> messages, java.util.List<java.util.Map<String, Object>> tools) {
		VesperConfigData config = VesperConfig.get();
		return chat(config.model, messages, config.temperature, config.maxTokens, tools);
	}

	/**
	 * Sends conversation turns to a specific model with custom parameters.
	 */
	public CompletableFuture<OllamaChatResponse> chat(String model, List<OllamaChatMessage> messages, double temperature, int maxTokens) {
		return chat(model, messages, temperature, maxTokens, null);
	}

	/**
	 * Sends conversation turns and tool calling schema to a specific model with custom parameters.
	 */
	public CompletableFuture<OllamaChatResponse> chat(String model, List<OllamaChatMessage> messages, double temperature, int maxTokens, java.util.List<java.util.Map<String, Object>> tools) {
		URI uri = URI.create(baseUrl + "/api/chat");
		OllamaChatRequest payload = OllamaChatRequest.of(model, messages, temperature, maxTokens, tools);
		String jsonBody = GSON.toJson(payload);

		HttpRequest request = HttpRequest.newBuilder()
			.uri(uri)
			.timeout(Duration.ofSeconds(timeoutSeconds))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(jsonBody))
			.build();

		return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> {
				if (response.statusCode() == 200) {
					return GSON.fromJson(response.body(), OllamaChatResponse.class);
				} else {
					String err = String.format("Ollama chat error (HTTP %d): %s", response.statusCode(), response.body());
					Vesper.LOGGER.error(err);
					throw new RuntimeException(err);
				}
			});
	}
}

