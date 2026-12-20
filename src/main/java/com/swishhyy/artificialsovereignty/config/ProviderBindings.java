package com.swishhyy.artificialsovereignty.config;

import java.util.List;

/** Validation shared by primary King providers (config.json) and fallbacks (providers.json). */
public final class ProviderBindings {
    public static final int MAX_CLI_ARGUMENTS = 32;
    private static final String ENVIRONMENT_VARIABLE_NAME = "[A-Za-z_][A-Za-z0-9_]{0,127}";

    private ProviderBindings() {}

    /** Empty means no key; anything else must look like a variable name, which also catches a pasted key. */
    public static void requireEnvironmentVariableName(String name) {
        if (name != null && !name.isEmpty() && !name.matches(ENVIRONMENT_VARIABLE_NAME))
            throw new IllegalArgumentException("apiKeyEnvironmentVariable must be the NAME of an environment variable (for example OPENAI_API_KEY), never the key itself");
    }

    /** An administrator-written argv: 1 to 32 non-empty arguments, never interpreted by a shell. */
    public static void requireCliCommand(List<String> command) {
        if (command == null || command.isEmpty() || command.size() > MAX_CLI_ARGUMENTS
                || command.stream().anyMatch(argument -> argument == null || argument.isEmpty()))
            throw new IllegalArgumentException("A CLI provider needs an administrator-configured cliCommand of 1-"
                + MAX_CLI_ARGUMENTS + " non-empty arguments");
    }
}
