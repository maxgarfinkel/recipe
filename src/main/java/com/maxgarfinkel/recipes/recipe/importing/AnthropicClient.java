package com.maxgarfinkel.recipes.recipe.importing;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Sends a Messages API request. Which implementation is used depends on {@code anthropic.mode} (see
 * {@link AnthropicClientConfig}): the real API, a fixture replayer, or the real API with recording.
 */
public interface AnthropicClient {

    /** False when calls can't succeed (real mode with no API key); callers then skip the LLM. */
    boolean isConfigured();

    /** Sends {@code requestBody} as a Messages API request and returns the response message. */
    JsonNode sendMessages(AnthropicCall call, Object requestBody);
}
