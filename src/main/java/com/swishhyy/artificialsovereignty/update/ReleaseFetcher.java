package com.swishhyy.artificialsovereignty.update;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * Blocking HTTPS transport for the updater; callers run it on the updater's background thread. Redirects
 * are followed by hand so every hop is checked against {@link DownloadHosts}; every body is size-capped
 * and every exchange, body included, is bounded in time.
 */
final class ReleaseFetcher {
    private static final int HTTP_OK = 200;
    private static final int HTTP_NOT_FOUND = 404;
    private static final String USER_AGENT = "artificial-sovereignty-updater";
    /** Extra time beyond the request timeout before a whole exchange, including the body, is abandoned. */
    private static final Duration EXCHANGE_GRACE = Duration.ofSeconds(10);
    private static final String NO_RELEASES = "[]";

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(UpdateLimits.CONNECT_TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();

    /** The releases JSON; an empty list when the repository has no published release (GitHub answers 404). */
    String releasesJson(URI endpoint) throws IOException {
        HttpResponse<byte[]> response = fetch(endpoint, DownloadHosts::isAllowedApi, UpdateLimits.API_TIMEOUT,
            "application/vnd.github+json", HttpResponse.BodyHandlers.ofByteArray(), UpdateLimits.MAX_API_BYTES);
        if (response.statusCode() == HTTP_NOT_FOUND) return NO_RELEASES;
        return new String(ok(response), StandardCharsets.UTF_8);
    }

    String smallAsset(String url) throws IOException {
        HttpResponse<byte[]> response = fetch(official(url), DownloadHosts::isAllowedDownload, UpdateLimits.API_TIMEOUT,
            "application/octet-stream", HttpResponse.BodyHandlers.ofByteArray(), UpdateLimits.MAX_CHECKSUM_BYTES);
        return new String(ok(response), StandardCharsets.UTF_8);
    }

    void download(String url, Path target) throws IOException {
        ok(fetch(official(url), DownloadHosts::isAllowedDownload, UpdateLimits.DOWNLOAD_TIMEOUT, "application/octet-stream",
            HttpResponse.BodyHandlers.ofFile(target, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING),
            UpdateLimits.MAX_JAR_BYTES));
    }

    private static <T> T ok(HttpResponse<T> response) throws IOException {
        if (response.statusCode() != HTTP_OK) throw new IOException("GitHub answered HTTP " + response.statusCode());
        return response.body();
    }

    private static URI official(String url) throws IOException {
        if (!DownloadHosts.isOfficialAsset(url)) throw new IOException("Asset is not on the official repository");
        return DownloadHosts.parse(url);
    }

    /** Follows redirects through allowed hosts; the final non-redirect response is returned whatever its status. */
    private <T> HttpResponse<T> fetch(URI start, Predicate<URI> allowed, Duration timeout, String accept,
                                      HttpResponse.BodyHandler<T> handler, long cap) throws IOException {
        // Only a 200 body is kept; redirect and error bodies are discarded unread.
        HttpResponse.BodyHandler<T> bounded = HttpResponse.BodyHandlers.limiting(info -> info.statusCode() == HTTP_OK
            ? handler.apply(info) : HttpResponse.BodySubscribers.replacing(null), cap);
        URI current = start;
        for (int hop = 0; hop <= UpdateLimits.MAX_REDIRECTS; hop++) {
            if (!allowed.test(current)) throw new IOException("Refusing host " + current.getHost());
            HttpRequest request = HttpRequest.newBuilder(current).timeout(timeout)
                .header("User-Agent", USER_AGENT).header("Accept", accept).GET().build();
            HttpResponse<T> response = await(http.sendAsync(request, bounded), timeout.plus(EXCHANGE_GRACE));
            int status = response.statusCode();
            String location = response.headers().firstValue("Location").orElse(null);
            if (status / 100 != 3 || location == null) return response;
            try {
                current = current.resolve(location);
            } catch (IllegalArgumentException malformed) {
                throw new IOException("GitHub sent a malformed redirect", malformed);
            }
        }
        throw new IOException("Too many redirects");
    }

    private static <T> T await(CompletableFuture<T> exchange, Duration deadline) throws IOException {
        try {
            return exchange.get(deadline.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timedOut) {
            exchange.cancel(true);
            throw new IOException("GitHub did not answer within " + deadline.toSeconds() + " s", timedOut);
        } catch (InterruptedException interrupted) {
            exchange.cancel(true);
            Thread.currentThread().interrupt();
            throw new IOException("Update request interrupted", interrupted);
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            throw cause instanceof IOException io ? io : new IOException("Update request failed", cause);
        }
    }
}
