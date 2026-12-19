package com.swishhyy.artificialsovereignty.update;

import java.time.Duration;

/** Fixed bounds for every updater download and archive read. */
final class UpdateLimits {
    static final long MAX_API_BYTES = 1_000_000;
    static final long MAX_JAR_BYTES = 32L * 1024 * 1024;
    static final long MAX_CHECKSUM_BYTES = 4096;
    static final int MAX_MOD_JSON_BYTES = 64 * 1024;
    static final int MAX_ARCHIVE_ENTRIES = 20_000;
    static final long MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024;
    static final int MAX_REDIRECTS = 5;
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration API_TIMEOUT = Duration.ofSeconds(30);
    static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(2);

    private UpdateLimits() {}
}
