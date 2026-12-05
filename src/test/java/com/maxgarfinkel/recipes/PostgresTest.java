package com.maxgarfinkel.recipes;

import org.junit.jupiter.api.Tag;
import org.springframework.test.context.ContextConfiguration;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Spring test class that needs Postgres. It runs against the shared Testcontainers database
 * ({@link TestDatabase}), never a real one, and only under {@code ./gradlew integrationTest} / {@code make test}.
 * Clean state between tests with {@link DatabaseCleaner}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@Tag("db")
@ContextConfiguration(initializers = TestDatabase.Initializer.class)
public @interface PostgresTest {
}
