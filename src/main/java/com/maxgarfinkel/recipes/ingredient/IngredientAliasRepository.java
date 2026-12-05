package com.maxgarfinkel.recipes.ingredient;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IngredientAliasRepository extends JpaRepository<IngredientAlias, Long> {
    Optional<IngredientAlias> findByAliasText(String aliasText);

    List<IngredientAlias> findByIngredientId(Long ingredientId);
}
