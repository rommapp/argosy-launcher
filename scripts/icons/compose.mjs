#!/usr/bin/env node
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { basename, join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { compose } from './pad-shapes.mjs';

const [specPath, flag, outDir] = process.argv.slice(2);
if (!specPath || flag !== '--out' || !outDir) {
  console.error('compose.mjs <spec.mjs> --out <dir>\n  spec default-exports { name, body, holes, blend? }, built from scripts/icons/pad-shapes.mjs');
  process.exit(1);
}
for (const tool of ['magick', 'potrace']) {
  try {
    execFileSync('which', [tool], { stdio: 'ignore' });
  } catch {
    console.error(`${tool} is not installed (brew install imagemagick potrace)`);
    process.exit(1);
  }
}
const spec = (await import(pathToFileURL(resolve(specPath)).href)).default;
mkdirSync(outDir, { recursive: true });
const out = join(outDir, `${spec.name ?? basename(specPath, '.mjs')}.svg`);
writeFileSync(out, compose(spec));
console.log(out);
