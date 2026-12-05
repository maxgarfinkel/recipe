import {expect, ingredientLine, navigateByMenu, test} from './fixtures';

// Read-only checks against the seed data (scripts/dev/seed.sql).

test('the recipe list shows the seeded recipes, sorted by name', async ({page}) => {
    await page.goto('/');
    await expect(page.getByRole('heading', {name: 'Recipes'})).toBeVisible();
    for (const name of ['Pasta al pomodoro', 'Spaghetti aglio e olio', 'Tomato soup']) {
        await expect(page.getByRole('link', {name: new RegExp(`^${name}`)})).toBeVisible();
    }
    const pasta = page.getByRole('link', {name: /^Pasta al pomodoro/});
    await expect(pasta).toContainText('4 servings · 6 ingredients');
    const names = await page.locator('a[href^="/recipe/"] span.font-medium').allInnerTexts();
    expect(names).toEqual([...names].sort((a, b) => a.localeCompare(b)));
});

test('a recipe page shows ingredients and method, and scales quantities with servings', async ({page}) => {
    await page.goto('/');
    await page.getByRole('link', {name: /^Pasta al pomodoro/}).click();

    await expect(page).toHaveURL(/\/recipe\/\d+$/);
    await expect(page.getByRole('heading', {level: 1, name: 'Pasta al pomodoro'})).toBeVisible();
    await expect(page.getByText('4 servings')).toBeVisible();
    await expect(ingredientLine(page, 'spaghetti')).toHaveText('400 g spaghetti');
    await expect(page.getByRole('heading', {name: 'Method'})).toBeVisible();

    await page.getByRole('button', {name: '+'}).click();
    await expect(page.getByText('5 servings')).toBeVisible();
    await expect(ingredientLine(page, 'spaghetti')).toHaveText('500 g spaghetti');

    await page.getByRole('link', {name: /All recipes/}).click();
    await expect(page).toHaveURL(/\/$/);
});

test('deep links load straight into a page, and the header menu navigates', async ({page}) => {
    await page.goto('/manage-ingredients');
    await expect(page.getByRole('heading', {name: 'Manage Ingredients'})).toBeVisible();

    await navigateByMenu(page, 'Import recipe');
    await expect(page.getByRole('heading', {name: 'Import Recipe'})).toBeVisible();

    await navigateByMenu(page, 'Add recipe');
    await expect(page.getByRole('heading', {name: 'New Recipe'})).toBeVisible();

    await navigateByMenu(page, 'Home');
    await expect(page.getByRole('heading', {name: 'Recipes'})).toBeVisible();
});
