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
    private static final int MAX_MODEL_LIST_BYTES = 1_000_000;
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

    public CompletableFuture<Result> request(ModConfiguration.King king, String system, String user, Duration timeout,
                                             ProviderSettings.RequestOptions options) {
        if (!king.enabled()) return CompletableFuture.failedFuture(
            new IllegalArgumentException("King is disabled"));
        if (system == null || user == null || system.length() + user.length() > options.maxContextCharacters()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Prompt missing or above maxContextCharacters"));
        }
        return switch (king.provider()) {
            case "ollama" -> post(king, "/api/chat", ollamaBody(king, system, user, options), "ollama", timeout);
            case "openai", "openai_compatible" ->
                post(king, "/chat/completions", openAiBody(king, system, user, options), "openai", timeout);
            case "anthropic" ->
                post(king, "/v1/messages", anthropicBody(king, system, user, options), "anthropic", timeout);
            case "gemini" ->
                post(king, "/v1beta/models/" + encodePath(king.model()) + ":generateContent",
                    geminiBody(system, user, options), "gemini", timeout);
            case "cli" -> CompletableFuture.supplyAsync(() -> new Result(runCli(king, system, user, timeout), -1, -1), BLOCKING_IO);
            default -> CompletableFuture.failedFuture(
                new IllegalArgumentException("Unsupported provider: " + king.provider()));
        };
    }

    /** Lists the models the King's administrator-configured endpoint offers; bounded and filtered by {@link ModelList}. */
    public CompletableFuture<List<String>> listModels(ModConfiguration.King king, Duration timeout) {
        try {
            HttpRequest.Builder request = authorized(king, ModelList.path(king.provider()), timeout);
            return exchange(request.GET().build(), MAX_MODEL_LIST_BYTES, timeout)
                .thenApply(body -> ModelList.parse(king.provider(), body));
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private CompletableFuture<Result> post(ModConfiguration.King king, String suffix,
                                           JsonObject body, String format, Duration timeout) {
        try {
            HttpRequest.Builder request = authorized(king, suffix, timeout).header("Content-Type", "application/json");
            return exchange(request.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), MAX_RESPONSE_BYTES, timeout)
                .thenApply(text -> extract(format, text));
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    /** A request to the administrator-controlled endpoint base with the provider's authentication header. */
    private static HttpRequest.Builder authorized(ModConfiguration.King king, String suffix, Duration timeout) {
        URI base = URI.create(king.endpoint());
        if (!"http".equals(base.getScheme()) && !"https".equals(base.getScheme())) {
            throw new IllegalArgumentException("Only HTTP(S) endpoints are allowed");
        }
        // Admin-controlled endpoint base. Do not allow model-controlled URLs.
        String url = king.endpoint().replaceAll("/+$", "") + suffix;
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).timeout(timeout);
        if (king.provider().equals("ollama")) return request;
        String secretVariable = king.apiKeyEnvironmentVariable();
        String secret = secretVariable == null || secretVariable.isBlank() ? null : System.getenv(secretVariable);
        if ((secret == null || secret.isBlank()) && !king.provider().equals("openai_compatible")) {
            throw new IllegalArgumentException("Missing provider key environment variable for King: " + king.id());
        }
        switch (king.provider()) {
            case "anthropic" -> {
                request.header("x-api-key", secret);
                request.header("anthropic-version", "2023-06-01");
            }
            case "gemini" -> request.header("x-goog-api-key", secret);
            default -> { if (secret != null && !secret.isBlank()) request.header("Authorization", "Bearer " + secret); }
        }
        return request;
    }

    private CompletableFuture<String> exchange(HttpRequest request, int maxBytes, Duration timeout) {
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
            .thenApply(response -> {
                try (var stream = response.body()) {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw new ProviderHttpException(response.statusCode());
                    }
                    byte[] result = stream.readNBytes(maxBytes + 1);
                    if (result.length > maxBytes) throw new IllegalArgumentException("Provider response too large");
                    return new String(result, StandardCharsets.UTF_8);
                } catch (IOException exception) {
                    throw new CompletionException(exception);
                }
            }).orTimeout(timeout.plus(EXCHANGE_GRACE).toMillis(), TimeUnit.MILLISECONDS);
    }

    public static Result extract(String format, String body) {
        try {
            JsonObject result = JsonParser.parseString(body).getAsJsonObject();
            String content = switch (format) {
                case "ollama" -> result.getAsJsonObject("message").get("content").getAsString();
                case "anthropic" -> anthropicContent(result.getAsJsonArray("content"));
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

    /** The forced decision tool's input when structured output was requested, otherwise the first text block. */
    private static String anthropicContent(JsonArray blocks) {
        for (var block : blocks) {
            JsonObject item = block.getAsJsonObject();
            if (item.has("type") && "tool_use".equals(item.get("type").getAsString()) && item.has("input")
                    && item.get("input").isJsonObject()) return item.getAsJsonObject("input").toString();
        }
        for (var block : blocks) {
            JsonObject item = block.getAsJsonObject();
            if (item.has("text")) return item.get("text").getAsString();
        }
        throw new IllegalArgumentException("Anthropic response has no text or tool input");
    }

    private static long tokens(JsonObject object, String key) {
        if (object == null || !object.has(key)) return -1;
        try { return Math.max(0, object.get(key).getAsLong()); }
        catch (RuntimeException ignored) { return -1; }
    }

    /** Ollama's default window silently truncates the multi-thousand-token system prompt, so it is never below this. */
    private static final int OLLAMA_MIN_CONTEXT_TOKENS = 16384;
    /** Context sizes round up to this step so a growing observation does not reload the model on every request. */
    private static final int OLLAMA_CONTEXT_STEP = 8192;
    private static final int OLLAMA_MAX_CONTEXT_TOKENS = 131_072;

    public static int ollamaContextTokens(int promptCharacters, int maxResponseTokens) {
        long needed = ProviderUsage.estimateTokens(promptCharacters) + maxResponseTokens;
        long rounded = (needed + OLLAMA_CONTEXT_STEP - 1) / OLLAMA_CONTEXT_STEP * OLLAMA_CONTEXT_STEP;
        return (int) Math.min(OLLAMA_MAX_CONTEXT_TOKENS, Math.max(OLLAMA_MIN_CONTEXT_TOKENS, rounded));
    }

    private static JsonObject ollamaBody(ModConfiguration.King king, String system, String user, ProviderSettings.RequestOptions limits) {
        JsonObject root = messages(king, system, user);
        root.addProperty("stream", false);
        // Reasoning models (qwen3, deepseek-r1) otherwise write a long hidden chain of thought before every
        // decision: minutes per reply on a desktop GPU. Models without a thinking mode ignore this.
        root.addProperty("think", false);
        if (limits.structuredOutput()) root.addProperty("format", "json");
        JsonObject options = new JsonObject();
        options.addProperty("num_predict", limits.maxResponseTokens());
        options.addProperty("num_ctx", ollamaContextTokens(system.length() + user.length(), limits.maxResponseTokens()));
        root.add("options", options);
        return root;
    }

    public static JsonObject openAiBody(ModConfiguration.King king, String system, String user, ProviderSettings.RequestOptions options) {
        JsonObject root = messages(king, system, user);
        // OpenAI's current models take max_completion_tokens; compatible servers (llama.cpp, vLLM, LM Studio) take max_tokens.
        root.addProperty(king.provider().equals("openai") ? "max_completion_tokens" : "max_tokens", options.maxResponseTokens());
        if (options.structuredOutput()) {
            JsonObject format = new JsonObject();
            format.addProperty("type", "json_object");
            root.add("response_format", format);
        }
        return root;
    }

    private static JsonObject messages(ModConfiguration.King king, String system, String user) {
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

    static final String DECISION_TOOL = "submit_decision";

    public static JsonObject anthropicBody(ModConfiguration.King king, String system, String user, ProviderSettings.RequestOptions options) {
        JsonObject root = new JsonObject();
        root.addProperty("model", king.model());
        root.addProperty("max_tokens", options.maxResponseTokens());
        root.addProperty("system", system);
        JsonArray messages = new JsonArray();
        messages.add(message("user", user));
        root.add("messages", messages);
        if (options.structuredOutput()) {
            // A forced tool call returns the decision as a parsed JSON object; its fields stay optional and open.
            JsonObject schema = new JsonObject();
            schema.addProperty("type", "object");
            JsonObject tool = new JsonObject();
            tool.addProperty("name", DECISION_TOOL);
            tool.addProperty("description", "Submit your decision as the single JSON object described in the system prompt.");
            tool.add("input_schema", schema);
            JsonArray tools = new JsonArray();
            tools.add(tool);
            root.add("tools", tools);
            JsonObject choice = new JsonObject();
            choice.addProperty("type", "tool");
            choice.addProperty("name", DECISION_TOOL);
            root.add("tool_choice", choice);
        }
        return root;
    }

    private static JsonObject geminiBody(String system, String user, ProviderSettings.RequestOptions options) {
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
        generation.addProperty("maxOutputTokens", options.maxResponseTokens());
        if (options.structuredOutput()) generation.addProperty("responseMimeType", "application/json");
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
            // Wrappers such as claude.cmd start the real model process as a child; snapshot descendants before the parent dies.
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
    }
}
