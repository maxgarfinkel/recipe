package com.maxgarfinkel.recipes;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The fixed parts of the OpenAPI description springdoc builds from the controllers. The description is committed as
 * {@code openapi.json} (regenerate with {@code make api}); {@code OpenApiSpecTest} fails when it is stale.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearer";

    @Bean
    OpenAPI recipesOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Recipes API").version("v1"))
                // A fixed server, so the description doesn't depend on the host or port it was generated on.
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")))
                .security(List.of(new SecurityRequirement().addList(BEARER)));
    }
}
