package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

class AnthropicClientConfigTest {

    private AnthropicClient create(String mode, String... profiles) throws Exception {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return new AnthropicClientConfig()
                .anthropicClient(
                        mode,
                        "",
                        "classpath*:dev-fixtures/anthropic/*.json",
                        "build/anthropic-recordings",
                        RestClient.builder(),
                        new ObjectMapper(),
                        new PathMatchingResourcePatternResolver(),
                        environment);
    }

    @Test
    void realModeUsesTheApi() throws Exception {
        assertThat(create("real")).isInstanceOf(HttpAnthropicClient.class);
        assertThat(create("real", "dev")).isInstanceOf(HttpAnthropicClient.class);
    }

    @Test
    void stubAndRecordWorkUnderDevAndE2e() throws Exception {
        assertThat(create("stub", "dev")).isInstanceOf(StubAnthropicClient.class);
        assertThat(create("STUB", "e2e")).isInstanceOf(StubAnthropicClient.class);
        assertThat(create("record", "dev")).isInstanceOf(RecordingAnthropicClient.class);
    }

    @Test
    void stubAndRecordAreRefusedOutsideDevAndE2e() {
        assertThatThrownBy(() -> create("stub"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only allowed under the 'dev' or 'e2e' profile");
        assertThatThrownBy(() -> create("record", "prod")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unknownModeFails() {
        assertThatThrownBy(() -> create("fake", "dev")).hasMessageContaining("Unknown anthropic.mode 'fake'");
    }
}
