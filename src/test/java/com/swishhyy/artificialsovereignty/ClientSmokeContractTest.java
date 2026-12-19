package com.swishhyy.artificialsovereignty;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/** The CI client smoke script passes only on the client initializer's ready line, so the two must not drift apart. */
class ClientSmokeContractTest {
    @Test void smokeScriptWaitsForTheLineTheClientLogs() throws IOException {
        String client = Files.readString(Path.of("src/client/java/com/swishhyy/artificialsovereignty/client/ArtificialSovereigntyClient.java"));
        Matcher constant = Pattern.compile("READY_LOG_LINE = \"([^\"]+)\"").matcher(client);
        assertTrue(constant.find(), "ArtificialSovereigntyClient must declare READY_LOG_LINE");
        String script = Files.readString(Path.of("scripts/client-smoke.sh"));
        assertTrue(script.contains("READY_LINE='" + constant.group(1) + "'"),
            "scripts/client-smoke.sh must wait for \"" + constant.group(1) + "\"");
    }
}
