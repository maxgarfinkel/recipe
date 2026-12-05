// knip with a baseline: `npm run knip` (in `make check`).
//
// knip reports unused files, exports, types and dependencies. It has no baseline of its own, so this script runs it,
// compares the findings with knip-baseline.json and fails only on findings that aren't in it. The findings there are
// the ones that existed when H8 added knip; V2 clears them. A finding is identified by its type, file and name (no
// line numbers), so unrelated edits don't disturb it.
//
//   node scripts/knip-baseline.mjs           check: fail on new findings, report fixed ones
//   node scripts/knip-baseline.mjs --prune   also delete fixed findings from the baseline (commit the change)
//
// Never add to the baseline: fix the new finding (or, if knip is wrong, configure it in knip.json).
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const baselinePath = join(root, 'knip-baseline.json');
const prune = process.argv.includes('--prune');

const knip = join(root, 'node_modules', '.bin', 'knip');
const report = JSON.parse(
    execFileSync(knip, ['--reporter', 'json', '--no-exit-code', '--no-progress'], {
        cwd: root,
        encoding: 'utf8',
        maxBuffer: 64 * 1024 * 1024,
    }),
);

/** Flattens knip's JSON report to sorted "type<TAB>file<TAB>name" keys. */
function findings(issues) {
    const keys = new Set();
    for (const entry of issues) {
        for (const [type, value] of Object.entries(entry)) {
            if (type === 'file' || !Array.isArray(value)) continue;
            if (type === 'files') {
                if (value.length > 0) keys.add(`files\t${entry.file}\t`);
                continue;
            }
            for (const item of value.flat()) {
                keys.add(`${type}\t${entry.file}\t${item.name}`);
            }
        }
    }
    return [...keys].sort();
}

const current = findings(report.issues);
const baseline = JSON.parse(readFileSync(baselinePath, 'utf8'));
const baselineSet = new Set(baseline);
const currentSet = new Set(current);
const added = current.filter((key) => !baselineSet.has(key));
const fixed = baseline.filter((key) => !currentSet.has(key));
const show = (key) => `  ${key.split('\t').filter(Boolean).join('  ')}`;

if (fixed.length > 0) {
    if (prune) {
        writeFileSync(
            baselinePath,
            JSON.stringify(
                baseline.filter((key) => currentSet.has(key)),
                null,
                2,
            ) + '\n',
        );
        console.log(`Pruned ${fixed.length} fixed finding(s) from knip-baseline.json:`);
    } else {
        console.log(`${fixed.length} baselined finding(s) are fixed; run \`npm run knip -- --prune\` and commit:`);
    }
    fixed.forEach((key) => console.log(show(key)));
}

if (added.length > 0) {
    console.log(`knip: ${added.length} new finding(s) (type, file, name). Fix them; don't add them to the baseline:`);
    added.forEach((key) => console.log(show(key)));
    process.exit(1);
}
console.log(`knip: no new findings (${baseline.length - (prune ? fixed.length : 0)} baselined in knip-baseline.json)`);
