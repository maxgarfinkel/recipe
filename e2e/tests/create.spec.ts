import {expect, ingredientLine, navigateByMenu, test, toast, unique} from './fixtures';

test('create a recipe with an existing and a new ingredient', async ({page, api}) => {
    const name = unique('E2E shakshuka');
    const newIngredient = unique('e2e smoked paprika');

    await page.goto('/');
    await navigateByMenu(page, 'Add recipe');
    await expect(page.getByRole('heading', {name: 'New Recipe'})).toBeVisible();

    await page.getByLabel('Recipe Name').fill(name);
    await page.getByLabel('Servings').fill('2');

    // An existing ingredient: search, pick it, give a quantity.
    const search = page.getByPlaceholder('search for ingredients');
    await search.fill('egg');
    await page.getByText('egg', {exact: true}).click();
    await page.getByPlaceholder('qty').fill('4');
    await page.getByRole('button', {name: 'Add', exact: true}).click();
    await expect(ingredientLine(page, 'egg')).toContainText('4');

    // A new ingredient: no match, so Add opens the new-ingredient dialog.
    await search.fill(newIngredient);
    await page.getByPlaceholder('qty').fill('1');
    await page.getByRole('button', {name: 'Add', exact: true}).click();
    await expect(page.getByText('New Ingredient')).toBeVisible();
    await page.locator('select').last().selectOption({label: 'Teaspoon'});
    await page.getByRole('button', {name: 'Add Ingredient'}).click();
    await expect(ingredientLine(page, newIngredient)).toBeVisible();

    const method = page.locator('[contenteditable="true"]');
    await method.click();
    await method.pressSequentially('Crack the eggs into the sauce.');

    await page.getByRole('button', {name: 'Save Recipe'}).click();
    await expect(toast(page, 'Recipe saved successfully!')).toBeVisible();

    // Saved: in the list, and its page shows what was entered.
    await navigateByMenu(page, 'Home');
    await page.getByRole('link', {name: new RegExp(`^${name}`)}).click();
    await expect(page.getByRole('heading', {level: 1, name})).toBeVisible();
    await expect(page.getByText('2 servings')).toBeVisible();
    await expect(ingredientLine(page, 'egg')).toHaveText('4 egg');
    await expect(ingredientLine(page, newIngredient)).toBeVisible();
    await expect(page.getByText('Crack the eggs into the sauce.')).toBeVisible();

    expect((await api.ingredient(newIngredient)).defaultUnit.name).toBe('Teaspoon');
});
