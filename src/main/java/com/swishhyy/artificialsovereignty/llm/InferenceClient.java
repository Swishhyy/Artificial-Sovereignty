package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * Asynchronous single-attempt provider transport; {@link ProviderGateway} adds retries and fallback.
 */
public final class InferenceClient {
    private static final int MAX_RESPONSE_BYTES = 2_000_000;
    /**
     * Blocking provider work (CLI processes and their stream pumps, retry delays) runs here, never on the
     * common pool: a CLI call blocks in waitFor while its own pumps must still run. Concurrency is bounded
     * upstream by RequestBudget.
     */
    public static final java.util.concurrent.ExecutorService BLOCKING_IO = java.util.concurrent.Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "artificial-sovereignty-provider-io");
        thread.setDaemon(true);
        return thread;
    });
    /** Extra time beyond the HTTP timeout before the whole exchange (including body read) is abandoned. */
    private static final Duration EXCHANGE_GRACE = Duration.ofSeconds(10);
    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    /** A negative token count means the provider did not report usage. */
    public record Result(String text, long inputTokens, long outputTokens) {}

    public CompletableFuture<Result> request(ModConfiguration.King king, String system, String user, Duration timeout) {
        if (!king.enabled()) return CompletableFuture.failedFuture(
            new IllegalArgumentException("King is disabled"));
        if (system == null || user == null || system.length() > 100_000 || user.length() > 100_000) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Prompt too large or missing"));
        }
        return switch (king.provider()) {
            case "ollama" -> sendJson(king, "/api/chat", ollamaBody(king, system, user), "ollama", timeout);
            case "openai", "openai_compatible" ->
                sendJson(king, "/chat/completions", openAiBody(king, system, user), "openai", timeout);
            case "anthropic" ->
                sendJson(king, "/v1/messages", anthropicBody(king, system, user), "anthropic", timeout);
            case "gemini" ->
                sendJson(king, "/v1beta/models/" + encodePath(king.model()) + ":generateContent",
                    geminiBody(system, user), "gemini", timeout);
            case "cli" -> CompletableFuture.supplyAsync(() -> new Result(runCli(king, system, user, timeout), -1, -1), BLOCKING_IO);
            default -> CompletableFuture.failedFuture(
                new IllegalArgumentException("Unsupported provider: " + king.provider()));
        };
    }

    private CompletableFuture<Result> sendJson(ModConfiguration.King king, String suffix,
                                               JsonObject body, String format, Duration timeout) {
        try {
            URI base = URI.create(king.endpoint());
            if (!"http".equals(base.getScheme()) && !"https".equals(base.getScheme())) {
                throw new IllegalArgumentException("Only HTTP(S) endpoints are allowed");
            }
            // Admin-controlled endpoint base. Do not allow model-controlled URLs.
            String url = king.endpoint().replaceAll("/+$", "") + suffix;
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Content-Type", "application/json");
            String secretVariable = king.apiKeyEnvironmentVariable();
            String secret = secretVariable == null || secretVariable.isBlank()
                ? null : System.getenv(secretVariable);
            if (!format.equals("ollama")) {
                if ((secret == null || secret.isBlank()) && !king.provider().equals("openai_compatible")) {
                    throw new IllegalArgumentException(
                        "Missing provider key environment variable for King: " + king.id());
                }
                switch (format) {
                    case "anthropic" -> {
                        request.header("x-api-key", secret);
                        request.header("anthropic-version", "2023-06-01");
                    }
                    case "gemini" -> request.header("x-goog-api-key", secret);
                    default -> { if (secret != null && !secret.isBlank()) request.header("Authorization", "Bearer " + secret); }
                }
            }
            return http.sendAsync(request.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                HttpResponse.BodyHandlers.ofInputStream())
                .thenApply(response -> {
                    try (var stream = response.body()) {
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            throw new ProviderHttpException(response.statusCode());
                        }
                        byte[] result = stream.readNBytes(MAX_RESPONSE_BYTES + 1);
                        if (result.length > MAX_RESPONSE_BYTES) throw new IllegalArgumentException("Provider response too large");
                        return extract(format, new String(result, StandardCharsets.UTF_8));
                    } catch (IOException exception) {
                        throw new CompletionException(exception);
                    }
                }).orTimeout(timeout.plus(EXCHANGE_GRACE).toMillis(), TimeUnit.MILLISECONDS);
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private static Result extract(String format, String body) {
        try {
            JsonObject result = JsonParser.parseString(body).getAsJsonObject();
            String content = switch (format) {
                case "ollama" -> result.getAsJsonObject("message").get("content").getAsString();
                case "anthropic" -> result.getAsJsonArray("content").get(0).getAsJsonObject()
                    .get("text").getAsString();
                case "gemini" -> result.getAsJsonArray("candidates").get(0).getAsJsonObject()
                    .getAsJsonObject("content").getAsJsonArray("parts").get(0)
                    .getAsJsonObject().get("text").getAsString();
                default -> result.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
            };
            return switch (format) {
                case "ollama" -> new Result(content, tokens(result, "prompt_eval_count"), tokens(result, "eval_count"));
                case "anthropic" -> new Result(content, tokens(result.getAsJsonObject("usage"), "input_tokens"),
                    tokens(result.getAsJsonObject("usage"), "output_tokens"));
                case "gemini" -> new Result(content, tokens(result.getAsJsonObject("usageMetadata"), "promptTokenCount"),
                    tokens(result.getAsJsonObject("usageMetadata"), "candidatesTokenCount"));
                default -> new Result(content, tokens(result.getAsJsonObject("usage"), "prompt_tokens"),
                    tokens(result.getAsJsonObject("usage"), "completion_tokens"));
            };
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid provider response format", exception);
        }
    }

    private static long tokens(JsonObject object, String key) {
        if (object == null || !object.has(key)) return -1;
        try { return Math.max(0, object.get(key).getAsLong()); }
        catch (RuntimeException ignored) { return -1; }
    }

    private static final int OLLAMA_CONTEXT_TOKENS = 16384;

    private static JsonObject ollamaBody(ModConfiguration.King king, String system, String user) {
        JsonObject root = openAiBody(king, system, user);
        root.addProperty("stream", false);
        root.addProperty("format", "json");
        JsonObject options = new JsonObject();
        options.addProperty("num_predict", 4096);
        // Ollama's default window silently truncates the multi-thousand-token system prompt.
        options.addProperty("num_ctx", OLLAMA_CONTEXT_TOKENS);
        root.add("options", options);
        return root;
    }

    private static JsonObject openAiBody(ModConfiguration.King king, String system, String user) {
        JsonObject root = new JsonObject();
        root.addProperty("model", king.model());
        JsonArray messages = new JsonArray();
        messages.add(message("system", system));
        messages.add(message("user", user));
        root.add("messages", messages);
        return root;
    }

    private static JsonObject message(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }

    private static JsonObject anthropicBody(ModConfiguration.King king, String system, String user) {
        JsonObject root = new JsonObject();
        root.addProperty("model", king.model());
        root.addProperty("max_tokens", 4096);
        root.addProperty("system", system);
        JsonArray messages = new JsonArray();
        messages.add(message("user", user));
        root.add("messages", messages);
        return root;
    }

    private static JsonObject geminiBody(String system, String user) {
        JsonObject root = new JsonObject();
        JsonObject systemContent = new JsonObject();
        JsonArray systemParts = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("text", system);
        systemParts.add(sys);
        systemContent.add("parts", systemParts);
        root.add("systemInstruction", systemContent);
        JsonObject content = new JsonObject();
        content.addProperty("role", "user");
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        part.addProperty("text", user);
        parts.add(part);
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);
        root.add("contents", contents);
        JsonObject generation = new JsonObject();
        generation.addProperty("maxOutputTokens", 4096);
        generation.addProperty("responseMimeType", "application/json");
        root.add("generationConfig", generation);
        return root;
    }

    private static String encodePath(String segment) {
        return java.net.URLEncoder.encode(segment, StandardCharsets.UTF_8);
    }

    private static String runCli(ModConfiguration.King king, String system, String user, Duration timeout) {
        // Only an administrator-written executable/argument vector from server configuration.
        // Never interpret model output as a command or execute via cmd.exe / sh -c.
        List<String> command = new ArrayList<>(king.cliCommand());
        if (command.isEmpty()) throw new IllegalArgumentException("No CLI configured");
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            final Process running = process;
            CompletableFuture<Void> writer = CompletableFuture.runAsync(() -> {
                try (var out = running.getOutputStream()) {
                    out.write(("SYSTEM:\n" + system + "\nUSER:\n" + user + "\n")
                        .getBytes(StandardCharsets.UTF_8));
                } catch (IOException exception) {
                    throw new CompletionException(exception);
                }
            }, BLOCKING_IO);
            CompletableFuture<String> reader = CompletableFuture.supplyAsync(() -> {
                try (var in = running.getInputStream()) {
                    byte[] bytes = in.readNBytes(MAX_RESPONSE_BYTES + 1);
                    if (bytes.length > MAX_RESPONSE_BYTES) {
                        throw new IllegalArgumentException("CLI response too large");
                    }
                    return new String(bytes, StandardCharsets.UTF_8);
                } catch (IOException exception) {
                    throw new CompletionException(exception);
                }
            }, BLOCKING_IO);
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IOException("CLI inference timed out");
            }
            writer.join();
            String result = reader.join();
            if (process.exitValue() != 0) throw new IOException("CLI inference failed");
            return result;
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new CompletionException(exception);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }
}
