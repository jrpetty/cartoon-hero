// Bakes the interface's frames (panels, buttons, slots) into one nine-patch
// sheet, assets/art/skin.png, drawn by render/frames.gd.
//   node tools/bake_skin.mjs
import { createRequire } from "module";
import { fileURLToPath } from "url";
import fs from "fs";
import path from "path";
const { chromium } = createRequire(import.meta.url)("playwright");
const OUT = path.join(path.dirname(fileURLToPath(import.meta.url)), "../assets/art/skin.png");

// Keep in step with render/frames.gd: 160 px cells, 8 a row, in this order.
const page = await (await chromium.launch()).newPage();
const url = await page.evaluate(() => {
  const C = 160, PAD = 14, S = 3; // S px per interface unit
  const cv = document.createElement("canvas"); cv.width = C * 8; cv.height = C * 2;
  const g = cv.getContext("2d");
  const lin = (y0, y1, stops) => { const l = g.createLinearGradient(0, y0, 0, y1); stops.forEach(([a, c]) => l.addColorStop(a, c)); return l; };
  const rr = (x, y, w, h, r) => { g.beginPath(); g.roundRect(x, y, w, h, r); };
  const metal = (y0, y1, hi, mid, lo) => lin(y0, y1, [[0, hi], [0.35, mid], [0.62, lo], [1, mid]]);
  const GOLD = ["#f6dc98", "#bd8b3c", "#6d4717"], BRASS = ["#c9a86a", "#8a6836", "#4a3214"], STEEL = ["#8d8778", "#5f594d", "#35312a"], RED = ["#f0a184", "#a8452f", "#571b12"];
  function cell(i, draw) { g.save(); g.translate((i % 8) * C, Math.floor(i / 8) * C); g.beginPath(); g.rect(0, 0, C, C); g.clip(); draw(PAD, PAD, C - PAD * 2); g.restore(); }
  function shadow(x, y, w, r, a, dy = 5, blur = 9) { g.save(); g.shadowColor = `rgba(0,0,0,${a})`; g.shadowBlur = blur; g.shadowOffsetY = dy; g.fillStyle = "#000"; rr(x + 2, y + 2, w - 4, w - 4, r); g.fill(); g.restore(); }
  // Darker toward the rim, as if the light sat over the middle.
  function inner(x, y, w, r, c, blur, lw = 6) { g.save(); rr(x, y, w, w, r); g.clip(); g.shadowColor = c; g.shadowBlur = blur; g.strokeStyle = c; g.lineWidth = lw; rr(x - lw / 2, y - lw / 2, w + lw, w + lw, r + 2); g.stroke(); g.stroke(); g.restore(); }

  function panel(light) { return (x, y, w) => {
    const r = 15;
    shadow(x, y, w, r, 0.75);
    g.fillStyle = light ? lin(y, y + w, [[0, "rgba(74,57,35,0.97)"], [0.5, "rgba(56,42,26,0.97)"], [1, "rgba(40,29,18,0.97)"]]) : lin(y, y + w, [[0, "rgba(45,34,22,0.95)"], [0.5, "rgba(31,23,14,0.95)"], [1, "rgba(20,14,8,0.95)"]]);
    // Clear what the shadow painted inside, so the panel's own alpha counts.
    g.save(); rr(x, y, w, w, r); g.clip(); g.clearRect(x, y, w, w); g.fillRect(x, y, w, w); g.restore();
    inner(x, y, w, r, "rgba(0,0,0,0.55)", 22);
    g.lineWidth = 7; g.strokeStyle = "#120b05"; rr(x + 3.5, y + 3.5, w - 7, w - 7, r - 2); g.stroke();
    g.lineWidth = 3.4; g.strokeStyle = metal(y, y + w, ...BRASS); rr(x + 3.7, y + 3.7, w - 7.4, w - 7.4, r - 2); g.stroke();
    g.lineWidth = 1.3; g.strokeStyle = "rgba(214,172,96,0.32)"; rr(x + 12, y + 12, w - 24, w - 24, r - 8); g.stroke();
    // A brass plate with a stud on every corner.
    for (const [sx, sy] of [[0, 0], [1, 0], [0, 1], [1, 1]]) {
      g.save(); g.translate(sx ? x + w : x, sy ? y + w : y); g.scale(sx ? -1 : 1, sy ? -1 : 1);
      g.beginPath(); g.moveTo(1, 13); g.quadraticCurveTo(1, 1, 13, 1); g.lineTo(38, 1); g.quadraticCurveTo(31, 8, 21, 9); g.quadraticCurveTo(12, 11, 9, 21); g.quadraticCurveTo(8, 31, 1, 38); g.closePath();
      g.fillStyle = sy ? "#8c6530" : "#d3a95c"; g.fill(); g.lineWidth = 1.6; g.strokeStyle = "#241505"; g.stroke();
      g.beginPath(); g.arc(10.5, 10.5, 3.6, 0, 7); g.fillStyle = sy ? "#c99b50" : "#ffeab4"; g.fill(); g.lineWidth = 1.1; g.strokeStyle = "rgba(50,28,6,0.8)"; g.stroke();
      g.restore();
    }
  }; }

  function button([top, mid, bot], rim, o = {}) { return (x, y, w) => {
    const r = 15, yy = y + (o.down ? 3 : 0), h = w - (o.down ? 3 : 0);
    if (o.glow) { g.save(); g.shadowColor = o.glow; g.shadowBlur = 13; g.fillStyle = o.glow; rr(x + 3, y + 3, w - 6, w - 6, r); g.fill(); g.restore(); }
    if (!o.flat) shadow(x, yy, w - (o.down ? 3 : 0), r, o.down ? 0.4 : 0.6, 4, 6);
    g.save(); g.translate(0, yy); g.scale(1, h / w); g.translate(0, -y);
    rr(x, y, w, w, r); g.fillStyle = lin(y, y + w, o.down ? [[0, bot], [1, mid]] : [[0, top], [0.48, mid], [0.52, mid], [1, bot]]); g.fill();
    if (!o.flat && !o.down) { g.save(); rr(x, y, w, w, r); g.clip(); g.fillStyle = lin(y, y + 40, [[0, "rgba(255,244,214,0.20)"], [1, "rgba(255,244,214,0)"]]); g.fillRect(x, y, w, 40); g.restore(); }
    if (o.down) inner(x, y, w, r, "rgba(0,0,0,0.6)", 14);
    g.lineWidth = 6; g.strokeStyle = "rgba(16,9,3,0.9)"; rr(x + 3, y + 3, w - 6, w - 6, r - 2); g.stroke();
    g.lineWidth = o.rim ?? 3; g.strokeStyle = metal(y, y + w, ...rim); rr(x + 3.4, y + 3.4, w - 6.8, w - 6.8, r - 2); g.stroke();
    g.restore();
  }; }
  const PLAIN = ["#5b5040", "#453b2d", "#322a1f"], PLAINH = ["#776851", "#5a4d39", "#40362a"], ACC = ["#b37a2a", "#8c581a", "#643b10"], ACCH = ["#d99a3a", "#ab6f22", "#7a4a14"], BAD = ["#8b3527", "#6b261c", "#481711"], BADH = ["#b24a36", "#86301f", "#5a1d14"];
  [panel(false), panel(true),
    button(PLAIN, BRASS), button(PLAINH, GOLD, { glow: "rgba(255,206,120,0.45)" }), button(PLAIN, GOLD, { down: true }),
    button(ACC, GOLD, { rim: 3.8 }), button(ACCH, ["#fff0c0", "#e2b25a", "#93641f"], { rim: 3.8, glow: "rgba(255,196,90,0.7)" }), button(ACC, GOLD, { down: true, rim: 3.8 }),
    button(BAD, RED), button(BADH, RED, { glow: "rgba(255,120,80,0.5)" }), button(BAD, RED, { down: true }),
    button(["#2c2720", "#27221b", "#221d17"], STEEL, { flat: true, rim: 2 }),
    // A sunken slot (command card cells, item sockets, portraits).
    (x, y, w) => { const r = 12; rr(x, y, w, w, r); g.fillStyle = lin(y, y + w, [[0, "rgba(14,10,6,0.92)"], [1, "rgba(30,23,15,0.92)"]]); g.fill(); inner(x, y, w, r, "rgba(0,0,0,0.8)", 18); g.lineWidth = 2.6; g.strokeStyle = metal(y, y + w, "#4f3a1c", "#7d5f31", "#b08a4c"); rr(x + 1.5, y + 1.5, w - 3, w - 3, r - 1); g.stroke(); },
    // A tooltip's plate.
    (x, y, w) => { const r = 12; shadow(x, y, w, r, 0.8, 5, 11); rr(x, y, w, w, r); g.fillStyle = lin(y, y + w, [[0, "#2a2015"], [1, "#150f08"]]); g.fill(); g.lineWidth = 2.6; g.strokeStyle = metal(y, y + w, ...GOLD); rr(x + 2.6, y + 2.6, w - 5.2, w - 5.2, r - 2); g.stroke(); },
    // A picture frame: a gold rim with nothing in it, to lay over a portrait.
    (x, y, w) => { const r = 12; g.lineWidth = 9; g.strokeStyle = "#170d04"; rr(x + 4.5, y + 4.5, w - 9, w - 9, r); g.stroke(); g.lineWidth = 5; g.strokeStyle = metal(y, y + w, ...GOLD); rr(x + 4.5, y + 4.5, w - 9, w - 9, r); g.stroke(); g.lineWidth = 1.2; g.strokeStyle = "rgba(255,240,200,0.5)"; rr(x + 3, y + 3, w - 6, w - 6, r); g.stroke(); },
    // A top or bottom bar: no sides.
    (x, y, w) => { const X = 0, W = 160; g.fillStyle = lin(y, y + w, [[0, "rgba(46,35,22,0.97)"], [0.6, "rgba(28,20,12,0.97)"], [1, "rgba(17,11,6,0.97)"]]); g.fillRect(X, y, W, w); g.fillStyle = lin(y, y + 7, [[0, "#1a1007"], [1, "#1a1007"]]); g.fillRect(X, y, W, 7); g.fillRect(X, y + w - 7, W, 7); g.fillStyle = "#c89a4e"; g.fillRect(X, y + 2, W, 3); g.fillRect(X, y + w - 5, W, 3); g.fillStyle = "rgba(0,0,0,0.35)"; g.fillRect(X, y + w, W, 4); g.fillStyle = "rgba(0,0,0,0.16)"; g.fillRect(X, y + w + 4, W, 4); },
  ].forEach((d, i) => cell(i, d));
  return cv.toDataURL("image/png");
});
fs.writeFileSync(OUT, Buffer.from(url.split(",")[1], "base64"));
console.log("skin.png", (fs.statSync(OUT).size / 1024).toFixed(0) + " kB");
process.exit(0);
