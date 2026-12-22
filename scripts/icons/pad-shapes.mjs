import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const SVG_NS = 'http://www.w3.org/2000/svg';
const K = 20;
const W = 120;
const H = 80;
const f = (n) => Number(n.toFixed(2));

/**
 * Body shapes, in canvas units on the 120x80 grid. They are filled, merged and blended into one
 * outline, so overlapping freely is the point.
 */
export const shape = {
  circle: (cx, cy, r) => `circle ${cx},${cy} ${cx + r},${cy}`,
  ellipse: (cx, cy, rx, ry, deg = 0) =>
    `push graphic-context translate ${cx},${cy} rotate ${deg} ellipse 0,0 ${rx},${ry} 0,360 pop graphic-context`,
  rrect: (x0, y0, x1, y1, r) => `roundrectangle ${x0},${y0} ${x1},${y1} ${r},${r}`,
  capsule: (x0, y0, x1, y1, w) =>
    `push graphic-context stroke white stroke-width ${w} stroke-linecap round line ${x0},${y0} ${x1},${y1} pop graphic-context`,
  poly: (...pts) => `polygon ${pts.map(([x, y]) => `${x},${y}`).join(' ')}`,
  path: (d) => `path '${d}'`
};

/**
 * Holes cut out of the body, as exact path data on the same grid. A hole drawn inside another hole
 * becomes a filled island, which is how a stick nub sits inside its gate.
 */
export const hole = {
  circle: (cx, cy, r) => `M${f(cx - r)},${f(cy)} a${r},${r} 0 1,0 ${f(2 * r)},0 a${r},${r} 0 1,0 ${f(-2 * r)},0 Z`,
  cross: (cx, cy, a, t) =>
    `M${f(cx - t)},${f(cy - a)} h${f(2 * t)} v${f(a - t)} h${f(a - t)} v${f(2 * t)} h${f(-(a - t))} v${f(a - t)} h${f(-2 * t)} v${f(-(a - t))} h${f(-(a - t))} v${f(-2 * t)} h${f(a - t)} Z`,
  pill: (cx, cy, w, h, deg = 0) => {
    const a = (deg * Math.PI) / 180, ux = Math.cos(a), uy = Math.sin(a), half = (w - h) / 2, r = h / 2;
    const p = (s, t) => [cx + ux * half * s - uy * r * t, cy + uy * half * s + ux * r * t];
    const [p1, p2, p3, p4] = [p(-1, 1), p(1, 1), p(1, -1), p(-1, -1)];
    return `M${f(p1[0])},${f(p1[1])} L${f(p2[0])},${f(p2[1])} A${r},${r} 0 0 0 ${f(p3[0])},${f(p3[1])} L${f(p4[0])},${f(p4[1])} A${r},${r} 0 0 0 ${f(p1[0])},${f(p1[1])} Z`;
  },
  octagon: (cx, cy, r) => {
    const pts = Array.from({ length: 8 }, (_, i) => {
      const a = Math.PI / 8 + (i * Math.PI) / 4;
      return `${f(cx + r * Math.cos(a))},${f(cy + r * Math.sin(a))}`;
    });
    return `M${pts.join(' L')} Z`;
  },
  hook: (cx, cy, r, w, fromDeg, toDeg) => {
    const rad = (d) => (d * Math.PI) / 180;
    const ro = r + w / 2, ri = r - w / 2, cap = w / 2;
    const at = (rr, d) => `${f(cx + rr * Math.cos(rad(d)))},${f(cy + rr * Math.sin(rad(d)))}`;
    const large = Math.abs(toDeg - fromDeg) > 180 ? 1 : 0;
    return `M${at(ro, fromDeg)} A${ro},${ro} 0 ${large} 1 ${at(ro, toDeg)} A${cap},${cap} 0 0 1 ${at(ri, toDeg)} ` +
      `A${ri},${ri} 0 ${large} 0 ${at(ri, fromDeg)} A${cap},${cap} 0 0 1 ${at(ro, fromDeg)} Z`;
  }
};

/**
 * The shared parts every icon uses unless a controller's signature layout overrides them.
 */
export const parts = {
  blend: 2.2,
  dpadArm: 6.6,
  dpadHalfWidth: 2.3,
  faceButton: 3.0,
  faceSpacing: 6.8,
  stick: 6.0,
  small: 2.0,
  dpad: (cx, cy) => hole.cross(cx, cy, parts.dpadArm, parts.dpadHalfWidth),
  face: (cx, cy, d = parts.faceSpacing, r = parts.faceButton) =>
    [hole.circle(cx, cy - d, r), hole.circle(cx + d, cy, r), hole.circle(cx, cy + d, r), hole.circle(cx - d, cy, r)].join(' '),
  stickHole: (cx, cy, r = parts.stick) => hole.circle(cx, cy, r),
  smallButton: (cx, cy) => hole.circle(cx, cy, parts.small)
};

function parsePotrace(svgText, imgH) {
  const out = [];
  for (const [, d] of svgText.matchAll(/<path d="([^"]+)"/g)) {
    const t = d.match(/[MmLlCcZz]|-?\d*\.?\d+/g);
    let i = 0, cmd = '', x = 0, y = 0, sx = 0, sy = 0, s = '';
    const n = () => Number(t[i++]);
    const p = (a, b) => `${f((a * 0.1) / K)},${f((imgH - b * 0.1) / K)}`;
    while (i < t.length) {
      if (/[A-Za-z]/.test(t[i])) cmd = t[i++];
      if (cmd === 'z' || cmd === 'Z') { s += ' Z'; x = sx; y = sy; continue; }
      if (cmd === 'M' || cmd === 'm') {
        const a = n(), b = n();
        x = cmd === 'm' ? x + a : a; y = cmd === 'm' ? y + b : b; sx = x; sy = y;
        s += ` M${p(x, y)}`; cmd = cmd === 'm' ? 'l' : 'L';
      } else if (cmd === 'l' || cmd === 'L') {
        const a = n(), b = n();
        x = cmd === 'l' ? x + a : a; y = cmd === 'l' ? y + b : b;
        s += ` L${p(x, y)}`;
      } else {
        const pts = [];
        for (let k = 0; k < 3; k++) { const a = n(), b = n(); pts.push(cmd === 'c' ? [x + a, y + b] : [a, b]); }
        [x, y] = pts[2];
        s += ` C${pts.map(([a, b]) => p(a, b)).join(' ')}`;
      }
    }
    out.push(s.trim());
  }
  return out.join(' ');
}

/**
 * Merges [body] shapes into one outline with joins blended at [blend] canvas units, then cuts
 * [holes] out of it. Returns the source SVG text.
 */
export function compose({ body, holes = [], blend = parts.blend }) {
  const work = mkdtempSync(join(tmpdir(), 'pad-compose-'));
  const mvg = join(work, 'body.mvg');
  const png = join(work, 'body.png');
  const pbm = join(work, 'body.pbm');
  const traced = join(work, 'body.svg');
  writeFileSync(mvg, `push graphic-context scale ${K},${K} fill white stroke none ${body.join(' ')} pop graphic-context`);
  execFileSync('magick', ['-size', `${W * K}x${H * K}`, 'xc:black', '-draw', `@${mvg}`,
    '-blur', `0x${blend * K}`, '-threshold', '50%', '-negate', png]);
  execFileSync('magick', [png, pbm]);
  execFileSync('potrace', ['-s', '--turdsize', '100', '--alphamax', '1.2', '--opttolerance', '0.3', '-o', traced, pbm]);
  const d = [parsePotrace(readFileSync(traced, 'utf8'), H * K), ...holes].join(' ');
  return `<svg xmlns="${SVG_NS}" viewBox="0 0 ${W} ${H}">\n  <path fill="#FFFFFF" fill-rule="evenodd" d="${d}"/>\n</svg>\n`;
}
