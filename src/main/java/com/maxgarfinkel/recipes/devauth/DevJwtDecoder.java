package com.maxgarfinkel.recipes.devauth;

import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Accepts only {@link #TOKEN}, as the dev user. Registered by {@link DevAuthConfig}; never in production. */
public class DevJwtDecoder implements JwtDecoder {

    public static final String TOKEN = "dev-token";
    public static final String SUBJECT = "dev-user";
    public static final String NAME = "Dev User";

    @Override
    public Jwt decode(String token) {
        if (!TOKEN.equals(token)) {
            throw new BadJwtException("Dev auth bypass is active: only the dev token is accepted");
        }
        Instant now = Instant.now();
        return Jwt.withTokenValue(token)
                .header("alg", "none")
                .subject(SUBJECT)
                .claim("name", NAME)
                .issuedAt(now)
                .expiresAt(now.plus(1, ChronoUnit.HOURS))
                .build();
    }
}
