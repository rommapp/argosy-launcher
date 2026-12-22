#!/usr/bin/env node
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
let SOURCE_DIR = join(ROOT, 'design-system-docs', 'icons', 'pads');
const DRAWABLE_DIR = join(ROOT, 'app', 'src', 'main', 'res', 'drawable');
const TOKENS = join(ROOT, 'design-system-docs', 'tokens.json');
const PREFIX = 'ic_pad_';
const SVG_NS = 'http://www.w3.org/2000/svg';
const PREVIEW_HEIGHTS = [104, 48, 24];

const usage = `pad-icons.mjs <command>

  build [name...]   Write ic_pad_<name>.xml from design-system-docs/icons/pads/<name>.svg
  check             Fail when a drawable differs from its SVG source
  import <xml...>   Write SVG sources from existing pad drawables
  render [options] [name...]
                    Draw a preview sheet: each icon at ${PREVIEW_HEIGHTS.join('/')} dp-equivalent px
                    on the dark and light surfaces, then disconnected
      --ref <name>=<image>   Put a reference photo at the end of that icon's row
      --out <png>            Sheet path (default build/icons/pad-sheet.png)
      --scale <n>            Pixels per dp (default 2)
      --src <dir>            Read drafts from <dir> instead of the committed sources`;

function fail(message) {
  console.error(message);
  process.exit(1);
}

function sourceNames(requested) {
  if (requested.length) return requested;
  return readdirSync(SOURCE_DIR).filter((f) => f.endsWith('.svg')).map((f) => basename(f, '.svg')).sort();
}

function readSource(name) {
  const file = join(SOURCE_DIR, `${name}.svg`);
  if (!existsSync(file)) fail(`No source ${file}`);
  const svg = readFileSync(file, 'utf8');
  const viewBox = svg.match(/<svg[^>]*\sviewBox="([^"]+)"/);
  if (!viewBox) fail(`${name}.svg: the <svg> element needs a viewBox`);
  const [minX, minY, width, height] = viewBox[1].trim().split(/[\s,]+/).map(Number);
  if (minX !== 0 || minY !== 0) fail(`${name}.svg: the viewBox must start at 0 0`);
  const body = svg.replace(/<\?xml[^>]*>/, '').replace(/<!--[\s\S]*?-->/g, '')
    .replace(/<svg[^>]*>/, '').replace(/<\/svg>/, '')
    .replace(/<(title|desc)>[\s\S]*?<\/\1>/g, '');
  const elements = [...body.matchAll(/<([a-zA-Z]+)\b([^>]*?)\/?>/g)].filter((m) => !m[0].startsWith('</'));
  const paths = elements.map(([tag, name0, attrs]) => {
    if (name0 !== 'path') fail(`${name}.svg: only <path> elements are allowed, found <${name0}>`);
    const d = attrs.match(/\sd="([^"]+)"/);
    if (!d) fail(`${name}.svg: a <path> has no d attribute`);
    const evenOdd = /fill-rule="evenodd"/.test(attrs);
    return { d: d[1].replace(/\s+/g, ' ').trim(), evenOdd };
  });
  if (!paths.length) fail(`${name}.svg: no <path> elements`);
  return { name, width, height, paths, svg };
}

function vectorXml({ width, height, paths }) {
  const pathXml = paths.map(({ d, evenOdd }) => [
    '    <path',
    '        android:fillColor="#FFFFFFFF"',
    ...(evenOdd ? ['        android:fillType="evenOdd"'] : []),
    `        android:pathData="${d}" />`
  ].join('\n')).join('\n');
  return [
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
    `    android:width="${width / 2}dp"`,
    `    android:height="${height / 2}dp"`,
    `    android:viewportWidth="${width}"`,
    `    android:viewportHeight="${height}">`,
    pathXml,
    '</vector>',
    ''
  ].join('\n');
}

function build(names) {
  for (const name of sourceNames(names)) {
    const out = join(DRAWABLE_DIR, `${PREFIX}${name}.xml`);
    writeFileSync(out, vectorXml(readSource(name)));
    console.log(`wrote ${out}`);
  }
}

function check() {
  const stale = sourceNames([]).filter((name) => {
    const out = join(DRAWABLE_DIR, `${PREFIX}${name}.xml`);
    return !existsSync(out) || readFileSync(out, 'utf8') !== vectorXml(readSource(name));
  });
  const orphans = readdirSync(DRAWABLE_DIR)
    .filter((f) => f.startsWith(PREFIX) && f.endsWith('.xml'))
    .map((f) => basename(f, '.xml').slice(PREFIX.length))
    .filter((name) => !existsSync(join(SOURCE_DIR, `${name}.svg`)));
  stale.forEach((name) => console.error(`${PREFIX}${name}.xml differs from ${name}.svg; run build`));
  orphans.forEach((name) => console.error(`${PREFIX}${name}.xml has no SVG source`));
  if (stale.length || orphans.length) process.exit(1);
  console.log('pad drawables match their sources');
}

function importDrawables(files) {
  if (!files.length) fail('import needs drawable paths');
  mkdirSync(SOURCE_DIR, { recursive: true });
  for (const file of files) {
    const xml = readFileSync(file, 'utf8');
    const width = xml.match(/android:viewportWidth="([^"]+)"/)[1];
    const height = xml.match(/android:viewportHeight="([^"]+)"/)[1];
    const paths = [...xml.matchAll(/<path\b([\s\S]*?)\/>/g)].map(([, attrs]) => {
      const d = attrs.match(/android:pathData="([^"]+)"/)[1];
      const rule = /android:fillType="evenOdd"/.test(attrs) ? ' fill-rule="evenodd"' : '';
      return `  <path fill="#FFFFFF"${rule} d="${d}"/>`;
    });
    const name = basename(file, '.xml').replace(PREFIX, '');
    const out = join(SOURCE_DIR, `${name}.svg`);
    writeFileSync(out, `<svg xmlns="${SVG_NS}" viewBox="0 0 ${width} ${height}">\n${paths.join('\n')}\n</svg>\n`);
    console.log(`wrote ${out}`);
  }
}

function tokens() {
  const json = JSON.parse(readFileSync(TOKENS, 'utf8'));
  const slash = json.components.padIcon;
  const pick = (mode) => ({
    surface: json.color.scheme[mode].base,
    ink: json.color.scheme[mode].onSurface,
    slash: json.color.status[mode].warning
  });
  return { slash, dark: pick('dark'), light: pick('light') };
}

function slashLine(width, height, slash) {
  const half = (height * slash.lengthFraction) / 2 / Math.SQRT2;
  const cx = width / 2;
  const cy = height / 2;
  return { x1: cx - half, y1: cy + half, x2: cx + half, y2: cy - half };
}

function tintedSvg(icon, ink, disconnected, slash, slashInk) {
  const body = icon.paths.map(({ d, evenOdd }) =>
    `<path fill="${ink}"${evenOdd ? ' fill-rule="evenodd"' : ''} d="${d}"/>`).join('');
  const head = `<svg xmlns="${SVG_NS}" viewBox="0 0 ${icon.width} ${icon.height}" width="${icon.width}" height="${icon.height}">`;
  if (!disconnected) return `${head}${body}</svg>`;
  const { x1, y1, x2, y2 } = slashLine(icon.width, icon.height, slash);
  const stroke = icon.height * slash.strokeFraction;
  const gap = stroke + 2 * icon.height * slash.gapFraction;
  const line = (color, w) =>
    `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${color}" stroke-width="${w}" stroke-linecap="round"/>`;
  return `${head}<defs><mask id="cut" maskUnits="userSpaceOnUse" x="0" y="0" width="${icon.width}" height="${icon.height}">` +
    `<rect width="${icon.width}" height="${icon.height}" fill="white"/>${line('black', gap)}</mask></defs>` +
    `<g mask="url(#cut)">${body}</g>${line(slashInk, stroke)}</svg>`;
}

function magick(args) {
  execFileSync('magick', args, { stdio: ['ignore', 'ignore', 'inherit'] });
}

function render(args) {
  for (const tool of ['rsvg-convert', 'magick']) {
    try { execFileSync('which', [tool], { stdio: 'ignore' }); } catch { fail(`${tool} is not installed (brew install librsvg imagemagick)`); }
  }
  const refs = {};
  let out = join(ROOT, 'build', 'icons', 'pad-sheet.png');
  let scale = 2;
  const names = [];
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--ref') {
      const [name, image] = args[++i].split('=');
      refs[name] = resolve(image);
    } else if (args[i] === '--out') {
      out = resolve(args[++i]);
    } else if (args[i] === '--scale') {
      scale = Number(args[++i]);
    } else if (args[i] === '--src') {
      SOURCE_DIR = resolve(args[++i]);
    } else {
      names.push(args[i]);
    }
  }
  const { slash, dark, light } = tokens();
  const work = mkdtempSync(join(tmpdir(), 'pad-icons-'));
  const cell = Math.round(PREVIEW_HEIGHTS[0] * scale * 1.25);
  const rows = [];
  for (const name of sourceNames(names)) {
    const icon = readSource(name);
    const cellWidth = Math.ceil(cell * Math.max(1, icon.width / icon.height));
    const tiles = [];
    const tile = (palette, heightDp, disconnected) => {
      const svgFile = join(work, `${name}-${tiles.length}.svg`);
      const png = join(work, `${name}-${tiles.length}.png`);
      writeFileSync(svgFile, tintedSvg(icon, palette.ink, disconnected, slash, palette.slash));
      execFileSync('rsvg-convert', ['-h', String(Math.round(heightDp * scale)), '-b', 'none', '-o', png, svgFile]);
      const framed = join(work, `${name}-${tiles.length}-tile.png`);
      magick([png, '-background', palette.surface, '-gravity', 'center', '-extent', `${cellWidth}x${cell}`, framed]);
      tiles.push(framed);
    };
    PREVIEW_HEIGHTS.forEach((h) => tile(dark, h, false));
    tile(light, PREVIEW_HEIGHTS[0], false);
    tile(light, PREVIEW_HEIGHTS[2], false);
    tile(dark, PREVIEW_HEIGHTS[0], true);
    tile(dark, PREVIEW_HEIGHTS[2], true);
    tile(light, PREVIEW_HEIGHTS[0], true);
    if (refs[name]) {
      const ref = join(work, `${name}-ref.png`);
      magick([refs[name], '-resize', `${cell * 2}x${cell}`, '-background', '#808080', '-gravity', 'center', '-extent', `${cell * 2}x${cell}`, ref]);
      tiles.push(ref);
    }
    const label = join(work, `${name}-label.png`);
    magick(['-size', `${cell * 2}x${cell}`, `xc:${dark.surface}`, '-fill', dark.ink, '-pointsize', String(Math.round(cell / 7)),
      '-gravity', 'center', '-annotate', '+0+0', name, label]);
    const row = join(work, `${name}-row.png`);
    magick([label, ...tiles, '+append', row]);
    rows.push(row);
  }
  mkdirSync(dirname(out), { recursive: true });
  magick([...rows, '-background', '#000000', '-append', out]);
  console.log(out);
  console.log(`columns: name | dark ${PREVIEW_HEIGHTS.join('/')} | light ${PREVIEW_HEIGHTS[0]}/${PREVIEW_HEIGHTS[2]} | disconnected dark ${PREVIEW_HEIGHTS[0]}/${PREVIEW_HEIGHTS[2]} | disconnected light ${PREVIEW_HEIGHTS[0]} | reference`);
}

const [command, ...rest] = process.argv.slice(2);
switch (command) {
  case 'build': build(rest); break;
  case 'check': check(); break;
  case 'import': importDrawables(rest); break;
  case 'render': render(rest); break;
  default: fail(usage);
}
