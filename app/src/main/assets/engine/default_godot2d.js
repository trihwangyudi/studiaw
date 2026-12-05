// ============================================================================
// GODOT 2D (STUDIO GHIBLI 2D) SHOWCASE: "Bukit Angin Sore & Kincir Taman"
// Menggunakan node Godot2D: ParallaxBackground, ParallaxLayer, Camera2D,
// Skeleton2D + Bone2D (rambut, syal, ekor kucing), GPUParticles2D, GodRays2D,
// serta tektsur cat air (watercolor grain) + halation film anime 35mm.
// ============================================================================
const {
  SceneTree,
  Node2D,
  ParallaxLayer,
  Skeleton2D,
  Bone2D,
  GPUParticles2D,
  drawPaintedCloud,
  drawGodRays,
  drawSwayingGrassRow,
  clamp,
  lerp,
  smoothstep,
} = window.Godot2D;

const tree = new SceneTree(W, H, {
  postFX: {
    paperAlpha: 0.085,
    bloomAlpha: 0.24,
    vignetteAlpha: 0.21,
    warmthAlpha: 0.075,
  },
  backgroundDrawer: (ctx, t, tr) => {
    const w = tr.width;
    const h = tr.height;
    // Langit sore Ghibli: biru cerulean di puncak bergradasi ke krim persik hangat
    const sky = ctx.createLinearGradient(0, 0, 0, h * 0.72);
    sky.addColorStop(0.0, "#4F8CC9");
    sky.addColorStop(0.35, "#7DB6DE");
    sky.addColorStop(0.68, "#CFE7E5");
    sky.addColorStop(0.88, "#F8E5C2");
    sky.addColorStop(1.0, "#F9CFA3");
    ctx.fillStyle = sky;
    ctx.fillRect(0, 0, w, h);

    // Pendar matahari sore lembut di kanan atas
    const sunX = w * 0.82;
    const sunY = h * 0.16;
    const sunGlow = ctx.createRadialGradient(sunX, sunY, 10, sunX, sunY, Math.max(w, h) * 0.45);
    sunGlow.addColorStop(0, "rgba(255, 250, 224, 0.92)");
    sunGlow.addColorStop(0.2, "rgba(255, 232, 175, 0.48)");
    sunGlow.addColorStop(1, "rgba(255, 215, 160, 0)");
    ctx.fillStyle = sunGlow;
    ctx.fillRect(0, 0, w, h);

    // Bulan sabit tipis di langit biru kiri atas (ciri khas sore anime)
    ctx.save();
    ctx.translate(w * 0.17, h * 0.16);
    ctx.globalAlpha = 0.42;
    ctx.fillStyle = "#FFFDF2";
    ctx.beginPath();
    ctx.arc(0, 0, Math.min(w, h) * 0.028, 0, Math.PI * 2);
    ctx.fill();
    ctx.globalCompositeOperation = "destination-out";
    ctx.beginPath();
    ctx.arc(Math.min(w, h) * 0.011, -Math.min(w, h) * 0.005, Math.min(w, h) * 0.025, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  },
});

// ---------------------------------------------------------------------------
// 1. PARALLAX LAYER 0.08: Awan Kumulus Besar Cat Air + Burung Kecil Melintas
// ---------------------------------------------------------------------------
const cloudLayer = new ParallaxLayer({
  motionScaleX: 0.08,
  motionScaleY: 0.05,
  zIndex: 1,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;
    const drift1 = ((t * 11) % (w + 460)) - 230;
    const drift2 = ((t * 7 + w * 0.48) % (w + 520)) - 260;
    const drift3 = ((t * 14 + w * 0.82) % (w + 420)) - 210;

    drawPaintedCloud(ctx, drift1, h * 0.24, Math.min(w, h) / 720 * 1.35, {
      lobes: 7,
      seed: 11,
      topColor: "#FFFDF6",
      midColor: "#F5E9DA",
      shadowColor: "#B7C8E2",
    });
    drawPaintedCloud(ctx, drift2, h * 0.19, Math.min(w, h) / 720 * 1.7, {
      lobes: 8,
      seed: 23,
      topColor: "#FFFFFA",
      midColor: "#F7E9D6",
      shadowColor: "#ADC1DF",
    });
    drawPaintedCloud(ctx, drift3, h * 0.31, Math.min(w, h) / 720 * 0.95, {
      lobes: 5,
      seed: 37,
      topColor: "#FFF9EE",
      midColor: "#F3DFC8",
      shadowColor: "#C5C8E0",
    });

    // Sekawanan burung putih jauh terbang santai
    ctx.save();
    ctx.strokeStyle = "rgba(65, 76, 102, 0.72)";
    ctx.lineWidth = 1.6;
    ctx.lineCap = "round";
    for (let b = 0; b < 5; b++) {
      const bx = ((t * 28 + b * 26 + w * 0.12) % (w + 120)) - 60;
      const by = h * 0.22 + Math.sin(t * 1.4 + b) * 8 + b * 7;
      const wing = Math.sin(t * 7.5 + b * 0.9) * 5;
      ctx.beginPath();
      ctx.moveTo(bx - 8, by + wing);
      ctx.quadraticCurveTo(bx - 3, by - 3, bx, by);
      ctx.quadraticCurveTo(bx + 3, by - 3, bx + 8, by + wing);
      ctx.stroke();
    }
    ctx.restore();
  },
});
tree.parallax.addChild(cloudLayer);

// ---------------------------------------------------------------------------
// 2. PARALLAX LAYER 0.18: Pegunungan Biru-Lavender & Danau Berkilau
// ---------------------------------------------------------------------------
const mountainLayer = new ParallaxLayer({
  motionScaleX: 0.18,
  motionScaleY: 0.1,
  zIndex: 2,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;

    // Punggung gunung paling jauh
    const mg1 = ctx.createLinearGradient(0, h * 0.34, 0, h * 0.68);
    mg1.addColorStop(0, "#7C97BC");
    mg1.addColorStop(1, "#BACCD9");
    ctx.fillStyle = mg1;
    ctx.beginPath();
    ctx.moveTo(-120, h * 0.72);
    ctx.lineTo(-120, h * 0.5);
    ctx.quadraticCurveTo(w * 0.14, h * 0.36, w * 0.34, h * 0.48);
    ctx.quadraticCurveTo(w * 0.54, h * 0.34, w * 0.75, h * 0.45);
    ctx.quadraticCurveTo(w * 0.94, h * 0.37, w + 140, h * 0.49);
    ctx.lineTo(w + 140, h * 0.72);
    ctx.closePath();
    ctx.fill();

    // Kabut lembah tipis
    const mist = ctx.createLinearGradient(0, h * 0.47, 0, h * 0.62);
    mist.addColorStop(0, "rgba(247, 236, 214, 0)");
    mist.addColorStop(0.5, "rgba(247, 236, 214, 0.36)");
    mist.addColorStop(1, "rgba(182, 206, 198, 0)");
    ctx.fillStyle = mist;
    ctx.fillRect(-100, h * 0.46, w + 200, h * 0.18);

    // Gunung lapis kedua (hijau-kebiruan lembut)
    const mg2 = ctx.createLinearGradient(0, h * 0.44, 0, h * 0.72);
    mg2.addColorStop(0, "#638D83");
    mg2.addColorStop(1, "#90B49D");
    ctx.fillStyle = mg2;
    ctx.beginPath();
    ctx.moveTo(-120, h * 0.75);
    ctx.lineTo(-120, h * 0.56);
    ctx.quadraticCurveTo(w * 0.22, h * 0.45, w * 0.45, h * 0.56);
    ctx.quadraticCurveTo(w * 0.72, h * 0.46, w + 140, h * 0.58);
    ctx.lineTo(w + 140, h * 0.75);
    ctx.closePath();
    ctx.fill();

    // Pantulan danau lembah + riak cahaya emas
    const lakeY = h * 0.575;
    const lakeG = ctx.createLinearGradient(0, lakeY, 0, lakeY + h * 0.08);
    lakeG.addColorStop(0, "#8FB8C9");
    lakeG.addColorStop(1, "#CBE0DC");
    ctx.fillStyle = lakeG;
    ctx.fillRect(-100, lakeY, w + 200, h * 0.075);

    ctx.save();
    for (let s = 0; s < 14; s++) {
      const rx = w * (0.45 + s * 0.032) + Math.sin(t * 1.9 + s) * 8;
      const ry = lakeY + 6 + (s % 4) * 5;
      const rw = 14 + Math.sin(t * 2.8 + s * 1.7) * 7;
      ctx.fillStyle = "rgba(255, 245, 205, 0.65)";
      ctx.fillRect(rx, ry, Math.max(4, rw), 2);
    }
    ctx.restore();
  },
});
tree.parallax.addChild(mountainLayer);

// ---------------------------------------------------------------------------
// 3. PARALLAX LAYER 0.42: Bukit Padang Rumput, Bayangan Awan & Rumpun Pohon
// ---------------------------------------------------------------------------
function drawPaintedTreeCluster(ctx, cx, cy, s, tintShift = 0) {
  ctx.save();
  ctx.translate(cx, cy);
  ctx.scale(s, s);
  // Batang tipis
  ctx.fillStyle = "#5B4438";
  ctx.fillRect(-4, 0, 8, 28);
  // Kanopi cat air berlapis
  const dark = tintShift > 0 ? "#2D5A36" : "#35653B";
  const mid = tintShift > 0 ? "#4D8A45" : "#599449";
  const hi = "#98C95A";
  const puffs = [
    [-18, -6, 20],
    [16, -4, 19],
    [0, -18, 24],
    [-8, -28, 16],
    [12, -22, 15],
  ];
  ctx.fillStyle = dark;
  puffs.forEach(([x, y, r]) => {
    ctx.beginPath();
    ctx.arc(x, y + 4, r, 0, Math.PI * 2);
    ctx.fill();
  });
  ctx.fillStyle = mid;
  puffs.forEach(([x, y, r]) => {
    ctx.beginPath();
    ctx.arc(x + 1, y - 2, r * 0.88, 0, Math.PI * 2);
    ctx.fill();
  });
  ctx.fillStyle = hi;
  puffs.slice(1, 4).forEach(([x, y, r]) => {
    ctx.beginPath();
    ctx.arc(x + 5, y - 7, r * 0.5, 0, Math.PI * 2);
    ctx.fill();
  });
  ctx.restore();
}

const midgroundHillLayer = new ParallaxLayer({
  motionScaleX: 0.42,
  motionScaleY: 0.25,
  zIndex: 3,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;

    const hillG = ctx.createLinearGradient(0, h * 0.56, 0, h);
    hillG.addColorStop(0, "#7CB557");
    hillG.addColorStop(0.45, "#5A9346");
    hillG.addColorStop(1, "#3D6C36");
    ctx.fillStyle = hillG;
    ctx.beginPath();
    ctx.moveTo(-140, h);
    ctx.lineTo(-140, h * 0.65);
    ctx.quadraticCurveTo(w * 0.25, h * 0.55, w * 0.58, h * 0.62);
    ctx.quadraticCurveTo(w * 0.85, h * 0.57, w + 160, h * 0.64);
    ctx.lineTo(w + 160, h);
    ctx.closePath();
    ctx.fill();

    // Bayangan awan lembut menyapu lereng bukit (ciri film Ghibli!)
    ctx.save();
    const shadowX = ((t * 22) % (w + 480)) - 240;
    const cg = ctx.createRadialGradient(shadowX, h * 0.67, 20, shadowX, h * 0.67, 220);
    cg.addColorStop(0, "rgba(38, 72, 68, 0.26)");
    cg.addColorStop(1, "rgba(38, 72, 68, 0)");
    ctx.fillStyle = cg;
    ctx.fillRect(-100, h * 0.56, w + 200, h * 0.24);
    ctx.restore();

    // Pohon-pohon rimbun di punggung bukit
    const treeScale = Math.min(w, h) / 720;
    drawPaintedTreeCluster(ctx, w * 0.14, h * 0.62, treeScale * 1.15, 0);
    drawPaintedTreeCluster(ctx, w * 0.22, h * 0.61, treeScale * 0.9, 1);
    drawPaintedTreeCluster(ctx, w * 0.84, h * 0.61, treeScale * 1.25, 0);
    drawPaintedTreeCluster(ctx, w * 0.91, h * 0.63, treeScale * 0.95, 1);
  },
});
tree.parallax.addChild(midgroundHillLayer);

// ---------------------------------------------------------------------------
// 4. PARALLAX LAYER 0.65: Pondok Ghibli, Kincir Angin Berputar, Jemuran & Asap
// ---------------------------------------------------------------------------
const cottageLayer = new ParallaxLayer({
  motionScaleX: 0.65,
  motionScaleY: 0.4,
  zIndex: 4,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;
    const s = Math.min(w, h) / 720;
    const cx = w * 0.66;
    const cy = h * 0.63;

    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(s, s);

    // Bukit tumpuan pondok
    ctx.fillStyle = "#4F8440";
    ctx.beginPath();
    ctx.ellipse(20, 46, 220, 42, -0.04, 0, Math.PI * 2);
    ctx.fill();

    // Menara Kincir Angin Tua
    ctx.fillStyle = "#EFE2CA";
    ctx.strokeStyle = "#3E2D24";
    ctx.lineWidth = 2.2;
    ctx.beginPath();
    ctx.moveTo(82, 34);
    ctx.lineTo(94, -56);
    ctx.lineTo(120, -56);
    ctx.lineTo(132, 34);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Atap kerucut kincir terakota
    ctx.fillStyle = "#C95A42";
    ctx.beginPath();
    ctx.moveTo(86, -54);
    ctx.lineTo(107, -86);
    ctx.lineTo(128, -54);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Baling-baling kincir berputar mulus
    ctx.save();
    ctx.translate(107, -44);
    ctx.rotate(t * 0.72);
    for (let b = 0; b < 4; b++) {
      ctx.save();
      ctx.rotate((b * Math.PI) / 2);
      ctx.strokeStyle = "#5D4037";
      ctx.lineWidth = 3.2;
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.lineTo(0, -68);
      ctx.stroke();

      ctx.fillStyle = "rgba(255, 248, 232, 0.92)";
      ctx.strokeStyle = "#6D4C41";
      ctx.lineWidth = 1.4;
      ctx.beginPath();
      ctx.rect(2, -64, 16, 46);
      ctx.fill();
      ctx.stroke();
      ctx.restore();
    }
    ctx.fillStyle = "#4E342E";
    ctx.beginPath();
    ctx.arc(0, 0, 5.5, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();

    // Pondok utama (dinding plester krem + rangka kayu)
    ctx.fillStyle = "#F4E5CE";
    ctx.strokeStyle = "#3E2D24";
    ctx.lineWidth = 2.2;
    ctx.beginPath();
    ctx.rect(-78, -22, 118, 60);
    ctx.fill();
    ctx.stroke();

    // Bayangan sisi kanan dinding
    ctx.fillStyle = "rgba(155, 134, 118, 0.28)";
    ctx.fillRect(4, -22, 36, 60);

    // Cerobong asap & cincin asap putih mengepul lembut
    ctx.fillStyle = "#A95B48";
    ctx.fillRect(-52, -74, 16, 32);
    ctx.strokeRect(-52, -74, 16, 32);
    for (let sm = 0; sm < 6; sm++) {
      const life = ((t * 0.55 + sm / 6) % 1);
      const sx = -44 - life * 48 + Math.sin(t * 2 + sm) * 6;
      const sy = -80 - life * 64;
      const sr = 5 + life * 16;
      ctx.fillStyle = "rgba(255, 252, 246, " + (0.48 * (1 - life)) + ")";
      ctx.beginPath();
      ctx.arc(sx, sy, sr, 0, Math.PI * 2);
      ctx.fill();
    }

    // Atap genteng merah terakota
    ctx.fillStyle = "#C8553D";
    ctx.beginPath();
    ctx.moveTo(-92, -18);
    ctx.lineTo(-19, -62);
    ctx.lineTo(54, -18);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Jendela menyala kuning hangat
    ctx.fillStyle = "#FFD166";
    ctx.fillRect(-52, -4, 24, 22);
    ctx.strokeRect(-52, -4, 24, 22);
    ctx.beginPath();
    ctx.moveTo(-40, -4);
    ctx.lineTo(-40, 18);
    ctx.moveTo(-52, 7);
    ctx.lineTo(-28, 7);
    ctx.stroke();

    // Pintu kayu lengkung
    ctx.fillStyle = "#7D523A";
    ctx.beginPath();
    ctx.roundRect(-8, 4, 22, 34, [10, 10, 0, 0]);
    ctx.fill();
    ctx.stroke();

    // Tali jemuran berkibar tertiup angin
    ctx.strokeStyle = "#5D4037";
    ctx.lineWidth = 1.4;
    ctx.beginPath();
    ctx.moveTo(-132, 8);
    ctx.quadraticCurveTo(-104, 18, -78, 6);
    ctx.stroke();
    const clothColors = ["#FFF9C4", "#90CAF9", "#F48FB1"];
    for (let c = 0; c < 3; c++) {
      const clx = -122 + c * 16;
      const sway = Math.sin(t * 4.4 + c * 0.9) * 5;
      ctx.fillStyle = clothColors[c];
      ctx.beginPath();
      ctx.moveTo(clx, 11);
      ctx.lineTo(clx + 11, 11);
      ctx.lineTo(clx + 12 + sway, 26);
      ctx.lineTo(clx + sway, 25);
      ctx.closePath();
      ctx.fill();
    }

    ctx.restore();
  },
});
tree.parallax.addChild(cottageLayer);

// ---------------------------------------------------------------------------
// 5. WORLD LAYER: Bukit Dekat + Gadis Anime Cel-Shaded (Skeleton2D) + Kucing Hitam
// ---------------------------------------------------------------------------
const scarfSkeleton = new Skeleton2D([
  new Bone2D({ length: 14, restAngle: 2.75, widthStart: 13, widthEnd: 11, windWeight: 0.7, phase: 0.0 }),
  new Bone2D({ length: 16, restAngle: -0.15, widthStart: 11, widthEnd: 9.5, windWeight: 0.95, phase: 0.6 }),
  new Bone2D({ length: 16, restAngle: 0.1, widthStart: 9.5, widthEnd: 8, windWeight: 1.15, phase: 1.2 }),
  new Bone2D({ length: 15, restAngle: 0.08, widthStart: 8, widthEnd: 6, windWeight: 1.35, phase: 1.8 }),
  new Bone2D({ length: 13, restAngle: 0.05, widthStart: 6, widthEnd: 3.5, windWeight: 1.5, phase: 2.4 }),
]);

const hairBackSkeleton = new Skeleton2D([
  new Bone2D({ length: 15, restAngle: 2.35, widthStart: 24, widthEnd: 20, windWeight: 0.55, phase: 0.2 }),
  new Bone2D({ length: 16, restAngle: 0.12, widthStart: 20, widthEnd: 15, windWeight: 0.85, phase: 0.8 }),
  new Bone2D({ length: 16, restAngle: 0.1, widthStart: 15, widthEnd: 9, windWeight: 1.15, phase: 1.4 }),
  new Bone2D({ length: 13, restAngle: 0.06, widthStart: 9, widthEnd: 3, windWeight: 1.35, phase: 2.0 }),
]);

const hairSideSkeleton = new Skeleton2D([
  new Bone2D({ length: 12, restAngle: 2.1, widthStart: 10, widthEnd: 7, windWeight: 0.6, phase: 0.5 }),
  new Bone2D({ length: 13, restAngle: 0.18, widthStart: 7, widthEnd: 4, windWeight: 1.0, phase: 1.1 }),
  new Bone2D({ length: 11, restAngle: 0.1, widthStart: 4, widthEnd: 1.5, windWeight: 1.3, phase: 1.7 }),
]);

const catTailSkeleton = new Skeleton2D([
  new Bone2D({ length: 9, restAngle: -1.1, widthStart: 6, widthEnd: 5.5, windWeight: 0.4, phase: 0.0 }),
  new Bone2D({ length: 9, restAngle: -0.45, widthStart: 5.5, widthEnd: 5, windWeight: 0.65, phase: 0.7 }),
  new Bone2D({ length: 9, restAngle: 0.35, widthStart: 5, widthEnd: 4.2, windWeight: 0.9, phase: 1.4 }),
  new Bone2D({ length: 8, restAngle: 0.55, widthStart: 4.2, widthEnd: 3.0, windWeight: 1.1, phase: 2.1 }),
]);

const heroHillAndCharacters = new Node2D({
  name: "HeroHillAndCharacters",
  zIndex: 10,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;
    const s = Math.min(w, h) / 720;

    // Lereng bukit utama di kiri-tengah
    const fgHill = ctx.createLinearGradient(0, h * 0.64, 0, h);
    fgHill.addColorStop(0, "#81BF53");
    fgHill.addColorStop(0.35, "#5A9B43");
    fgHill.addColorStop(1, "#2F5C2C");
    ctx.fillStyle = fgHill;
    ctx.beginPath();
    ctx.moveTo(-120, h + 60);
    ctx.lineTo(-120, h * 0.7);
    ctx.quadraticCurveTo(w * 0.28, h * 0.63, w * 0.64, h * 0.79);
    ctx.quadraticCurveTo(w * 0.88, h * 0.85, w + 140, h * 0.78);
    ctx.lineTo(w + 140, h + 60);
    ctx.closePath();
    ctx.fill();

    // Jalan setapak tanah hangat di bukit
    ctx.fillStyle = "#D8B98E";
    ctx.beginPath();
    ctx.moveTo(w * 0.41, h * 0.73);
    ctx.quadraticCurveTo(w * 0.54, h * 0.79, w * 0.65, h);
    ctx.lineTo(w * 0.56, h);
    ctx.quadraticCurveTo(w * 0.46, h * 0.81, w * 0.37, h * 0.74);
    ctx.closePath();
    ctx.fill();

    // Rumput lapis menengah pada lereng
    drawSwayingGrassRow(ctx, w, h * 0.77, t, {
      count: 72,
      height: 44 * s,
      seed: 101,
      colorDark: "#386D33",
      colorTip: "#9ED05A",
      windSpeed: 2.3,
      gust: 1.0 + Math.sin(t * 0.85) * 0.25,
      flowers: true,
    });

    // Solusi fisika angin pada semua Skeleton2D!
    const gust = 0.85 + Math.sin(t * 0.9) * 0.35 + Math.sin(t * 2.1) * 0.15;
    scarfSkeleton.solveWind(t, -0.25, gust, 0.78);
    hairBackSkeleton.solveWind(t, -0.2, gust * 0.85, 0.7);
    hairSideSkeleton.solveWind(t, -0.18, gust * 0.9, 0.72);
    catTailSkeleton.solveWind(t * 0.85, Math.sin(t * 1.4) * 0.35, 0.7, 0.68);

    // Posisi karakter di puncak bukit kiri-tengah
    const charX = w * 0.31;
    const charY = h * 0.73;
    const ink = "#372620";

    ctx.save();
    ctx.translate(charX, charY);
    ctx.scale(s * 1.28, s * 1.28);

    // --- KUCING HITAM LUCU DI ATAS BATU BERLUMUT ---
    ctx.save();
    ctx.translate(64, 14);
    // Batu berlumut
    ctx.fillStyle = "#8C8B84";
    ctx.strokeStyle = ink;
    ctx.lineWidth = 1.8;
    ctx.beginPath();
    ctx.ellipse(0, 12, 28, 12, -0.05, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
    ctx.fillStyle = "#629747";
    ctx.beginPath();
    ctx.ellipse(-8, 5, 13, 5, -0.1, 0, Math.PI * 2);
    ctx.fill();

    // Ekor kucing Skeleton2D
    catTailSkeleton.drawRibbon(ctx, 11, 4, 0, "#24222A", "#15141A", 1.2);
    // Badan kucing
    ctx.fillStyle = "#24222A";
    ctx.strokeStyle = "#15141A";
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.ellipse(0, -4, 12, 14, 0.08, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
    // Pita merah di leher kucing
    ctx.fillStyle = "#E53935";
    ctx.fillRect(-8, -14, 16, 4);
    // Kepala & telinga besar khas kucing Ghibli
    const catHeadBob = Math.sin(t * 2.1) * 1.1;
    ctx.save();
    ctx.translate(-2, -22 + catHeadBob);
    ctx.fillStyle = "#24222A";
    ctx.beginPath();
    ctx.moveTo(-10, -4);
    ctx.lineTo(-14, -22);
    ctx.lineTo(-2, -10);
    ctx.closePath();
    ctx.moveTo(10, -4);
    ctx.lineTo(14, -22);
    ctx.lineTo(2, -10);
    ctx.closePath();
    ctx.fill();
    ctx.fillStyle = "#D87A88";
    ctx.beginPath();
    ctx.moveTo(-9, -6);
    ctx.lineTo(-12, -17);
    ctx.lineTo(-4, -9);
    ctx.closePath();
    ctx.moveTo(9, -6);
    ctx.lineTo(12, -17);
    ctx.lineTo(4, -9);
    ctx.closePath();
    ctx.fill();
    ctx.fillStyle = "#24222A";
    ctx.beginPath();
    ctx.arc(0, 0, 11.5, 0, Math.PI * 2);
    ctx.fill();

    // Mata kucing berkedip alami
    const catBlinkPhase = (t + 1.4) % 4.6;
    const catEyeOpen = catBlinkPhase > 0.14;
    if (catEyeOpen) {
      ctx.fillStyle = "#FFD54F";
      ctx.beginPath();
      ctx.ellipse(-4.2, -1, 2.8, 3.2, 0, 0, Math.PI * 2);
      ctx.ellipse(4.2, -1, 2.8, 3.2, 0, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = "#111";
      ctx.beginPath();
      ctx.ellipse(-4.2, -1, 1.1, 2.5, 0, 0, Math.PI * 2);
      ctx.ellipse(4.2, -1, 1.1, 2.5, 0, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = "#FFF";
      ctx.beginPath();
      ctx.arc(-5, -2.2, 0.9, 0, Math.PI * 2);
      ctx.arc(3.4, -2.2, 0.9, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.strokeStyle = "#FFD54F";
      ctx.lineWidth = 1.4;
      ctx.beginPath();
      ctx.moveTo(-6.5, -1);
      ctx.lineTo(-2, -1);
      ctx.moveTo(2, -1);
      ctx.lineTo(6.5, -1);
      ctx.stroke();
    }
    ctx.restore();
    ctx.restore();

    // --- GADIS ANIME 2D CEL-SHADED ---
    const breath = Math.sin(t * 2.15) * 1.8;
    const swayBody = Math.sin(t * 1.2) * 0.025;

    // Bayangan lembut di rumput
    ctx.fillStyle = "rgba(33, 62, 29, 0.36)";
    ctx.beginPath();
    ctx.ellipse(0, 24, 30, 8, 0, 0, Math.PI * 2);
    ctx.fill();

    ctx.save();
    ctx.rotate(swayBody);

    // Rambut belakang berkibar (Skeleton2D)
    hairBackSkeleton.drawRibbon(ctx, -6, -78 + breath, 0, "#5C3A2B", ink, 1.8);

    // Syal / Pita Koral berkibar (Skeleton2D)
    scarfSkeleton.drawRibbon(ctx, -6, -54 + breath, 0, "#EA5B49", ink, 1.7);

    // Kaki & Sepatu Mary-Jane
    ctx.fillStyle = "#FAD7BD";
    ctx.strokeStyle = ink;
    ctx.lineWidth = 1.6;
    ctx.fillRect(-12, 4, 8, 18);
    ctx.strokeRect(-12, 4, 8, 18);
    ctx.fillRect(4, 4, 8, 18);
    ctx.strokeRect(4, 4, 8, 18);

    ctx.fillStyle = "#5D3B2C";
    ctx.beginPath();
    ctx.ellipse(-7, 22, 7.5, 4, 0, 0, Math.PI * 2);
    ctx.ellipse(9, 22, 7.5, 4, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Gaun biru langit Ghibli (berayun kena angin)
    const dressWind = Math.sin(t * 3.1) * 4.5 + 4;
    ctx.fillStyle = "#5D96CE";
    ctx.beginPath();
    ctx.moveTo(-14, -46 + breath);
    ctx.lineTo(14, -46 + breath);
    ctx.quadraticCurveTo(22 - dressWind * 0.3, -14, 24 - dressWind, 8);
    ctx.quadraticCurveTo(0, 14, -26 - dressWind * 0.7, 7);
    ctx.quadraticCurveTo(-20, -14, -14, -46 + breath);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Cel shading bayangan lipatan gaun
    ctx.fillStyle = "rgba(42, 74, 118, 0.34)";
    ctx.beginPath();
    ctx.moveTo(-14, -46 + breath);
    ctx.lineTo(-3, -46 + breath);
    ctx.lineTo(-10 - dressWind * 0.6, 10);
    ctx.lineTo(-26 - dressWind * 0.7, 7);
    ctx.closePath();
    ctx.fill();

    // Blus krem lengan pendek + lengan
    ctx.fillStyle = "#FFF5E4";
    ctx.beginPath();
    ctx.roundRect(-15, -56 + breath, 30, 18, 6);
    ctx.fill();
    ctx.stroke();

    // Lengan kanan menunjuk halus / memegang topi atau angin
    const armWave = Math.sin(t * 1.8) * 0.08;
    ctx.save();
    ctx.translate(14, -50 + breath);
    ctx.rotate(-0.35 + armWave);
    ctx.fillStyle = "#FAD7BD";
    ctx.beginPath();
    ctx.roundRect(-3, 0, 7, 24, 3.5);
    ctx.fill();
    ctx.stroke();
    ctx.restore();

    // Lengan kiri
    ctx.save();
    ctx.translate(-14, -50 + breath);
    ctx.rotate(0.25 - armWave * 0.5);
    ctx.fillStyle = "#FAD7BD";
    ctx.beginPath();
    ctx.roundRect(-4, 0, 7, 23, 3.5);
    ctx.fill();
    ctx.stroke();
    ctx.restore();

    // Syal ikatan di leher
    ctx.fillStyle = "#EA5B49";
    ctx.beginPath();
    ctx.ellipse(0, -54 + breath, 12, 4.8, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Leher & Kepala Anime 2D
    ctx.fillStyle = "#FAD7BD";
    ctx.fillRect(-4, -64 + breath, 8, 10);

    const headTilt = Math.sin(t * 1.1) * 0.045;
    ctx.save();
    ctx.translate(0, -78 + breath);
    ctx.rotate(headTilt);

    // Wajah anime dengan pipi lembut
    ctx.fillStyle = "#FDE0C8";
    ctx.beginPath();
    ctx.arc(0, 0, 17, Math.PI * 0.95, Math.PI * 2.05);
    ctx.quadraticCurveTo(17, 13, 2, 17.5);
    ctx.quadraticCurveTo(0, 18.2, -2, 17.5);
    ctx.quadraticCurveTo(-17, 13, -17, 0);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Rona pipi hangat
    ctx.fillStyle = "rgba(244, 130, 118, 0.34)";
    ctx.beginPath();
    ctx.ellipse(-9, 6, 4.2, 2.3, 0, 0, Math.PI * 2);
    ctx.ellipse(9, 6, 4.2, 2.3, 0, 0, Math.PI * 2);
    ctx.fill();

    // Mata anime besar ekspresif + berkedip otomatis
    const blinkCycle = t % 3.9;
    const isBlinking = blinkCycle > 3.74;
    if (!isBlinking) {
      for (const ex of [-6.5, 6.5]) {
        ctx.fillStyle = "#FFFFFF";
        ctx.beginPath();
        ctx.ellipse(ex, 1, 3.6, 4.4, 0, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = "#4A3228";
        ctx.beginPath();
        ctx.ellipse(ex + 0.5, 1.3, 2.5, 3.5, 0, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = "#FFFFFF";
        ctx.beginPath();
        ctx.arc(ex - 0.6, -0.3, 1.15, 0, Math.PI * 2);
        ctx.fill();
        ctx.strokeStyle = ink;
        ctx.lineWidth = 1.9;
        ctx.beginPath();
        ctx.arc(ex, 1.2, 4.2, Math.PI * 1.12, Math.PI * 1.88);
        ctx.stroke();
      }
    } else {
      ctx.strokeStyle = ink;
      ctx.lineWidth = 1.8;
      for (const ex of [-6.5, 6.5]) {
        ctx.beginPath();
        ctx.moveTo(ex - 3.5, 1.5);
        ctx.quadraticCurveTo(ex, 3.5, ex + 3.5, 1.5);
        ctx.stroke();
      }
    }

    // Senyum manis
    ctx.strokeStyle = "#8D5548";
    ctx.lineWidth = 1.3;
    ctx.beginPath();
    ctx.arc(1, 9.5, 3.0, 0.15 * Math.PI, 0.85 * Math.PI);
    ctx.stroke();

    // Rambut poni depan + anak rambut samping (Skeleton2D)
    ctx.fillStyle = "#6B4433";
    ctx.strokeStyle = ink;
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.arc(0, -3, 18.2, Math.PI * 0.92, Math.PI * 2.08);
    ctx.quadraticCurveTo(10, -4, 6, -11);
    ctx.quadraticCurveTo(2, -3, -2, -10);
    ctx.quadraticCurveTo(-8, -3, -18, -2);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();

    // Kilau rambut khas cel anime
    ctx.fillStyle = "rgba(255, 228, 196, 0.38)";
    ctx.beginPath();
    ctx.ellipse(-4, -13, 8, 2.6, -0.2, 0, Math.PI * 2);
    ctx.fill();

    // Untaian rambut samping berkibar kena angin
    hairSideSkeleton.drawRibbon(ctx, -14, -2, 0, "#6B4433", ink, 1.4);

    // Pita rambut koral besar di atas kepala
    ctx.fillStyle = "#EA5B49";
    ctx.beginPath();
    ctx.ellipse(-7, -18, 7.5, 4.2, -0.3, 0, Math.PI * 2);
    ctx.ellipse(5, -19, 7.5, 4.2, 0.3, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(-1, -18.5, 3, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    ctx.restore(); // head
    ctx.restore(); // body
    ctx.restore(); // character root
  },
});
tree.world.addChild(heroHillAndCharacters);

// ---------------------------------------------------------------------------
// 6. PARALLAX LAYER 1.16: Padang Bunga Depan + Partikel GPUParticles2D
// ---------------------------------------------------------------------------
const foregroundMeadow = new ParallaxLayer({
  motionScaleX: 1.16,
  motionScaleY: 0.72,
  zIndex: 20,
  onDraw: (ctx, node, t, tr) => {
    const w = tr.width;
    const h = tr.height;
    const s = Math.min(w, h) / 720;
    const gust = 1.0 + Math.sin(t * 0.9) * 0.35;

    // Rumput dan bunga liar paling depan (blur kedalaman alami lewat skala besar)
    drawSwayingGrassRow(ctx, w, h + 4, t, {
      count: 46,
      height: 82 * s,
      seed: 303,
      colorDark: "#244D23",
      colorTip: "#86C24A",
      windSpeed: 2.8,
      gust: gust * 1.15,
      flowers: true,
    });
  },
});

// Partikel kupu-kupu, benih dandelion, & kelopak bunga sakura (GPUParticles2D)
foregroundMeadow.addChild(
  new GPUParticles2D({
    preset: "dandelion",
    count: 26,
    areaW: W,
    areaH: H * 0.9,
    windX: 54,
    gravityY: -8,
    seed: 551,
    zIndex: 21,
  })
);
foregroundMeadow.addChild(
  new GPUParticles2D({
    preset: "butterfly",
    count: 9,
    areaW: W,
    areaH: H * 0.75,
    y: H * 0.2,
    windX: 36,
    gravityY: -2,
    colorA: "#FFF59D",
    colorB: "#FFCCBC",
    seed: 808,
    zIndex: 22,
  })
);
foregroundMeadow.addChild(
  new GPUParticles2D({
    preset: "petal",
    count: 20,
    areaW: W,
    areaH: H,
    windX: 74,
    gravityY: 22,
    colorA: "#FFF5F7",
    colorB: "#F8BBD0",
    seed: 909,
    zIndex: 23,
  })
);
tree.parallax.addChild(foregroundMeadow);

// ---------------------------------------------------------------------------
// 7. OVERLAY LAYER: Sinar Matahari Volumetrik (GodRays2D) & Partikel Debu Emas
// ---------------------------------------------------------------------------
const sunOverlay = new Node2D({
  name: "SunOverlay",
  zIndex: 30,
  onDraw: (ctx, node, t, tr) => {
    drawGodRays(ctx, tr.width, tr.height, t, {
      count: 5,
      originX: tr.width * 0.84,
      originY: -tr.height * 0.14,
      intensity: 1.05,
    });

    // Ranting pohon pembingkai tipis di pojok kanan atas
    const w = tr.width;
    const h = tr.height;
    const sway = Math.sin(t * 1.5) * 6;
    ctx.save();
    ctx.fillStyle = "#2A4D2A";
    for (let lf = 0; lf < 7; lf++) {
      ctx.beginPath();
      ctx.ellipse(
        w - 28 - lf * 24 + sway * 0.4,
        24 + (lf % 3) * 18 + sway * 0.25,
        26,
        13,
        -0.4 + lf * 0.15,
        0,
        Math.PI * 2
      );
      ctx.fill();
    }
    ctx.restore();
  },
});
sunOverlay.addChild(
  new GPUParticles2D({
    preset: "dust",
    count: 34,
    areaW: W,
    areaH: H,
    windX: 16,
    gravityY: -6,
    seed: 712,
  })
);
tree.overlay.addChild(sunOverlay);

// ---------------------------------------------------------------------------
// 8. KOREOGRAFI KAMERA 2D (Camera2D Panning + Zoom Sinematik 24 Detik)
// ---------------------------------------------------------------------------
return function (t, i) {
  const dur = typeof DURATION === "number" && DURATION > 0 ? DURATION : 24;
  const u = clamp(t / dur, 0, 1);

  // Kamera menyapu lembut dari pemandangan lembah menuju karakter & kincir
  const pan = smoothstep(0.05, 0.85, u);
  tree.camera.x = lerp(-W * 0.05, W * 0.045, pan) + Math.sin(t * 0.45) * (W * 0.006);
  tree.camera.y = lerp(-H * 0.015, H * 0.012, pan) + Math.cos(t * 0.55) * (H * 0.004);
  tree.camera.zoom = lerp(1.0, 1.11, smoothstep(0.0, 0.92, u));
  tree.camera.shakeAmp = 1.4;

  tree.render(ctx, t, canvas);
};
