import path from 'node:path';
import {expect, ingredientLine, test, toast, unique} from './fixtures';

// Import runs against the backend's Anthropic stub and fixture pages (src/main/resources/dev-fixtures/):
// no network, no API key, the same answer every time.

test('import from a URL with schema.org data, review and save', async ({page}) => {
    const name = unique('E2E imported pomodoro');

    await page.goto('/import-recipe');
    await page.getByLabel('Recipe URL').fill('http://recipes.test/pomodoro');
    await page.getByRole('button', {name: 'Import Recipe'}).click();

    await expect(page.getByRole('heading', {name: 'Review Imported Recipe'})).toBeVisible();
    await expect(page.getByLabel('Recipe Name')).toHaveValue('Pasta al pomodoro');
    await expect(page.getByLabel('Servings')).toHaveValue('4');
    await expect(ingredientLine(page, 'spaghetti')).toContainText('400 g spaghetti');
    await expect(page.getByRole('link', {name: 'http://recipes.test/pomodoro'})).toBeVisible();

    await page.getByLabel('Recipe Name').fill(name);
    await page.getByRole('button', {name: 'Save Recipe'}).click();

    await expect(toast(page, 'Recipe saved successfully!')).toBeVisible();
    await expect(page).toHaveURL(/\/recipe\/\d+$/);
    await expect(page.getByRole('heading', {level: 1, name})).toBeVisible();
    await expect(ingredientLine(page, 'spaghetti')).toHaveText('400 g spaghetti');
    await expect(page.getByRole('link', {name: 'http://recipes.test/pomodoro'})).toBeVisible();
});

test('import from a URL without schema.org data goes through the LLM extractor', async ({page}) => {
    await page.goto('/import-recipe');
    await page.getByLabel('Recipe URL').fill('http://recipes.test/flatbread');
    await page.getByRole('button', {name: 'Import Recipe'}).click();

    await expect(page.getByRole('heading', {name: 'Review Imported Recipe'})).toBeVisible();
    await expect(page.getByLabel('Recipe Name')).toHaveValue('Two-ingredient flatbreads');
    await expect(ingredientLine(page, 'self-raising flour')).toContainText('250 g');
});

test('import from a photo: pick, crop, review', async ({page}) => {
    await page.goto('/import-recipe');
    await page.getByRole('button', {name: 'From Photo'}).click();
    await page.locator('input[type="file"]').setInputFiles(path.join(import.meta.dirname, 'data', 'recipe-page.png'));

    const image = page.getByAltText('Recipe page');
    await expect(image).toBeVisible();
    // Drag out a crop: the Import button needs a finished crop.
    const box = (await image.boundingBox())!;
    await page.mouse.move(box.x + 10, box.y + 10);
    await page.mouse.down();
    await page.mouse.move(box.x + box.width - 10, box.y + box.height - 10, {steps: 5});
    await page.mouse.up();

    await page.getByRole('button', {name: 'Import Recipe'}).click();
    await expect(page.getByRole('heading', {name: 'Review Imported Recipe'})).toBeVisible();
    await expect(page.getByLabel('Recipe Name')).toHaveValue('Shakshuka');
    await expect(ingredientLine(page, 'tinned tomatoes')).toContainText('400 g');
});

test('a URL that cannot be fetched shows an error', async ({page}) => {
    await page.goto('/import-recipe');
    await page.getByLabel('Recipe URL').fill('http://recipes.test/no-such-page');
    await page.getByRole('button', {name: 'Import Recipe'}).click();
    await expect(page.getByRole('alert')).toHaveText(/Failed to import recipe/);
});
