package com.maxgarfinkel.recipes.recipe.importing;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * What an Anthropic request is for, and the variable input it carries (the page text, the ingredient list, or the
 * SHA-256 of the image). The HTTP client ignores it; {@link StubAnthropicClient} uses it to pick a fixture and
 * {@link RecordingAnthropicClient} writes it into the fixtures it records.
 */
public record AnthropicCall(Purpose purpose, String input) {

    public enum Purpose {
        /** Whole page text to a recipe ({@link LlmExtractor}). */
        TEXT_EXTRACTION,
        /** schema.org ingredient lines to structured lines ({@link LlmIngredientRefiner}). */
        INGREDIENT_REFINEMENT,
        /** Photo to a recipe ({@link VisionRecipeExtractor}). */
        VISION_EXTRACTION
    }

    public static AnthropicCall textExtraction(String text) {
        return new AnthropicCall(Purpose.TEXT_EXTRACTION, text);
    }

    public static AnthropicCall ingredientRefinement(String ingredientsJson) {
        return new AnthropicCall(Purpose.INGREDIENT_REFINEMENT, ingredientsJson);
    }

    /** The input is the image's SHA-256 in lower-case hex, so a fixture can match one exact image. */
    public static AnthropicCall visionExtraction(byte[] imageBytes) {
        return new AnthropicCall(Purpose.VISION_EXTRACTION, sha256Hex(imageBytes));
    }

    static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sha256Hex(String text) {
        return sha256Hex(text.getBytes(StandardCharsets.UTF_8));
    }
}
