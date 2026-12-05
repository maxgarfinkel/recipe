import {Page} from '@playwright/test';
import {expect, test, toast, unique} from './fixtures';

/** The row whose name field holds `name`, pinned by position so it stays the same row while the name is edited. */
async function ingredientRow(page: Page, name: string) {
    const rows = page.locator('div.border-b').filter({has: page.locator('input')});
    await expect(rows.locator('input').filter({visible: true}).first()).toBeVisible();
    const index = await rows.evaluateAll(
        (elements, wanted) => elements.findIndex(e => e.querySelector('input')?.value === wanted), name);
    expect(index, `no ingredient row named "${name}"`).toBeGreaterThanOrEqual(0);
    return rows.nth(index);
}

test('manage ingredients: rename, change the default unit, view and delete an alias', async ({page, api}) => {
    const units = await api.units();
    const gram = units.find(u => u.name === 'Gram')!;
    // Starts with "a" so it sorts onto the first page.
    const ingredient = await api.createIngredient(unique('a e2e ingredient'), gram);
    const alias = unique('e2e alias text');
    await api.createAlias(alias, ingredient);
    const renamed = unique('a e2e renamed');

    await page.goto('/manage-ingredients');
    await expect(page.getByRole('heading', {name: 'Manage Ingredients'})).toBeVisible();
    // Seeded ingredients are listed (each name is an editable field).
    await ingredientRow(page, 'spaghetti');

    const row = await ingredientRow(page, ingredient.name);
    await row.locator('input').fill(renamed);
    await row.locator('select').selectOption({label: 'Kilogram'});
    await row.getByRole('button', {name: 'Save'}).click();
    await expect(toast(page, 'Ingredient saved')).toBeVisible();

    await page.reload();
    const saved = await ingredientRow(page, renamed);
    await expect(saved.locator('select')).toHaveValue(String(units.find(u => u.name === 'Kilogram')!.id));

    await saved.getByRole('button', {name: 'Expand aliases'}).click();
    await expect(page.getByText(alias)).toBeVisible();
    await page.getByText(alias).locator('..').getByRole('button', {name: 'Delete'}).click();
    await expect(toast(page, 'Alias deleted')).toBeVisible();
    await expect(page.getByText('No aliases.')).toBeVisible();

    expect((await api.ingredient(renamed)).defaultUnit.name).toBe('Kilogram');
});
