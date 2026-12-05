package com.maxgarfinkel.recipes.devauth;

import static org.assertj.core.api.Assertions.assertThat;

import com.maxgarfinkel.recipes.DatabaseCleaner;
import com.maxgarfinkel.recipes.PostgresTest;
import com.maxgarfinkel.recipes.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

/** The whole app under the dev profile, with no Auth0 configuration: the dev token works end to end. */
@PostgresTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class DevAuthIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AppUserRepository appUserRepository;

    private RestClient client;

    @BeforeEach
    void setUp() {
        DatabaseCleaner.clean(jdbcTemplate);
        client = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void devTokenReachesTheApiAndCreatesTheDevUser() {
        HttpStatusCode status = client.get()
                .uri("/api/v1/unit/")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + DevJwtDecoder.TOKEN)
                .retrieve()
                .toBodilessEntity()
                .getStatusCode();

        assertThat(status.value()).isEqualTo(200);
        assertThat(appUserRepository.findBySub(DevJwtDecoder.SUBJECT)).isPresent();
    }

    @Test
    void otherTokensAreRejected() {
        HttpStatusCode status = client.get()
                .uri("/api/v1/unit/")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-the-dev-token")
                .exchange((request, response) -> response.getStatusCode());

        assertThat(status.value()).isEqualTo(401);
    }
}
