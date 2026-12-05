import {expect, ingredientLine, test, toast, unique} from './fixtures';

test('edit a recipe: name, servings and an ingredient quantity', async ({page, api}) => {
    const recipe = await api.createRecipe(unique('E2E edit me'));
    const renamed = unique('E2E edited');

    await page.goto(`/recipe/${recipe.id}`);
    await page.getByRole('link', {name: /Edit recipe/}).click();
    await expect(page.getByRole('heading', {name: 'Edit Recipe'})).toBeVisible();
    await expect(page.getByLabel('Recipe Name')).toHaveValue(recipe.name);

    await page.getByLabel('Recipe Name').fill(renamed);
    await page.getByLabel('Servings').fill('3');
    await page.getByRole('button', {name: 'Edit spaghetti'}).click();
    await page.locator('li input').fill('300');
    await page.getByRole('button', {name: 'Save', exact: true}).click();
    await expect(ingredientLine(page, 'spaghetti')).toContainText('300 g spaghetti');

    await page.getByRole('button', {name: 'Update Recipe'}).click();
    await expect(toast(page, 'Recipe updated successfully!')).toBeVisible();

    await page.goto(`/recipe/${recipe.id}`);
    await expect(page.getByRole('heading', {level: 1, name: renamed})).toBeVisible();
    await expect(page.getByText('3 servings')).toBeVisible();
    await expect(ingredientLine(page, 'spaghetti')).toHaveText('300 g spaghetti');
});
