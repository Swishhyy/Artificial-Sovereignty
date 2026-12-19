package com.swishhyy.artificialsovereignty.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Predicate;

/**
 * Blocking HTTPS transport for the updater; callers run it on the updater's background thread. Redirects
 * are followed by hand so every hop is checked against {@link DownloadHosts}, and every body is size-capped.
 */
final class ReleaseFetcher {
    private static final int HTTP_OK = 200;
    private static final String USER_AGENT = "artificial-sovereignty-updater";
    private static final int COPY_BUFFER = 8192;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(UpdateLimits.CONNECT_TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();

    String releasesJson(URI endpoint) throws IOException {
        try (InputStream body = open(endpoint, DownloadHosts::isAllowedApi, UpdateLimits.API_TIMEOUT, "application/vnd.github+json")) {
            return new String(readCapped(body, UpdateLimits.MAX_API_BYTES), StandardCharsets.UTF_8);
        }
    }

    String smallAsset(String url) throws IOException {
        try (InputStream body = open(official(url), DownloadHosts::isAllowedDownload, UpdateLimits.API_TIMEOUT, "application/octet-stream")) {
            return new String(readCapped(body, UpdateLimits.MAX_CHECKSUM_BYTES), StandardCharsets.UTF_8);
        }
    }

    void download(String url, Path target) throws IOException {
        try (InputStream body = open(official(url), DownloadHosts::isAllowedDownload, UpdateLimits.DOWNLOAD_TIMEOUT, "application/octet-stream");
             OutputStream output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[COPY_BUFFER];
            long total = 0;
            for (int read; (read = body.read(buffer)) > 0; ) {
                total += read;
                if (total > UpdateLimits.MAX_JAR_BYTES) throw new IOException("Download exceeds " + UpdateLimits.MAX_JAR_BYTES + " bytes");
                output.write(buffer, 0, read);
            }
        }
    }

    private static URI official(String url) throws IOException {
        if (!DownloadHosts.isOfficialAsset(url)) throw new IOException("Asset is not on the official repository");
        return DownloadHosts.parse(url);
    }

    private InputStream open(URI start, Predicate<URI> allowed, Duration timeout, String accept) throws IOException {
        URI current = start;
        for (int hop = 0; hop <= UpdateLimits.MAX_REDIRECTS; hop++) {
            if (!allowed.test(current)) throw new IOException("Refusing host " + current.getHost());
            HttpRequest request = HttpRequest.newBuilder(current).timeout(timeout)
                .header("User-Agent", USER_AGENT).header("Accept", accept).GET().build();
            HttpResponse<InputStream> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException("Update request interrupted", exception);
            }
            int status = response.statusCode();
            if (status == HTTP_OK) return response.body();
            response.body().close();
            String location = response.headers().firstValue("Location").orElse(null);
            if (status / 100 != 3 || location == null) throw new IOException("GitHub answered HTTP " + status);
            try {
                current = current.resolve(location);
            } catch (IllegalArgumentException malformed) {
                throw new IOException("GitHub sent a malformed redirect", malformed);
            }
        }
        throw new IOException("Too many redirects");
    }

    static byte[] readCapped(InputStream input, long cap) throws IOException {
        byte[] bytes = input.readNBytes((int) Math.min(Integer.MAX_VALUE - 1, cap + 1));
        if (bytes.length > cap) throw new IOException("Response exceeds " + cap + " bytes");
        return bytes;
    }
}
