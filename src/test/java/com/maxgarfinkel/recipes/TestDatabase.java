package com.maxgarfinkel.recipes;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The one Postgres container for this test JVM. Started on first use, removed by Testcontainers when the JVM exits.
 * Use it through {@link PostgresTest}, not directly.
 */
public final class TestDatabase {

    /** Must match the db image in compose.prod.yaml; {@code TestDatabaseImageTest} checks that it does. */
    public static final String IMAGE = "postgres:16-alpine";

    private static PostgreSQLContainer<?> container;

    private TestDatabase() {}

    public static synchronized PostgreSQLContainer<?> container() {
        if (container == null) {
            PostgreSQLContainer<?> c = new PostgreSQLContainer<>(DockerImageName.parse(IMAGE));
            try {
                c.start();
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        "Could not start the test Postgres container. DB-backed tests need a running Docker daemon: "
                                + "start Docker and retry. (`make check` runs only the tests that need no Docker.)",
                        e);
            }
            container = c;
        }
        return container;
    }

    /** Points the Spring datasource at the container. Wired in by {@link PostgresTest}. */
    public static class Initializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            PostgreSQLContainer<?> c = container();
            TestPropertyValues.of(
                            "spring.datasource.url=" + c.getJdbcUrl(),
                            "spring.datasource.username=" + c.getUsername(),
                            "spring.datasource.password=" + c.getPassword())
                    .applyTo(context.getEnvironment());
        }
    }
}
