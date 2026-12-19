package com.swishhyy.artificialsovereignty.update;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * The fixed official repository and the only hosts the updater talks to. Nothing here is configurable by
 * models, players or the release itself.
 */
public final class DownloadHosts {
    public static final String REPOSITORY = "Swishhyy/Artificial-Sovereignty";
    public static final URI LATEST_RELEASE = URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases/latest");
    /** The list endpoint, needed because /releases/latest never returns prereleases. */
    public static final URI RECENT_RELEASES = URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases?per_page=10");
    static final String API_HOST = "api.github.com";
    private static final String RELEASE_HOST = "github.com";
    private static final String ASSET_PATH_PREFIX = "/" + REPOSITORY + "/releases/download/";
    /** github.com answers asset downloads with a redirect to one of GitHub's asset storage hosts. */
    private static final Set<String> DOWNLOAD_HOSTS = Set.of(RELEASE_HOST,
        "objects.githubusercontent.com", "release-assets.githubusercontent.com");

    private DownloadHosts() {}

    /** An asset link as the API lists it: https://github.com/Swishhyy/Artificial-Sovereignty/releases/download/... */
    public static boolean isOfficialAsset(String url) {
        URI uri = parse(url);
        return uri != null && isPlainHttps(uri) && RELEASE_HOST.equals(uri.getHost()) && uri.getRawPath() != null
            && uri.getRawPath().startsWith(ASSET_PATH_PREFIX) && !uri.getRawPath().contains("..");
    }

    /** Any hop of a download, including redirect targets. */
    public static boolean isAllowedDownload(URI uri) {
        return isPlainHttps(uri) && DOWNLOAD_HOSTS.contains(uri.getHost());
    }

    public static boolean isAllowedApi(URI uri) {
        return isPlainHttps(uri) && API_HOST.equals(uri.getHost());
    }

    static URI parse(String url) {
        try {
            return url == null ? null : new URI(url);
        } catch (URISyntaxException exception) {
            return null;
        }
    }

    /** https, default port, no credentials, lower-case host compared exactly (so github.com.evil.com fails). */
    private static boolean isPlainHttps(URI uri) {
        return "https".equals(uri.getScheme()) && uri.getRawUserInfo() == null && uri.getPort() == -1
            && uri.getHost() != null && uri.getHost().equals(uri.getHost().toLowerCase(Locale.ROOT));
    }
}
