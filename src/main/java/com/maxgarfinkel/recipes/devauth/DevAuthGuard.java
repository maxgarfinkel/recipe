package com.maxgarfinkel.recipes.devauth;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Always active. Fails startup if the dev auth bypass ({@link DevJwtDecoder}) is registered and either
 * <ul>
 *     <li>neither the {@code dev} nor the {@code e2e} profile is active, or</li>
 *     <li>the datasource is not on this machine (localhost), which would let anyone into a real database.</li>
 * </ul>
 */
@Component
public class DevAuthGuard {

    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

    public DevAuthGuard(ObjectProvider<DevJwtDecoder> devJwtDecoder, Environment environment) {
        if (devJwtDecoder.getIfAvailable() == null) {
            return;
        }
        if (!environment.acceptsProfiles(Profiles.of(DevAuthConfig.DEV_PROFILE, DevAuthConfig.E2E_PROFILE))) {
            throw new IllegalStateException("Dev auth bypass is registered but neither the '"
                    + DevAuthConfig.DEV_PROFILE + "' nor the '" + DevAuthConfig.E2E_PROFILE + "' profile is active");
        }
        String url = environment.getProperty("spring.datasource.url");
        if (!isLocalDatasource(url)) {
            throw new IllegalStateException("Dev auth bypass refuses to start against a non-local database: " + url
                    + ". Use it only with a database on localhost.");
        }
    }

    /** True for a JDBC URL whose host is this machine, e.g. {@code jdbc:postgresql://localhost:5432/db}. */
    static boolean isLocalDatasource(String jdbcUrl) {
        if (jdbcUrl == null) {
            return false;
        }
        int start = jdbcUrl.indexOf("://");
        if (start < 0) {
            return false;
        }
        String rest = jdbcUrl.substring(start + 3);
        int end = rest.startsWith("[") ? rest.indexOf(']') + 1 : indexOfAny(rest, ":/?,");
        String host = end <= 0 ? rest : rest.substring(0, end);
        return LOCAL_HOSTS.contains(host.toLowerCase());
    }

    private static int indexOfAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return i;
            }
        }
        return s.length();
    }
}
