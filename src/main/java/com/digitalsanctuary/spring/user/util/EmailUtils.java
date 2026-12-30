package com.digitalsanctuary.spring.user.util;

import java.util.Locale;
import java.util.function.Function;

/**
 * Shared handling of email addresses used as account identifiers.
 *
 * <p>
 * The framework stores emails trimmed and in lowercase. Applications that write {@code user_account} rows themselves may
 * hold other spellings. Login, the failed-attempt counter, passkey lookups, and {@code UserService.findUserByEmail} find
 * both. Registration and OAuth2/OIDC login use only the normalized form.
 * </p>
 * <ul>
 * <li>{@link #normalize(String)} - the form in which the framework stores an email</li>
 * <li>{@link #findExactThenNormalized(String, Function)} - look up an account by the exact email, then by the normalized one</li>
 * </ul>
 *
 * <p>
 * This class is internal to the framework and is not part of its supported public API.
 * </p>
 */
public final class EmailUtils {

    private EmailUtils() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Returns the form in which the framework stores an email: trimmed and in lowercase. The result does not depend on the
     * JVM default locale (under a Turkish locale, {@code toLowerCase()} would map {@code I} to a dotless {@code ı}).
     *
     * @param email the email address, may be {@code null}
     * @return the normalized email, or {@code null} if the given email is {@code null}
     */
    public static String normalize(final String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Runs a lookup with the email exactly as given and, only if that finds nothing, with the normalized email.
     *
     * <p>
     * The login lookup and the failed-attempt counter must both use this method. If they resolved a submitted email
     * differently, password guesses against an account could go uncounted and never lock it.
     * </p>
     *
     * @param <T> the lookup result type
     * @param email the email address as submitted, may be {@code null}
     * @param lookup the lookup to run, returning {@code null} when it finds nothing
     * @return the first non-null lookup result, or {@code null} if neither spelling is found
     */
    public static <T> T findExactThenNormalized(final String email, final Function<String, T> lookup) {
        T found = lookup.apply(email);
        if (found != null) {
            return found;
        }
        String normalized = normalize(email);
        return normalized == null || normalized.equals(email) ? null : lookup.apply(normalized);
    }
}
