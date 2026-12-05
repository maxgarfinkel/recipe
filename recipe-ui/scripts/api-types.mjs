// TypeScript types for the backend API, generated from the committed OpenAPI description (../openapi.json).
//
//   node scripts/api-types.mjs           write src/generated/openapi.ts (`npm run api:types`; `make api` runs it)
//   node scripts/api-types.mjs --check   fail if src/generated/openapi.ts is stale (`npm run api:check`, in make check)
//
// openapi.json itself is written by the backend (`./gradlew openApiSpec`), and OpenApiSpecTest fails when it doesn't
// match the controllers. Together the two checks mean a DTO change that isn't regenerated fails `make check`.
// Never edit src/generated/ by hand: change the backend and run `make api`.
import openapiTS, { astToString } from 'openapi-typescript';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, relative } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const specPath = join(root, '..', 'openapi.json');
const outPath = join(root, 'src', 'generated', 'openapi.ts');
const check = process.argv.includes('--check');

const header = `// Generated from openapi.json by scripts/api-types.mjs (openapi-typescript). Do not edit: run \`make api\`.\n\n`;
const generated = header + astToString(await openapiTS(pathToFileURL(specPath)));

const shown = relative(process.cwd(), outPath);
if (!check) {
    mkdirSync(dirname(outPath), { recursive: true });
    writeFileSync(outPath, generated);
    console.log(`api-types: wrote ${shown}`);
    process.exit(0);
}

let committed = null;
try {
    committed = readFileSync(outPath, 'utf8');
} catch {
    // missing: reported below
}
if (committed !== generated) {
    console.error(
        `api-types: ${shown} ${committed === null ? 'is missing' : 'is stale'}: it doesn't match openapi.json.\n` +
            'Run `make api` (or `npm run api:types` in recipe-ui/) and commit the result.',
    );
    process.exit(1);
}
console.log(`api-types: ${shown} matches openapi.json`);
