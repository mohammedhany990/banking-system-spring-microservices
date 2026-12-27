package com.bankingsystem.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Reads a secret a service cannot start without.
 *
 * The value is taken from the environment when it is set there, and otherwise from the file the
 * docker compose stack generates on its first start. A value that this repository publishes is
 * refused even when it is long enough: a secret everybody can read protects nothing, because
 * whoever holds it can sign a token every service will believe.
 */
public final class ServiceSecret {

    /** Where compose puts the secrets it generates. */
    private static final Path DIRECTORY = Path.of(
            System.getenv().getOrDefault("BANKING_SECRETS_DIR", "/run/banking-secrets"));

    /** Values that live in .env.example or in this repository, and therefore in everyone's hands. */
    private static final Set<String> PUBLISHED_VALUES = Set.of(
            "banking-dev-mode-insecure-secret-key-0123456789abcdef",
            "banking-internal-dev-token",
            "local-internal-notification-token",
            "change-me-strong-password",
            "change-me-redis-password",
            "generate-a-private-random-value");

    private static final String EXAMPLE_PREFIX = "change-me";

    private ServiceSecret() {
    }

    /**
     * @param name          the environment variable the value is read from, also the file name
     *                      compose generates, in lower case
     * @param configured    the value the application already resolved, possibly empty
     * @param minimumLength how many characters the secret needs to be worth anything
     */
    public static String require(String name, String configured, int minimumLength) {
        String value = configured == null ? "" : configured.trim();
        String origin = name + " in the environment";
        if (value.isEmpty()) {
            Path file = DIRECTORY.resolve(name.toLowerCase(Locale.ROOT));
            if (Files.isReadable(file)) {
                value = read(file);
                origin = file.toString();
            }
        }
        if (value.isEmpty()) {
            throw new IllegalStateException(name + " is not set. The services sign and verify with it, "
                    + "so they will not start without it. Set it in the environment, or run the docker "
                    + "compose stack, which generates one on first start and keeps it in the "
                    + "banking-secrets volume.");
        }
        if (value.startsWith(EXAMPLE_PREFIX) || PUBLISHED_VALUES.contains(value)) {
            throw new IllegalStateException(origin + " holds a value this repository publishes, so anyone "
                    + "can read it and sign a token the bank will believe. Generate a real one with "
                    + "openssl rand -hex 32, or leave it empty and let compose generate one.");
        }
        if (value.length() < minimumLength) {
            throw new IllegalStateException(origin + " is shorter than " + minimumLength
                    + " characters, which is not enough for a secret. Generate one with openssl rand -hex 32.");
        }
        return value;
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the secret in " + file, e);
        }
    }
}
