package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** The real HTTP client against a local server standing in for the Anthropic API: no network, no cost. */
class HttpAnthropicClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AnthropicCall call = AnthropicCall.ingredientRefinement("[\"1 egg\"]");
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<Map<String, String>> requestHeaders = new AtomicReference<>();
    private HttpServer server;
    private int status;
    private String responseBody = "";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            requestHeaders.set(Map.of(
                    "x-api-key", exchange.getRequestHeaders().getFirst("x-api-key"),
                    "anthropic-version", exchange.getRequestHeaders().getFirst("anthropic-version"),
                    "content-type", exchange.getRequestHeaders().getFirst("content-type")));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private HttpAnthropicClient client(String apiKey) {
        String url = "http://" + server.getAddress().getHostString() + ":"
                + server.getAddress().getPort() + "/v1/messages";
        return new HttpAnthropicClient(RestClient.builder(), objectMapper, apiKey, url);
    }

    private void respond(int status, String body) {
        this.status = status;
        this.responseBody = body;
    }

    @Test
    void isConfiguredOnlyWithANonBlankKey() {
        assertThat(client("sk-test").isConfigured()).isTrue();
        assertThat(client("").isConfigured()).isFalse();
        assertThat(client("  ").isConfigured()).isFalse();
    }

    @Test
    void postsTheBodyWithTheKeyAndVersionAndReturnsTheParsedResponse() throws Exception {
        respond(200, "{\"content\": [{\"type\": \"text\", \"text\": \"[]\"}]}");

        JsonNode result = client("sk-test").sendMessages(call, Map.of("model", "m", "max_tokens", 10));

        assertThat(result.path("content").get(0).path("text").asText()).isEqualTo("[]");
        assertThat(objectMapper.readTree(requestBody.get()))
                .isEqualTo(objectMapper.readTree("{\"model\": \"m\", \"max_tokens\": 10}"));
        assertThat(requestHeaders.get())
                .containsEntry("x-api-key", "sk-test")
                .containsEntry("anthropic-version", "2023-06-01")
                .containsEntry("content-type", "application/json");
    }

    @Test
    void authenticationFailureIsReported() {
        respond(401, "{\"error\": {\"type\": \"authentication_error\"}}");

        assertThatThrownBy(() -> client("bad").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageContaining("Authentication failed");
    }

    @Test
    void forbiddenIsReportedAsAuthenticationFailure() {
        respond(403, "{}");

        assertThatThrownBy(() -> client("bad").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageContaining("Authentication failed");
    }

    @Test
    void rateLimitIsReported() {
        respond(429, "{}");

        assertThatThrownBy(() -> client("sk-test").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessage("Rate limit exceeded");
    }

    @Test
    void serverErrorIsReported() {
        respond(529, "{}");

        assertThatThrownBy(() -> client("sk-test").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageContaining("Server error");
    }

    @Test
    void otherClientErrorsAndUnparseableResponsesAreWrapped() {
        respond(400, "{}");
        assertThatThrownBy(() -> client("sk-test").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageStartingWith("Anthropic API call failed");

        respond(200, "not json");
        assertThatThrownBy(() -> client("sk-test").sendMessages(call, Map.of()))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageStartingWith("Anthropic API call failed");
    }
}
