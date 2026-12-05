package com.maxgarfinkel.recipes.devauth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Dev-only login bypass. Under the {@code dev} or {@code e2e} profile the app accepts the fixed bearer token
 * {@link DevJwtDecoder#TOKEN} as the user {@link DevJwtDecoder#SUBJECT}, so it can be used with no Auth0 account.
 * The frontend sends that token when built or served with {@code VITE_AUTH_MODE=dev}.
 * <p>
 * Defining a {@code JwtDecoder} bean makes Spring Boot skip its Auth0 decoder, so under these profiles real Auth0
 * tokens are rejected. {@link DevAuthGuard} stops startup if the bypass is active outside these profiles or
 * against a non-local database.
 */
@Configuration
@Profile({DevAuthConfig.DEV_PROFILE, DevAuthConfig.E2E_PROFILE})
public class DevAuthConfig {

    public static final String DEV_PROFILE = "dev";
    public static final String E2E_PROFILE = "e2e";

    @Bean
    DevJwtDecoder devJwtDecoder() {
        return new DevJwtDecoder();
    }
}
