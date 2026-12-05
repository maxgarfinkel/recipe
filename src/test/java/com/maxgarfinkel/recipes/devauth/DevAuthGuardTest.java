package com.maxgarfinkel.recipes.devauth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class DevAuthGuardTest {

    private static final String LOCAL_DB = "spring.datasource.url=jdbc:postgresql://localhost:5432/mydatabase";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(DevAuthConfig.class, DevAuthGuard.class);

    @Test
    void withoutProfileTheBypassIsNotRegistered() {
        runner.withPropertyValues(LOCAL_DB)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(DevJwtDecoder.class);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "e2e"})
    void profileWithLocalDatabaseRegistersTheBypass(String profile) {
        runner.withPropertyValues(LOCAL_DB, "spring.profiles.active=" + profile)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(DevJwtDecoder.class);
                });
    }

    @Test
    void profileWithProductionDatabaseFailsStartup() {
        runner.withPropertyValues("spring.profiles.active=dev",
                        "spring.datasource.url=jdbc:postgresql://db:5432/mydatabase")
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .hasMessageContaining("non-local database"));
    }

    @Test
    void bypassRegisteredWithoutProfileFailsStartup() {
        new ApplicationContextRunner()
                .withUserConfiguration(DevAuthGuard.class)
                .withBean(DevJwtDecoder.class)
                .withPropertyValues(LOCAL_DB)
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .hasMessageContaining("profile is active"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://localhost:5432/mydatabase",
            "jdbc:postgresql://127.0.0.1/mydatabase",
            "jdbc:postgresql://[::1]:5432/mydatabase",
            "jdbc:postgresql://LOCALHOST:15432/e2e?sslmode=disable",
    })
    void localUrls(String url) {
        assertThat(DevAuthGuard.isLocalDatasource(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://db:5432/mydatabase",
            "jdbc:postgresql://recipes.example.com:5432/mydatabase",
            "jdbc:postgresql://localhost.example.com/mydatabase",
            "jdbc:postgresql://10.0.0.5/mydatabase",
            "not-a-url",
    })
    void nonLocalUrls(String url) {
        assertThat(DevAuthGuard.isLocalDatasource(url)).isFalse();
    }

    @Test
    void missingUrlIsNotLocal() {
        assertThat(DevAuthGuard.isLocalDatasource(null)).isFalse();
    }
}
