package com.maxgarfinkel.recipes.recipe;

import java.util.List;
import lombok.Data;

@Data
public class RecipeDto {
    private final Long id;
    private final String name;
    private final String method;
    private final Integer servings;
    private final List<IngredientQuantityDto> ingredientQuantities;
    private final String sourceUrl;
}
