// Checks that a production build contains no dev-auth code (src/auth/DevAuthProvider.tsx).
// Builds twice into temp dirs: normally, where the dev token must be absent, and with VITE_AUTH_MODE=dev
// (--mode e2e), where it must be present, which proves the check can see it.
// Run with `npm run test:bundle`; part of `make check`.
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const MARKER = 'dev-token';

function build(extraArgs, authMode) {
    const outDir = mkdtempSync(join(tmpdir(), 'recipe-ui-bundle-'));
    execFileSync('npx', ['vite', 'build', '--outDir', outDir, '--emptyOutDir', '--logLevel', 'error', ...extraArgs], {
        stdio: 'inherit',
        env: { ...process.env, VITE_AUTH_MODE: authMode },
    });
    return outDir;
}

function filesContaining(dir, text) {
    return readdirSync(dir, { recursive: true, withFileTypes: true })
        .filter((entry) => entry.isFile())
        .map((entry) => join(entry.parentPath, entry.name))
        .filter((file) => readFileSync(file, 'utf8').includes(text));
}

const prodDir = build([], '');
const devDir = build(['--mode', 'e2e'], 'dev');
try {
    const leaked = filesContaining(prodDir, MARKER);
    const seen = filesContaining(devDir, MARKER);
    if (leaked.length > 0) {
        console.error(`FAIL: production bundle contains dev-auth code ("${MARKER}") in: ${leaked.join(', ')}`);
        process.exit(1);
    }
    if (seen.length === 0) {
        console.error(`FAIL: "${MARKER}" not found in a VITE_AUTH_MODE=dev build, so this check can't detect a leak.`);
        process.exit(1);
    }
    console.log(`OK: production bundle has no dev-auth code; dev build has it (${seen.length} file).`);
} finally {
    rmSync(prodDir, { recursive: true, force: true });
    rmSync(devDir, { recursive: true, force: true });
}
