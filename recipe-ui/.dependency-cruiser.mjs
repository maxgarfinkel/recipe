// Frontend architecture rules (dependency-cruiser). `npm run arch` checks src/ against them; `make check` runs it.
// src/ had no violations when H7 added these rules, so there is no baseline: every rule is a hard gate.
//
// Folder roles:
//   app shell   main.tsx, App.tsx, Header.tsx         may import anything
//   features    recipe/ (incl. recipe/importing/), Ingredient/
//   shared      api.ts, apiHooks.ts, Types.ts, auth/, context/, hooks/, Unit/, testUtils/
// Allowed between features: recipe → Ingredient (the editor embeds the ingredient selector),
// recipe/importing → recipe (the preview form reuses the editor parts). Nothing else.

const TEST_FILE = '\\.test\\.tsx?$';
const SHELL = '^src/(main|App|Header)\\.tsx$';
const FEATURE = '^src/(recipe|Ingredient)/';
const SHARED = '^src/((api|apiHooks|Types)\\.ts$|(auth|context|hooks|Unit|testUtils)/)';

/** @type {import('dependency-cruiser').IConfiguration} */
export default {
    forbidden: [
        {
            name: 'no-circular',
            severity: 'error',
            comment: 'Modules must not depend on each other in a cycle.',
            from: {},
            to: { circular: true },
        },
        {
            name: 'shared-not-to-feature',
            severity: 'error',
            comment:
                'Shared code (api, hooks, auth, context, Unit, Types) must not import a feature folder or the app shell.',
            from: { path: SHARED },
            to: { path: [FEATURE, SHELL] },
        },
        {
            name: 'feature-not-to-shell',
            severity: 'error',
            comment: 'Feature folders must not import the app shell (main.tsx, App.tsx, Header.tsx).',
            from: { path: FEATURE },
            to: { path: SHELL },
        },
        {
            name: 'ingredient-not-to-recipe',
            severity: 'error',
            comment: 'Ingredient/ is used by recipe/, never the other way round.',
            from: { path: '^src/Ingredient/' },
            to: { path: '^src/recipe/' },
        },
        {
            name: 'recipe-not-to-importing',
            severity: 'error',
            comment: 'recipe/ must not import recipe/importing/; importing builds on recipe, not the reverse.',
            from: { path: '^src/recipe/', pathNot: '^src/recipe/importing/' },
            to: { path: '^src/recipe/importing/' },
        },
        {
            name: 'test-utils-only-in-tests',
            severity: 'error',
            comment: 'testUtils/ is for tests: only *.test.ts(x) files (and testUtils itself) may import it.',
            from: { pathNot: [TEST_FILE, '^src/testUtils/'] },
            to: { path: '^src/testUtils/' },
        },
        {
            name: 'no-test-files-in-production',
            severity: 'error',
            comment: 'Production code must not import a test file.',
            from: { pathNot: TEST_FILE },
            to: { path: TEST_FILE },
        },
        {
            name: 'auth0-only-in-auth',
            severity: 'error',
            comment: 'Components use useAppAuth() (auth/AppAuth.ts); only auth/ may import the Auth0 SDK.',
            from: { path: '^src/', pathNot: ['^src/auth/', TEST_FILE] },
            to: { path: '^node_modules/@auth0/' },
        },
        {
            name: 'no-dev-deps-in-production',
            severity: 'error',
            comment: 'Production code must not import a devDependency (test libraries, build tools).',
            from: { path: '^src/', pathNot: [TEST_FILE, '^src/testUtils/', '\\.d\\.ts$'] },
            to: { dependencyTypes: ['npm-dev'], dependencyTypesNot: ['type-only'] },
        },
        {
            name: 'not-to-unresolvable',
            severity: 'error',
            comment: 'Every import must resolve to a file or an installed package.',
            from: {},
            to: { couldNotResolve: true },
        },
    ],
    options: {
        doNotFollow: { path: 'node_modules' },
        tsPreCompilationDeps: true,
        tsConfig: { fileName: 'tsconfig.app.json' },
        enhancedResolveOptions: {
            exportsFields: ['exports'],
            conditionNames: ['import', 'require', 'node', 'default', 'types'],
            mainFields: ['module', 'main', 'types', 'typings'],
        },
        reporterOptions: {
            text: { highlightFocused: true },
        },
    },
};
