package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.ProviderBindings;
import com.swishhyy.artificialsovereignty.economy.UpkeepReckoning;
import com.swishhyy.artificialsovereignty.world.ReviewPacing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Regression tests for the 2026-12-19 audit fixes in the core game files. */
class AuditCoreTest {
    @Test
    void routineOutcomesCannotPullReviewsCloserThanTheSpacingAfterTheLastRequest() {
        long scheduled = 30_000, lastRequest = 1_000;
        // Right after a request: the pull-in waits for the spacing instead of two seconds.
        assertEquals(lastRequest + ReviewPacing.ROUTINE_SPACING_TICKS, ReviewPacing.afterRoutineOutcome(scheduled, 1_100, lastRequest));
        // Long after the last request: the usual two-second pull-in.
        assertEquals(10_000 + ReviewPacing.PULL_IN_DELAY_TICKS, ReviewPacing.afterRoutineOutcome(scheduled, 10_000, lastRequest));
        // Never pushes an earlier scheduled review out.
        assertEquals(1_200, ReviewPacing.afterRoutineOutcome(1_200, 1_100, lastRequest));
        // Reviews that changed nothing double the spacing, up to sixteen times.
        assertEquals(lastRequest + 4 * ReviewPacing.ROUTINE_SPACING_TICKS, ReviewPacing.afterRoutineOutcome(100_000, 1_100, lastRequest, 2));
        assertEquals(lastRequest + 16 * ReviewPacing.ROUTINE_SPACING_TICKS, ReviewPacing.afterRoutineOutcome(100_000, 1_100, lastRequest, 9));
    }

    @Test
    void repeatedFailuresAskTheModelAtMostOncePerSpacing() {
        long lastRequest = 0, next = 24_000;
        int requests = 0;
        for (long now = 0; now < 24_000; now += 200) {
            next = ReviewPacing.afterRoutineOutcome(next, now, lastRequest);
            if (now >= next) {
                requests++;
                lastRequest = now;
                next = now + 24_000;
            }
        }
        assertTrue(requests <= 24_000 / ReviewPacing.ROUTINE_SPACING_TICKS, "requests " + requests);
    }

    @Test
    void upkeepChargesAtMostAWeekAndForgivesOlderDebt() {
        assertEquals(0, UpkeepReckoning.chargedDays(10, 10));
        assertEquals(3, UpkeepReckoning.chargedDays(7, 10));
        assertEquals(UpkeepReckoning.MAX_CHARGED_DAYS, UpkeepReckoning.chargedDays(0, 20));
        // After charging, the last upkeep day is today, so the next step charges nothing more.
        assertEquals(0, UpkeepReckoning.chargedDays(20, 20));
        assertEquals(0, UpkeepReckoning.chargedDays(25, 20));
    }

    @Test
    void threeUnpaidDaysInARowStarveAndAPaidDayResetsHunger() {
        int hunger = 0;
        hunger = UpkeepReckoning.hungerAfter(hunger, false);
        hunger = UpkeepReckoning.hungerAfter(hunger, false);
        assertFalse(UpkeepReckoning.starved(hunger));
        assertEquals(0, UpkeepReckoning.hungerAfter(hunger, true));
        assertTrue(UpkeepReckoning.starved(UpkeepReckoning.hungerAfter(hunger, false)));
    }

    @Test
    void missingConfigurationFieldsAreValidationErrorsNotNullPointers() {
        var defaults = ModConfiguration.defaults();
        var king = defaults.kings().getFirst();
        var noDeathPolicy = new ModConfiguration.King(king.id(), false, king.provider(), king.model(), king.endpoint(), "",
            List.of(), 1, 10, null);
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, noDeathPolicy)));
        var noProvider = new ModConfiguration.King(king.id(), false, null, king.model(), king.endpoint(), "",
            List.of(), 1, 10, "succession");
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, noProvider)));
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(
            new ModConfiguration(null, defaults.limits(), defaults.kings(), defaults.world())));
        var noScheme = new ModConfiguration.King(king.id(), false, king.provider(), king.model(), "api.example.com/v1", "",
            List.of(), 1, 10, "succession");
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, noScheme)));
        var noCommunication = new ModConfiguration.WorldRules(true, 64, true, true, null, List.of());
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(
            new ModConfiguration(defaults.rules(), defaults.limits(), defaults.kings(), noCommunication)));
    }

    @Test
    void primaryKingsGetTheSameCredentialAndArgvChecksAsFallbacks() {
        var defaults = ModConfiguration.defaults();
        var king = defaults.kings().getFirst();
        var pastedKey = new ModConfiguration.King(king.id(), false, "openai", "gpt", "https://api.example.com", "sk-abc123-secret",
            List.of(), 1, 10, "succession");
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, pastedKey)));
        var named = new ModConfiguration.King(king.id(), false, "openai", "gpt", "https://api.example.com", "OPENAI_API_KEY",
            List.of(), 1, 10, "succession");
        ModConfiguration.validate(withKing(defaults, named));
        var nullArgument = new ModConfiguration.King(king.id(), false, "cli", "local", "", "",
            Arrays.asList("model-cli", null), 1, 10, "succession");
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, nullArgument)));
        List<String> tooLong = new ArrayList<>();
        for (int i = 0; i <= ProviderBindings.MAX_CLI_ARGUMENTS; i++) tooLong.add("a" + i);
        var longArgv = new ModConfiguration.King(king.id(), false, "cli", "local", "", "", tooLong, 1, 10, "succession");
        assertThrows(IllegalArgumentException.class, () -> ModConfiguration.validate(withKing(defaults, longArgv)));
    }

    @Test
    void administratorGatesNeverUseTheLowestOperatorLevel() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> offenders = files.filter(path -> path.toString().endsWith(".java")).filter(path -> {
                try {
                    return Files.readString(path).contains("COMMANDS_MODERATOR");
                } catch (IOException unreadable) {
                    throw new IllegalStateException(unreadable);
                }
            }).toList();
            assertEquals(List.of(), offenders, "Admin commands and panel requests need COMMANDS_GAMEMASTER (level 2) or higher");
        }
    }

    /** Minecraft 26.4 refuses to load datapacks (the server stops at startup) when a command uses a lambda predicate. */
    @Test
    void commandPermissionsUseVanillaPredicates() throws IOException {
        var lambdaGate = java.util.regex.Pattern.compile("\\.requires\\(\\s*\\w+\\s*->");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> offenders = files.filter(path -> path.toString().endsWith(".java")).filter(path -> {
                try {
                    return lambdaGate.matcher(Files.readString(path)).find();
                } catch (IOException unreadable) {
                    throw new IllegalStateException(unreadable);
                }
            }).toList();
            assertEquals(List.of(), offenders, "Use Commands.hasPermission(new PermissionCheck.Require(...)) in requires()");
        }
    }

    private static ModConfiguration withKing(ModConfiguration base, ModConfiguration.King king) {
        return new ModConfiguration(base.rules(), base.limits(), List.of(king), base.world());
    }
}
