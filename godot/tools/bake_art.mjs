// Bakes the painted sprite sheets into the game's atlas.
//
//   node tools/bake_art.mjs <folder of raw sheets> [--only name,name]
//
// Each raw sheet is a regular grid of figures on a transparent background,
// with team cloth painted magenta. For every figure this: finds its pixels
// (connected parts, so a sword reaching out of its cell is kept), scales it so
// all bodies share one size, finds where its feet are, and splits the cloth
// into a mask the game tints per team. Everything is packed into
//   assets/art/atlas.webp   the figures (cloth left grey)
//   assets/art/cloth.webp   the cloth: brightness in RGB, coverage in alpha
//   assets/art/ui.webp      icons, faction emblems and commander portraits
//   assets/art/atlas.json   where everything is
//   assets/art/ground_*.webp, menu.webp
import { createRequire } from "module";
import { Worker, isMainThread, parentPort, workerData } from "worker_threads";
import { fileURLToPath } from "url";
import fs from "fs";
import os from "os";
import path from "path";

const here = path.dirname(fileURLToPath(import.meta.url));
const require = createRequire(path.join(here, "../../game/package.json"));
const { createCanvas, loadImage, ImageData } = require("@napi-rs/canvas");

const FOOT = 104, MOUNTED = 132, HOVER = 118; // body heights, px; 3 px per world unit
const UPPU = 3;
const MOUNTS = new Set(["horseman", "knight", "scout", "raider", "cataphract", "horse_archer", "lancer", "hero"]);

// Frames the painter got wrong, replaced by good ones from the same rows:
// [row, col] (from 1) for idle, walk A, walk B, attack.
const FIX = {
  "ranger.f": [[1, 2], [1, 3], [1, 4], [1, 1]], "ranger.b": [[2, 3], [2, 2], [2, 4], [2, 1]],
  "halberdier.f": [[3, 2], [3, 3], [3, 4], [4, 4]], "halberdier.b": [[4, 3], [4, 2], [4, 3], [4, 4]],
  "hero.f": [[1, 3], [1, 2], [1, 3], [1, 4]],
  "khanate.horseman.f": [[1, 1], [1, 2], [1, 3], [1, 2]],
  "ascendancy.scout.f": [[1, 1], [1, 1], [1, 1], [1, 4]], "ascendancy.raider.f": [[3, 1], [3, 1], [3, 1], [3, 4]],
  "shogunate.villager.f": [[1, 3], [1, 3], [1, 3], [1, 4]],
};

const B1 = ["town_center", "house", "mill", "barracks", "archery_range", "stable", "blacksmith", "market", "castle"];
const B2 = ["lumber_camp", "mining_camp", "siege_workshop", "watch_tower", "house2", "house3", "town_center2", "tower2", "monument"];
// Drawn width (px) of each building; 2.4 px per world unit.
const BW = { town_center: 300, town_center2: 310, castle: 320, barracks: 290, archery_range: 290, stable: 290, market: 290, siege_workshop: 290,
  house: 186, house2: 186, house3: 196, mill: 190, blacksmith: 200, lumber_camp: 200, mining_camp: 200, watch_tower: 116, tower2: 150, monument: 200 };
const BPPU = 2.4;
// Everything else: sheet → { cols, rows, items: [name, width px], ppu }
const P = (cols, rows, ppu, items, opt = {}) => ({ cols, rows, ppu, items, ...opt });
const PROPS = {
  n_trees1: P(4, 3, 2.4, [["tree.oak", 118], ["tree.beech", 118], ["tree.birch", 84], ["tree.maple", 108], ["tree.pine", 88], ["tree.fir", 108], ["tree.spruce", 96], ["tree.sapling", 66], ["tree.oldoak", 130], ["tree.willow", 120], ["tree.apple", 112], ["tree.stump", 60]]),
  n_trees2: P(4, 3, 2.4, [["tree.snowpine", 88], ["tree.snowfir", 104], ["tree.frost", 112], ["tree.snowsmall", 66], ["tree.acacia", 130], ["tree.palm", 100], ["tree.thorn", 106], ["tree.cactus", 58], ["tree.cypress", 100], ["tree.dead", 96], ["tree.autumn", 118], ["tree.mosswillow", 116]]),
  n_res: P(4, 3, 2.4, [["gold.a", 104], ["gold.b", 108], ["gold.low", 84], ["berry.red", 78], ["berry.blue", 78], ["berry.bare", 70], ["rock.a", 80], ["rock.b", 80], ["rock.c", 78], ["carry.wood", 40], ["carry.food", 34], ["carry.gold", 38]]),
  n_decor: P(4, 4, 2.4, [["decor.grass", 44], ["decor.daisy", 40], ["decor.poppy", 40], ["decor.buttercup", 40], ["decor.fern", 50], ["decor.mushroom", 32], ["decor.reeds", 50], ["decor.lily", 54], ["decor.clover", 46], ["decor.pebbles", 42], ["decor.drygrass", 46], ["decor.shrub", 48], ["decor.skull", 40], ["decor.snowgrass", 46], ["decor.log", 60], ["decor.bluebell", 42]]),
  n_crag: P(3, 3, 2.4, [["crag.grey1", 250], ["crag.grey2", 260], ["crag.grey3", 240], ["crag.red1", 250], ["crag.red2", 260], ["crag.red3", 240], ["crag.snow1", 250], ["crag.snow2", 260], ["crag.moss", 240]]),
  n_site: P(3, 3, 2.4, [["site.frame", 290], ["site.pad", 290], ["ruin.big", 290], ["ruin.small", 190], ["fire.camp", 84], ["grave.sword", 60], ["grave.gear", 80], ["grave.standard", 66], ["chest", 96]], { cloth: [7] }),
  n_fx: P(4, 4, 2, [["fx.boom1", 110], ["fx.boom2", 140], ["fx.boom3", 160], ["fx.boom4", 150], ["fx.dust1", 100], ["fx.dust2", 120], ["fx.smoke", 120], ["fx.steam", 120], ["fx.flame1", 64], ["fx.flame2", 64], ["fx.flame3", 72], ["fx.zap", 96], ["fx.heal", 96], ["fx.slash", 110], ["fx.spark", 84], ["fx.splash", 90]], { soft: true }),
  n_proj: P(4, 3, 3, [["shot.arrow", 60], ["shot.bolt", 52], ["shot.javelin", 78], ["shot.boulder", 40], ["shot.cannonball", 36], ["shot.stone", 22], ["shot.plasma", 64], ["shot.lightning", 46], ["shot.disc", 46], ["shot.firearrow", 64], ["shot.goldarrow", 64], ["shot.lead", 14]], { soft: true }),
  w_misc: P(3, 3, 2.4, [["wall.palisade", 82], ["wall.post", 60], ["bridge", 158], ["farm.0", 158], ["farm.1", 158], ["farm.2", 158], ["farm.3", 158], ["well", 90], ["signpost", 60]]),
};
const WALLS = { w_1: ["kingdom", "legion", "norse"], w_2: ["shogunate", "khanate", "ascendancy"] };

// ---------------------------------------------------------------- worker --

function smooth(a, b, x) { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); }

/** Split one sheet into per-cell pixel sets by connected parts. */
function slice(px, W, H, cols, rows, soft) {
  const w = W >> 1, h = H >> 1, lab = new Int32Array(w * h).fill(-1), on = new Uint8Array(w * h);
  const T = soft ? 10 : 90;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) on[y * w + x] = px[((y * 2) * W + x * 2) * 4 + 3] > T ? 1 : 0;
  const parts = [], stack = new Int32Array(w * h);
  for (let s = 0; s < w * h; s++) {
    if (!on[s] || lab[s] >= 0) continue;
    const id = parts.length, p = { n: 0, sx: 0, sy: 0, x0: 1e9, y0: 1e9, x1: -1, y1: -1 };
    let sp = 0; stack[sp++] = s; lab[s] = id;
    while (sp) {
      const i = stack[--sp], x = i % w, y = (i / w) | 0;
      p.n++; p.sx += x; p.sy += y;
      if (x < p.x0) p.x0 = x; if (x > p.x1) p.x1 = x; if (y < p.y0) p.y0 = y; if (y > p.y1) p.y1 = y;
      for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
        const X = x + dx, Y = y + dy; if (X < 0 || Y < 0 || X >= w || Y >= h) continue;
        const j = Y * w + X; if (on[j] && lab[j] < 0) { lab[j] = id; stack[sp++] = j; }
      }
    }
    parts.push(p);
  }
  const cw = w / cols, ch = h / rows, cell = new Int32Array(parts.length);
  parts.forEach((p, i) => {
    // A part wide enough to be two touching figures is cut along the grid.
    if (p.x1 - p.x0 > cw * 1.45 || p.y1 - p.y0 > ch * 1.45) { cell[i] = -2; return; }
    if (p.n < 4) { cell[i] = -1; return; }
    cell[i] = Math.min(rows - 1, (p.sy / p.n / ch) | 0) * cols + Math.min(cols - 1, (p.sx / p.n / cw) | 0);
  });
  const own = new Int16Array(w * h).fill(-1);
  for (let i = 0; i < w * h; i++) if (lab[i] >= 0) {
    const c = cell[lab[i]];
    own[i] = c === -2 ? Math.min(rows - 1, (((i / w) | 0) / ch) | 0) * cols + Math.min(cols - 1, ((i % w) / cw) | 0) : c;
  }
  // The soft edge pixels around a part belong to it too.
  for (let pass = 0; pass < 2; pass++) {
    const prev = own.slice();
    for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) { const i = y * w + x; if (prev[i] >= 0) continue;
      for (const j of [i - 1, i + 1, i - w, i + w]) if (prev[j] >= 0) { own[i] = prev[j]; break; } }
  }
  return { own, w, h, n: cols * rows };
}

/** One cell's figure: its box, body height and feet. */
function measure(px, W, H, seg, c, soft) {
  const { own, w, h } = seg; let x0 = 1e9, y0 = 1e9, x1 = -1, y1 = -1;
  const T = soft ? 10 : 90;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) if (own[y * w + x] === c && px[((y * 2) * W + x * 2) * 4 + 3] > T) {
    if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
  if (x1 < 0) return null;
  const rowN = new Float64Array(y1 - y0 + 1);
  for (let y = y0; y <= y1; y++) { let n = 0; for (let x = x0; x <= x1; x++) if (own[y * w + x] === c) n++; rowN[y - y0] = n; }
  const wide = [...rowN].sort((a, b) => b - a)[Math.floor(rowN.length * 0.3)];
  let top = 0; while (top < rowN.length - 1 && rowN[top] < wide * 0.3) top++;
  let sx = 0, sn = 0; const from = y0 + top + Math.floor((y1 - y0 - top) * 0.55);
  for (let y = from; y <= y1; y++) for (let x = x0; x <= x1; x++) if (own[y * w + x] === c) { sx += x; sn++; }
  return { x0: Math.max(0, x0 * 2 - 3), y0: Math.max(0, y0 * 2 - 3), x1: Math.min(W, x1 * 2 + 5), y1: Math.min(H, y1 * 2 + 5), body: (y1 - y0 - top) * 2, ax: (sx / sn) * 2, ay: y1 * 2 + 1 };
}

/** Figures painted without any team cloth: what of them to dye. `cream` takes
 *  linen (the shirts), `white` pale armour plates, as strongly as given. */
const DYE = { "norse.villager": ["cream", 0.92], "shogunate.villager": ["cream", 0.92], "ascendancy.villager": ["white", 0.62], "ascendancy.knight": ["white", 0.58], "ascendancy.horseman": ["white", 0.55] };
function dye(r, [what, k]) {
  r.cloth ??= Buffer.alloc(r.w * r.h * 2);
  for (let j = 0; j < r.w * r.h; j++) {
    const i = j * 4, a = r.rgba[i + 3]; if (a < 40 || r.cloth[j * 2 + 1] > 60) continue;
    const [R, G, B] = [r.rgba[i], r.rgba[i + 1], r.rgba[i + 2]], hi = Math.max(R, G, B), lo = Math.min(R, G, B), sat = hi ? (hi - lo) / hi : 0;
    const on = what === "cream" ? hi > 118 && sat > 0.10 && sat < 0.44 && R > B : hi > 105 && sat < 0.17;
    if (on) { r.cloth[j * 2] = Math.min(255, (R * 0.35 + G * 0.45 + B * 0.2) * 1.02); r.cloth[j * 2 + 1] = a * k; }
  }
  return r;
}

/** Area-average a figure to size, splitting team cloth off. */
function render(px, W, seg, c, m, s, opt) {
  const { own, w } = seg, dw = Math.max(1, Math.ceil((m.x1 - m.x0) * s)), dh = Math.max(1, Math.ceil((m.y1 - m.y0) * s * (opt.stretchY ?? 1)));
  const sy = s * (opt.stretchY ?? 1), acc = new Float64Array(dw * dh * 6), cov = new Float64Array(dw * dh);
  for (let y = m.y0; y < m.y1; y++) for (let x = m.x0; x < m.x1; x++) {
    // Spread each source pixel over the (at most 2x2) target pixels it covers.
    const inside = own[(y >> 1) * w + (x >> 1)] === c, i = (y * W + x) * 4;
    let a = inside ? px[i + 3] / 255 : 0, r = px[i] / 255, g = px[i + 1] / 255, b = px[i + 2] / 255, cm = 0, cl = 0;
    if (!opt.soft) a = opt.hard ? smooth(0.42, 0.72, a) : smooth(0.06, 0.94, a);
    if (opt.cloth && a > 0) {
      const mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
      if (d > 0.04 && mx > 0) {
        let hue = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; hue *= 60; if (hue < 0) hue += 360;
        const hw = smooth(278, 292, hue) * (1 - smooth(338, 350, hue)), sat = d / mx;
        cm = hw * smooth(0.22, 0.5, sat); cl = mx;
        if (cm > 0) { const gray = mx * 0.62; r += (gray - r) * cm; g += (gray - g) * cm; b += (gray - b) * cm; }
      }
    }
    const X0 = (x - m.x0) * s, X1 = X0 + s, Y0 = (y - m.y0) * sy, Y1 = Y0 + sy;
    for (let Y = Y0 | 0; Y < Y1 && Y < dh; Y++) { const fy = Math.min(Y1, Y + 1) - Math.max(Y0, Y); if (fy <= 0) continue;
      for (let X = X0 | 0; X < X1 && X < dw; X++) { const f = (Math.min(X1, X + 1) - Math.max(X0, X)) * fy; if (f <= 0) continue;
        const j = Y * dw + X, k = j * 6, q = f * a; cov[j] += f;
        acc[k] += r * q; acc[k + 1] += g * q; acc[k + 2] += b * q; acc[k + 3] += q; acc[k + 4] += cm * q; acc[k + 5] += cl * cm * q; } }
  }
  const out = Buffer.alloc(dw * dh * 4), cloth = Buffer.alloc(dw * dh * 2); let any = false;
  const col = new Float64Array(dw * dh * 3), al = new Float64Array(dw * dh);
  for (let j = 0; j < dw * dh; j++) { const k = j * 6, q = acc[k + 3]; al[j] = cov[j] > 0 ? q / Math.max(cov[j], 0.5) : 0;
    if (q > 0) { col[j * 3] = acc[k] / q; col[j * 3 + 1] = acc[k + 1] / q; col[j * 3 + 2] = acc[k + 2] / q;
      const cmv = acc[k + 4] / q; if (cmv > 0.02) { any = true; cloth[j * 2] = Math.min(255, (acc[k + 5] / acc[k + 4]) * 255); cloth[j * 2 + 1] = Math.min(255, cmv * Math.min(1, al[j]) * 255); } } }
  // A light sharpen, to bring back the crispness averaging takes away.
  const am = opt.soft ? 0 : 0.35;
  for (let y = 0; y < dh; y++) for (let x = 0; x < dw; x++) { const j = y * dw + x; out[j * 4 + 3] = Math.round(Math.min(1, al[j]) * 255); if (al[j] <= 0.003) continue;
    for (let ch = 0; ch < 3; ch++) { let v = col[j * 3 + ch], n = 0, t = 0;
      if (am) for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { const X = x + dx, Y = y + dy; if (X >= 0 && Y >= 0 && X < dw && Y < dh && al[Y * dw + X] > 0.5) { t += col[(Y * dw + X) * 3 + ch]; n++; } }
      if (n) v += (v - t / n) * am; out[j * 4 + ch] = Math.round(Math.min(1, Math.max(0, v)) * 255); } }
  return { w: dw, h: dh, ax: (m.ax - m.x0) * s, ay: (m.ay - m.y0) * sy, rgba: out, cloth: any ? cloth : null };
}

async function bakeSheet({ dir, name }) {
  const img = await loadImage(path.join(dir, name + ".png")), W = img.width, H = img.height;
  const cv = createCanvas(W, H), g = cv.getContext("2d"); g.drawImage(img, 0, 0);
  const px = g.getImageData(0, 0, W, H).data, out = [];
  const kind = name[0], put = (key, r, ppu) => out.push({ key, ppu, w: r.w, h: r.h, ax: r.ax, ay: r.ay, rgba: r.rgba, cloth: r.cloth });
  if (kind === "u" || kind === "x") {
    const seg = slice(px, W, H, 4, 4), ms = []; for (let c = 0; c < 16; c++) ms.push(measure(px, W, H, seg, c));
    let fac = "", pair;
    if (kind === "u") { const m = name.match(/^u_([a-z]+)_(.+)$/); fac = m[1] + "."; pair = m[2]; } else pair = name.slice(2);
    // Role names hold underscores, so the pair is split on the known roles.
    const ROLES = ["villager", "militia", "spearman", "pikeman", "archer", "crossbow", "skirmisher", "javelin", "handcannon", "twohand", "monk", "king", "horseman", "knight", "scout", "raider", "shieldbearer", "kingdom.yeoman", "berserker", "shogunate.samurai2", "horse_archer", "cataphract", "hero", "battlemage", "sworn_blade", "lancer", "ranger", "halberdier", "royal_guard", "horde"];
    const a = ROLES.filter((r) => pair.startsWith(r + "_")).sort((p, q) => q.length - p.length)[0], b = pair.slice(a.length + 1);
    [a, b].forEach((role, ri) => {
      const key = fac + role.split(".").pop(), rider = MOUNTS.has(role), target = rider ? (fac === "ascendancy." ? HOVER : MOUNTED) : FOOT;
      const cells = [0, 1, 2].flatMap((c) => [ri * 8 + c, ri * 8 + 4 + c]).map((c) => ms[c]?.body ?? 0).filter((v) => v > 60).sort((p, q) => p - q);
      const s = target / cells[cells.length >> 1];
      ["f", "b"].forEach((d, di) => [0, 1, 2, 3].forEach((fr) => {
        const fx = FIX[key + "." + d]?.[fr], c = fx ? (fx[0] - 1) * 4 + fx[1] - 1 : ri * 8 + di * 4 + fr;
        const m = ms[c]; if (!m) throw new Error(`${name}: empty cell ${c}`);
        const r = render(px, W, seg, c, m, s, { cloth: true });
        put(`u.${key}.${di * 4 + fr}`, DYE[key] ? dye(r, DYE[key]) : r, UPPU);
      }));
    });
  } else if (kind === "g") {
    const pairs = { g_s1: ["ram", "catapult"], g_s2: ["trebuchet", "bombard"], g_s3: ["great_bombard", "trade_cart"] }[name];
    const size = { ram: 118, catapult: 112, trebuchet: 132, bombard: 104, great_bombard: 136, trade_cart: 130 };
    const seg = slice(px, W, H, 3, 4), ms = []; for (let c = 0; c < 12; c++) ms.push(measure(px, W, H, seg, c));
    pairs.forEach((key, ri) => { const s = size[key] / (ms[ri * 6].x1 - ms[ri * 6].x0);
      [0, 1].forEach((d) => [0, 1, 0, 2].forEach((col, fr) => put(`u.${key}.${d * 4 + fr}`, render(px, W, seg, ri * 6 + d * 3 + col, ms[ri * 6 + d * 3 + col], s, { cloth: true }), UPPU))); });
  } else if (kind === "b") {
    const [, f, n] = name.split("_"), names = n === "1" ? B1 : B2, seg = slice(px, W, H, 3, 3);
    names.forEach((bn, c) => { const m = measure(px, W, H, seg, c); m.ax = (m.x0 + m.x1) / 2;
      put(`b.${f}.${bn}`, render(px, W, seg, c, m, BW[bn] / (m.x1 - m.x0), { cloth: true, hard: true }), BPPU); });
  } else if (WALLS[name]) {
    const seg = slice(px, W, H, 3, 3);
    WALLS[name].forEach((f, r) => ["wall", "gate", "gate_open"].forEach((bn, col) => { const m = measure(px, W, H, seg, r * 3 + col); m.ax = (m.x0 + m.x1) / 2;
      m.x0 += 3; m.x1 -= 4; // butt joints: no soft edge at the ends
      const wpx = bn === "wall" ? 80 : 84; put(`b.${f}.${bn}`, render(px, W, seg, r * 3 + col, m, wpx / (m.x1 - m.x0), { cloth: true, hard: true, stretchY: 1.35 }), BPPU); }));
  } else {
    const d = PROPS[name], seg = slice(px, W, H, d.cols, d.rows, d.soft);
    d.items.forEach(([key, wpx], c) => { const m = measure(px, W, H, seg, c, d.soft); if (!m) throw new Error(`${name}: empty cell ${c}`);
      if (!key.startsWith("tree.")) m.ax = (m.x0 + m.x1) / 2;
      put(key, render(px, W, seg, c, m, wpx / (m.x1 - m.x0), { soft: d.soft, cloth: d.cloth?.includes(c) }), d.ppu); });
  }
  return out;
}

// ------------------------------------------------------------------ main --

/** Give the clear pixels beside a figure its colours, so filtering and
 *  mipmaps never pull in black. */
function bleed(buf, W, H, x, y, w, h, stride, pad) {
  for (let pass = 0; pass < pad; pass++) { const add = [];
    for (let Y = Math.max(0, y - pad); Y < Math.min(H, y + h + pad); Y++) for (let X = Math.max(0, x - pad); X < Math.min(W, x + w + pad); X++) {
      const i = (Y * W + X) * 4; if (buf[i + 3] || buf[i] || buf[i + 1] || buf[i + 2]) continue;
      let r = 0, g = 0, b = 0, n = 0;
      for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { const A = X + dx, B = Y + dy; if (A < 0 || B < 0 || A >= W || B >= H) continue; const j = (B * W + A) * 4;
        if (buf[j + 3] || buf[j] || buf[j + 1] || buf[j + 2]) { r += buf[j]; g += buf[j + 1]; b += buf[j + 2]; n++; } }
      if (n) add.push(i, r / n, g / n, b / n); }
    for (let k = 0; k < add.length; k += 4) { buf[add[k]] = add[k + 1]; buf[add[k] + 1] = add[k + 2]; buf[add[k] + 2] = add[k + 3]; } }
}

function pack(list, W, pad) {
  const order = [...list].sort((a, b) => b.h - a.h || b.w - a.w); let x = pad, y = pad, row = 0;
  for (const s of order) { if (x + s.w + pad > W) { x = pad; y += row + pad; row = 0; } s.x = x; s.y = y; x += s.w + pad; row = Math.max(row, s.h); }
  return y + row + pad;
}

async function save(file, buf, W, H, q) {
  const cv = createCanvas(W, H), g = cv.getContext("2d");
  g.putImageData(new ImageData(new Uint8ClampedArray(buf.buffer, buf.byteOffset, buf.length), W, H), 0, 0);
  fs.writeFileSync(file, q ? await cv.encode("webp", q) : await cv.encode("png")); console.log(path.basename(file), W + "x" + H, (fs.statSync(file).size / 1e6).toFixed(2) + " MB");
}

async function main() {
  const dir = path.resolve(process.argv[2]), OUT = path.join(here, "../assets/art/");
  const all = fs.readdirSync(dir).filter((f) => /^[ubgxwn]_.*\.png$/.test(f)).map((f) => f.slice(0, -4));
  const results = {}; let next = 0; const t0 = Date.now();
  await Promise.all(Array.from({ length: Math.min(4, os.cpus().length) }, () => new Promise((ok, bad) => {
    const w = new Worker(fileURLToPath(import.meta.url)); const go = () => { if (next < all.length) { const name = all[next++]; w.postMessage({ dir, name }); } else { w.terminate(); ok(); } };
    w.on("message", (m) => { if (m.error) return bad(new Error(m.error)); results[m.name] = m.out; go(); }); w.on("error", bad); go(); })));
  console.log(all.length, "sheets cut in", ((Date.now() - t0) / 1000).toFixed(1), "s");
  const sprites = all.flatMap((n) => results[n]); const uniq = []; const seen = new Map();
  for (const s of sprites) { const k = s.w + "x" + s.h + ":" + Buffer.from(s.rgba.buffer, s.rgba.byteOffset, s.rgba.length).toString("latin1").slice(0, 4000) + s.rgba.length; if (seen.has(k)) s.same = seen.get(k); else { seen.set(k, s); uniq.push(s); } }
  const W = 4096, H = Math.ceil(pack(uniq, W, 8) / 256) * 256, base = Buffer.alloc(W * H * 4), cloth = Buffer.alloc(W * H * 4);
  for (const s of uniq) { const rg = Buffer.from(s.rgba), c = s.cloth && Buffer.from(s.cloth);
    for (let y = 0; y < s.h; y++) { rg.copy(base, ((s.y + y) * W + s.x) * 4, y * s.w * 4, (y + 1) * s.w * 4);
      if (c) for (let x = 0; x < s.w; x++) { const j = (y * s.w + x) * 2, i = ((s.y + y) * W + s.x + x) * 4; cloth[i] = cloth[i + 1] = cloth[i + 2] = c[j]; cloth[i + 3] = c[j + 1]; } }
    bleed(base, W, H, s.x, s.y, s.w, s.h, 4, 4); }
  await save(OUT + "atlas.webp", base, W, H, 92); await save(OUT + "cloth.webp", cloth, W, H, 90);
  // Units first, eight frames each in order, so a unit is one base index.
  const byKey = new Map(sprites.map((s) => [s.key, s])), list = [], names = {}, sets = {};
  const add = (s) => { const r = s.same ?? s; list.push([r.x, r.y, r.w, r.h, +s.ax.toFixed(2), +s.ay.toFixed(2), s.ppu]); return list.length - 1; };
  for (const s of sprites) { const m = s.key.match(/^u\.(.+)\.0$/); if (m) { sets[m[1]] = list.length; for (let f = 0; f < 8; f++) add(byKey.get(`u.${m[1]}.${f}`)); } }
  for (const s of sprites) if (!s.key.startsWith("u.")) names[s.key] = add(s);
  // UI sheet: icons, emblems, portraits.
  const ui = [], cut = async (sheet, cols, rows, keys, size, inset = 0, trim = true) => {
    const im = await loadImage(path.join(dir, sheet + ".png")), cw = im.width / cols, ch = im.height / rows, cv = createCanvas(im.width, im.height), g = cv.getContext("2d"); g.drawImage(im, 0, 0); const px = g.getImageData(0, 0, im.width, im.height).data;
    keys.forEach((key, i) => { let x0 = Math.round((i % cols) * cw + inset), y0 = Math.round(((i / cols) | 0) * ch + inset), x1 = Math.round(x0 + cw - inset * 2), y1 = Math.round(y0 + ch - inset * 2);
      if (trim) { let a = 1e9, b = 1e9, c = -1, d = -1; for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) if (px[(y * im.width + x) * 4 + 3] > 24) { a = Math.min(a, x); c = Math.max(c, x); b = Math.min(b, y); d = Math.max(d, y); }
        const s = Math.max(c - a, d - b) + 6, cx = (a + c) / 2, cy = (b + d) / 2; x0 = cx - s / 2; y0 = cy - s / 2; x1 = x0 + s; y1 = y0 + s; }
      // Halve repeatedly for a clean reduction.
      let sc = createCanvas(Math.round(x1 - x0), Math.round(y1 - y0)); sc.getContext("2d").drawImage(im, -x0, -y0);
      while (sc.width > size * 2) { const n = createCanvas(sc.width >> 1, sc.height >> 1), h = n.getContext("2d"); h.imageSmoothingQuality = "high"; h.drawImage(sc, 0, 0, n.width, n.height); sc = n; }
      ui.push({ key, src: sc, w: size, h: size }); }); };
  await cut("i_icons", 4, 4, ["food", "wood", "gold", "pop", "attack", "armor", "build", "move", "stop", "rally", "idle", "age", "research", "heal", "garrison", "delete"], 96);
  await cut("i_emblem", 3, 2, ["kingdom", "legion", "norse", "shogunate", "khanate", "ascendancy"].map((f) => "emblem." + f), 224);
  await cut("p_commanders", 3, 3, ["steward", "quartermaster", "architect", "marshal", "magnate", "drillmaster", "warden", "banneret", "warpriest"].map((c) => "commander." + c), 280, 8, false);
  const UH = Math.ceil(pack(ui, 1024, 4) / 64) * 64, uc = createCanvas(1024, UH), ug = uc.getContext("2d"); ug.imageSmoothingQuality = "high"; const uiMap = {};
  for (const s of ui) { ug.drawImage(s.src, s.x, s.y, s.w, s.h); uiMap[s.key] = [s.x, s.y, s.w, s.h]; }
  fs.writeFileSync(OUT + "ui.webp", await uc.encode("webp", 92)); console.log("ui.webp 1024x" + UH);
  const T = ["grass", "forest", "dirt", "sand", "dry", "rock", "snow", "marsh", "hill"];
  for (const t of T) { const im = await loadImage(path.join(dir, "t_" + t + ".png")), c = createCanvas(512, 512), g = c.getContext("2d"); g.imageSmoothingQuality = "high"; g.drawImage(im, 0, 0, 512, 512); fs.writeFileSync(OUT + `ground_${t}.webp`, await c.encode("webp", 88)); }
  { const im = await loadImage(path.join(dir, "p_menu.png")), c = createCanvas(2560, 1440), g = c.getContext("2d"); g.imageSmoothingQuality = "high"; const s = Math.max(2560 / im.width, 1440 / im.height); g.drawImage(im, (2560 - im.width * s) / 2, (1440 - im.height * s) / 2, im.width * s, im.height * s); fs.writeFileSync(OUT + "menu.webp", await c.encode("webp", 86)); }
  fs.writeFileSync(OUT + "atlas.json", JSON.stringify({ w: W, h: H, sets, names, ui: uiMap, sprites: list }));
  console.log(Object.keys(sets).length, "unit sets,", Object.keys(names).length, "other sprites,", uniq.length, "images packed;", ((Date.now() - t0) / 1000).toFixed(1), "s");
}

if (isMainThread) main().catch((e) => { console.error(e); process.exit(1); });
else parentPort.on("message", async (m) => { try { const out = await bakeSheet(m); parentPort.postMessage({ name: m.name, out }); } catch (e) { parentPort.postMessage({ error: m.name + ": " + e.stack }); } });
