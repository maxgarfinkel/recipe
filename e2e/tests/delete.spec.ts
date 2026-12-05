import {expect, test, toast, unique} from './fixtures';

test('delete a recipe after confirming, and cancel leaves it alone', async ({page, api}) => {
    const recipe = await api.createRecipe(unique('E2E delete me'));

    await page.goto(`/recipe/${recipe.id}`);
    await page.getByRole('button', {name: 'Delete'}).click();
    await expect(page.getByText(`Are you sure you want to delete “${recipe.name}”?`)).toBeVisible();
    await page.getByRole('button', {name: 'Cancel'}).click();
    await expect(page.getByText('Are you sure')).toBeHidden();
    expect(await api.recipeIds()).toContain(recipe.id);

    await page.getByRole('button', {name: 'Delete'}).click();
    await page.getByRole('button', {name: 'Delete', exact: true}).last().click();
    await expect(toast(page, 'Recipe deleted successfully!')).toBeVisible();
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('link', {name: /^Pasta al pomodoro/})).toBeVisible();
    await expect(page.getByRole('link', {name: new RegExp(`^${recipe.name}`)})).toHaveCount(0);
    expect(await api.recipeIds()).not.toContain(recipe.id);
});
