// ESLint: `npm run lint` (in `make check`). Type-aware: typescript-eslint's strictTypeChecked reads the TS projects.
// Hits that existed when H8 added these rules are recorded in eslint-suppressions.json (ESLint bulk suppressions) and
// cleared by V1. New hits fail; warnings fail too (--max-warnings 0), so every rule here is set to error.
import js from '@eslint/js';
import vitest from '@vitest/eslint-plugin';
import prettier from 'eslint-config-prettier';
import jsxA11y from 'eslint-plugin-jsx-a11y';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import testingLibrary from 'eslint-plugin-testing-library';
import globals from 'globals';
import tseslint from 'typescript-eslint';

export default tseslint.config(
    { ignores: ['dist', 'coverage', 'src/generated'] },
    {
        extends: [js.configs.recommended, ...tseslint.configs.strictTypeChecked, jsxA11y.flatConfigs.recommended],
        files: ['**/*.{ts,tsx}'],
        languageOptions: {
            ecmaVersion: 2020,
            globals: globals.browser,
            parserOptions: {
                projectService: true,
                tsconfigRootDir: import.meta.dirname,
            },
        },
        plugins: {
            'react-hooks': reactHooks,
            'react-refresh': reactRefresh,
        },
        rules: {
            ...reactHooks.configs.recommended.rules,
            'react-refresh/only-export-components': ['error', { allowConstantExport: true }],
        },
    },
    {
        files: ['src/**/*.test.{ts,tsx}'],
        extends: [testingLibrary.configs['flat/react'], vitest.configs.recommended],
        rules: {
            // Vitest globals are off, so Testing Library can't clean up on its own: tests call cleanup() in afterEach.
            'testing-library/no-manual-cleanup': 'off',
        },
    },
    // Last: turns off any rule that would fight Prettier.
    prettier,
);
