import {APIRequestContext, expect, Page, test as base} from '@playwright/test';

/** The token the backend accepts under its `dev` and `e2e` profiles (devauth/DevJwtDecoder). */
const DEV_TOKEN = 'dev-token';

export interface Unit {
    id: number;
    name: string;
    abbreviation: string;
}

export interface Ingredient {
    id: number;
    name: string;
    defaultUnit: Unit;
}

export interface Recipe {
    id: number;
    name: string;
    servings: number;
    method: string;
    sourceUrl?: string | null;
    ingredientQuantities: { id: number; quantity: number; ingredient: Ingredient; unit: Unit }[];
}

/** Calls the backend's API (through the UI's /api proxy) as the dev user, to set up and check data. */
export class Api {
    constructor(private readonly request: APIRequestContext) {}

    private async json<T>(response: Awaited<ReturnType<APIRequestContext['get']>>): Promise<T> {
        const body = await response.text();
        expect(response.ok(), `${response.url()} → ${response.status()} ${body}`).toBe(true);
        return (body ? JSON.parse(body) : undefined) as T;
    }

    async ingredient(name: string): Promise<Ingredient> {
        const all = await this.json<Ingredient[]>(await this.request.get('/api/v1/ingredient/'));
        const found = all.find(i => i.name === name);
        if (!found) throw new Error(`No ingredient "${name}" (is the seed data loaded?)`);
        return found;
    }

    async units(): Promise<Unit[]> {
        return this.json<Unit[]>(await this.request.get('/api/v1/unit/'));
    }

    async createIngredient(name: string, defaultUnit: Unit): Promise<Ingredient> {
        return this.json<Ingredient>(await this.request.post('/api/v1/ingredient/', {data: {name, defaultUnit}}));
    }

    async createAlias(aliasText: string, ingredient: Ingredient): Promise<void> {
        await this.json(await this.request.post('/api/v1/ingredient-alias/', {
            data: {aliasText, ingredientId: ingredient.id, unitId: ingredient.defaultUnit.id},
        }));
    }

    /** A recipe with one ingredient: 200 g of the seeded spaghetti. */
    async createRecipe(name: string): Promise<Recipe> {
        const spaghetti = await this.ingredient('spaghetti');
        return this.json<Recipe>(await this.request.post('/api/v1/recipe/', {
            data: {
                name,
                servings: 2,
                method: 'Boil the pasta.',
                ingredientQuantities: [{quantity: 200, ingredient: spaghetti, unit: spaghetti.defaultUnit}],
            },
        }));
    }

    async recipeIds(): Promise<number[]> {
        return (await this.json<Recipe[]>(await this.request.get('/api/v1/recipe/'))).map(r => r.id);
    }
}

/**
 * A name no earlier run has used, so a test can also run again against a long-lived stack (e.g. `make up`).
 * `make e2e` starts from a fresh database each time, so results don't depend on it.
 */
export function unique(name: string): string {
    return `${name} ${Date.now().toString(36)}`;
}

/** Opens the header menu and follows one of its links. */
export async function navigateByMenu(page: Page, link: string): Promise<void> {
    await page.locator('header .cursor-pointer').first().click();
    await page.getByRole('link', {name: link, exact: true}).click();
}

/** A line in a recipe's ingredient list (not the method's lists). */
export function ingredientLine(page: Page, text: string) {
    return page.getByRole('heading', {name: 'Ingredients'}).locator('..').getByRole('listitem').filter({hasText: text});
}

/** The toast the app shows after an action. */
export function toast(page: Page, text: string | RegExp) {
    return page.locator('.fixed.bottom-6.right-6').filter({hasText: text});
}

export const test = base.extend<{ api: Api; failOnAppErrors: void }>({
    // Its own request context: the browser gets no extra header, so the UI must send the token itself.
    api: async ({playwright, baseURL}, use) => {
        const request = await playwright.request.newContext({
            baseURL,
            extraHTTPHeaders: {Authorization: `Bearer ${DEV_TOKEN}`},
        });
        await use(new Api(request));
        await request.dispose();
    },

    // Fails the test, even if its assertions pass, on: an uncaught page error; a console error; a 5xx from the API;
    // any failed request for a page or asset. API 4xx answers are left to the tests (some are the expected outcome);
    // the browser's console line for them ("Failed to load resource") is ignored for that reason.
    failOnAppErrors: [async ({page}, use) => {
        const problems: string[] = [];
        page.on('pageerror', error => problems.push(`page error: ${error.message}`));
        page.on('console', message => {
            if (message.type() === 'error' && !message.text().startsWith('Failed to load resource')) {
                problems.push(`console error: ${message.text()}`);
            }
        });
        page.on('response', response => {
            const isApi = new URL(response.url()).pathname.startsWith('/api/');
            if (response.status() >= (isApi ? 500 : 400)) {
                problems.push(`${response.request().method()} ${response.url()} → ${response.status()}`);
            }
        });
        await use();
        expect(problems, 'errors in the app while the test ran').toEqual([]);
    }, {auto: true}],
});

export {expect};
