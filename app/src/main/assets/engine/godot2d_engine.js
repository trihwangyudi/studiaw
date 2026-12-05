/**
 * Godot2D (Ghibli 2D Engine) - Layered Godot-style 2D Scene Graph & Painterly Pipeline
 * Optimized for WebView preview + deterministic frame-by-frame WebCodecs MP4 export.
 * Exposes `window.Godot2D` (and alias `window.G2D`).
 */
(function (global) {
  "use strict";

  const clamp = (v, lo, hi) => Math.max(lo, Math.min(hi, v));
  const lerp = (a, b, t) => a + (b - a) * t;
  const smoothstep = (e0, e1, x) => {
    const t = clamp((x - e0) / Math.max(1e-6, e1 - e0), 0, 1);
    return t * t * (3 - 2 * t);
  };

  function mulberry32(seed) {
    let a = seed >>> 0;
    return function () {
      a |= 0;
      a = (a + 0x6d2b79f5) | 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  function fbm1(x, seed) {
    const s = seed || 0;
    return (
      Math.sin(x * 1.0 + s) * 0.55 +
      Math.sin(x * 2.13 + s * 1.7 + 1.1) * 0.28 +
      Math.sin(x * 4.37 + s * 2.3 + 2.4) * 0.17
    );
  }

  // --- Base Godot-style Node2D ---
  class Node2D {
    constructor(opts = {}) {
      this.name = opts.name || "Node2D";
      this.x = opts.x || 0;
      this.y = opts.y || 0;
      this.rotation = opts.rotation || 0;
      this.scaleX = opts.scaleX !== undefined ? opts.scaleX : 1;
      this.scaleY = opts.scaleY !== undefined ? opts.scaleY : 1;
      this.zIndex = opts.zIndex || 0;
      this.alpha = opts.alpha !== undefined ? opts.alpha : 1;
      this.visible = opts.visible !== undefined ? opts.visible : true;
      this.children = [];
      this.onDraw = opts.onDraw || null;
      this.onUpdate = opts.onUpdate || null;
    }

    addChild(node) {
      this.children.push(node);
      return node;
    }

    update(t, dt, tree) {
      if (!this.visible) return;
      if (this.onUpdate) this.onUpdate(this, t, dt, tree);
      for (let i = 0; i < this.children.length; i++) {
        this.children[i].update(t, dt, tree);
      }
    }

    draw(ctx, t, tree) {
      if (!this.visible || this.alpha <= 0.001) return;
      ctx.save();
      if (this.alpha < 0.999) {
        ctx.globalAlpha *= this.alpha;
      }
      ctx.translate(this.x, this.y);
      if (this.rotation !== 0) ctx.rotate(this.rotation);
      if (this.scaleX !== 1 || this.scaleY !== 1) ctx.scale(this.scaleX, this.scaleY);

      if (this.onDraw) {
        this.onDraw(ctx, this, t, tree);
      }

      if (this.children.length > 0) {
        const sorted =
          this.children.length > 1
            ? this.children.slice().sort((a, b) => a.zIndex - b.zIndex)
            : this.children;
        for (let i = 0; i < sorted.length; i++) {
          sorted[i].draw(ctx, t, tree);
        }
      }
      ctx.restore();
    }
  }

  // --- Godot Camera2D ---
  class Camera2D {
    constructor(opts = {}) {
      this.x = opts.x || 0;
      this.y = opts.y || 0;
      this.zoom = opts.zoom || 1;
      this.rotation = opts.rotation || 0;
      this.shakeAmp = opts.shakeAmp || 0;
      this.shakeFreq = opts.shakeFreq || 2.1;
      this.anchorX = opts.anchorX !== undefined ? opts.anchorX : 0.5;
      this.anchorY = opts.anchorY !== undefined ? opts.anchorY : 0.5;
    }

    getEffectiveOffset(t) {
      let sx = 0;
      let sy = 0;
      if (this.shakeAmp > 0.001) {
        sx = Math.sin(t * this.shakeFreq * 1.37) * this.shakeAmp;
        sy = Math.cos(t * this.shakeFreq * 1.91 + 0.7) * this.shakeAmp * 0.7;
      }
      return { x: this.x + sx, y: this.y + sy };
    }
  }

  // --- Godot ParallaxLayer & ParallaxBackground ---
  class ParallaxLayer extends Node2D {
    constructor(opts = {}) {
      super(opts);
      this.motionScaleX = opts.motionScaleX !== undefined ? opts.motionScaleX : 1;
      this.motionScaleY = opts.motionScaleY !== undefined ? opts.motionScaleY : 1;
      this.motionOffsetX = opts.motionOffsetX || 0;
      this.motionOffsetY = opts.motionOffsetY || 0;
      this.motionMirroring = opts.motionMirroring || 0;
      this.affectByZoom = opts.affectByZoom !== undefined ? opts.affectByZoom : true;
    }

    drawWithCamera(ctx, t, tree, cam, camOff) {
      if (!this.visible || this.alpha <= 0.001) return;
      const W = tree.width;
      const H = tree.height;
      const ax = W * cam.anchorX;
      const ay = H * cam.anchorY;
      const zoom = this.affectByZoom ? lerp(1, cam.zoom, clamp(this.motionScaleX * 0.7 + 0.3, 0.05, 1.0)) : 1;

      let px = -camOff.x * this.motionScaleX + this.motionOffsetX;
      const py = -camOff.y * this.motionScaleY + this.motionOffsetY;

      if (this.motionMirroring > 1) {
        const m = this.motionMirroring;
        px = ((px % m) + m) % m;
        if (px > 0) px -= m;
      }

      ctx.save();
      ctx.translate(ax, ay);
      if (cam.rotation !== 0) ctx.rotate(cam.rotation * this.motionScaleX);
      ctx.scale(zoom, zoom);
      ctx.translate(-ax + px, -ay + py);

      this.draw(ctx, t, tree);
      if (this.motionMirroring > 1) {
        const m = this.motionMirroring;
        ctx.save();
        ctx.translate(m, 0);
        this.draw(ctx, t, tree);
        ctx.restore();
      }
      ctx.restore();
    }
  }

  class ParallaxBackground extends Node2D {
    constructor(opts = {}) {
      super(opts);
    }

    drawWithCamera(ctx, t, tree, cam, camOff) {
      const sorted =
        this.children.length > 1
          ? this.children.slice().sort((a, b) => a.zIndex - b.zIndex)
          : this.children;
      for (let i = 0; i < sorted.length; i++) {
        const child = sorted[i];
        if (child instanceof ParallaxLayer) {
          child.drawWithCamera(ctx, t, tree, cam, camOff);
        } else {
          child.draw(ctx, t, tree);
        }
      }
    }
  }

  // --- Godot Skeleton2D + Bone2D Chain for Hair, Scarves, Foliage, Cat Tail ---
  class Bone2D {
    constructor(opts = {}) {
      this.length = opts.length || 16;
      this.restAngle = opts.restAngle || 0;
      this.angle = this.restAngle;
      this.windWeight = opts.windWeight !== undefined ? opts.windWeight : 1;
      this.phase = opts.phase || 0;
      this.widthStart = opts.widthStart || 10;
      this.widthEnd = opts.widthEnd || 6;
    }
  }

  class Skeleton2D {
    constructor(bones = []) {
      this.bones = bones;
    }

    solveWind(t, baseWindAngle, gustStrength, stiffness = 0.65) {
      for (let i = 0; i < this.bones.length; i++) {
        const b = this.bones[i];
        const frac = (i + 1) / Math.max(1, this.bones.length);
        const wave =
          Math.sin(t * 3.4 - i * 0.72 + b.phase) * 0.16 * gustStrength +
          Math.sin(t * 7.1 - i * 1.15 + b.phase * 1.3) * 0.06 * gustStrength;
        const target = b.restAngle + (baseWindAngle + wave) * b.windWeight * (0.45 + frac * 0.85);
        b.angle = lerp(b.restAngle, target, stiffness);
      }
    }

    computePoints(originX, originY, baseRotation = 0) {
      const pts = [{ x: originX, y: originY, w: this.bones[0] ? this.bones[0].widthStart : 8 }];
      let ang = baseRotation;
      let cx = originX;
      let cy = originY;
      for (let i = 0; i < this.bones.length; i++) {
        const b = this.bones[i];
        ang += b.angle;
        cx += Math.cos(ang) * b.length;
        cy += Math.sin(ang) * b.length;
        pts.push({ x: cx, y: cy, w: b.widthEnd });
      }
      return pts;
    }

    drawRibbon(ctx, originX, originY, baseRotation, fillStyle, strokeStyle, lineWidth = 1.6) {
      const pts = this.computePoints(originX, originY, baseRotation);
      if (pts.length < 2) return pts;
      const left = [];
      const right = [];
      for (let i = 0; i < pts.length; i++) {
        const prev = pts[Math.max(0, i - 1)];
        const next = pts[Math.min(pts.length - 1, i + 1)];
        const dx = next.x - prev.x;
        const dy = next.y - prev.y;
        const len = Math.hypot(dx, dy) || 1;
        const nx = -dy / len;
        const ny = dx / len;
        const half = pts[i].w * 0.5;
        left.push({ x: pts[i].x + nx * half, y: pts[i].y + ny * half });
        right.push({ x: pts[i].x - nx * half, y: pts[i].y - ny * half });
      }

      ctx.save();
      ctx.beginPath();
      ctx.moveTo(left[0].x, left[0].y);
      for (let i = 1; i < left.length; i++) {
        const mx = (left[i - 1].x + left[i].x) * 0.5;
        const my = (left[i - 1].y + left[i].y) * 0.5;
        ctx.quadraticCurveTo(left[i - 1].x, left[i - 1].y, mx, my);
      }
      ctx.lineTo(left[left.length - 1].x, left[left.length - 1].y);
      ctx.lineTo(right[right.length - 1].x, right[right.length - 1].y);
      for (let i = right.length - 2; i >= 0; i--) {
        const mx = (right[i + 1].x + right[i].x) * 0.5;
        const my = (right[i + 1].y + right[i].y) * 0.5;
        ctx.quadraticCurveTo(right[i + 1].x, right[i + 1].y, mx, my);
      }
      ctx.closePath();
      if (fillStyle) {
        ctx.fillStyle = fillStyle;
        ctx.fill();
      }
      if (strokeStyle) {
        ctx.strokeStyle = strokeStyle;
        ctx.lineWidth = lineWidth;
        ctx.lineJoin = "round";
        ctx.lineCap = "round";
        ctx.stroke();
      }
      ctx.restore();
      return pts;
    }
  }

  // --- Godot GPUParticles2D (Deterministic Time-Sampled 2D Particles!) ---
  // Deterministic given time `t` so offline seek / frame-by-frame WebCodecs renders identically!
  class GPUParticles2D extends Node2D {
    constructor(opts = {}) {
      super(opts);
      this.count = opts.count || 36;
      this.preset = opts.preset || "petal"; // petal | dandelion | dust | butterfly | firefly | smoke
      this.areaW = opts.areaW || 1280;
      this.areaH = opts.areaH || 720;
      this.seed = opts.seed || 1337;
      this.windX = opts.windX !== undefined ? opts.windX : 68;
      this.gravityY = opts.gravityY !== undefined ? opts.gravityY : 16;
      this.colorA = opts.colorA || "#FFF5E8";
      this.colorB = opts.colorB || "#F8BBD0";
      this.inkColor = opts.inkColor || "rgba(72, 48, 42, 0.55)";

      const rand = mulberry32(this.seed);
      this.items = [];
      for (let i = 0; i < this.count; i++) {
        this.items.push({
          x0: rand() * this.areaW,
          y0: rand() * this.areaH,
          vx: (rand() - 0.3) * 28 + this.windX * (0.65 + rand() * 0.7),
          vy: (rand() - 0.5) * 14 + this.gravityY * (0.7 + rand() * 0.6),
          size: 0.65 + rand() * 0.85,
          phase: rand() * Math.PI * 2,
          freq: 1.2 + rand() * 2.2,
          spin: (rand() - 0.5) * 2.4,
          tint: rand(),
        });
      }
    }

    draw(ctx, t, tree) {
      if (!this.visible) return;
      ctx.save();
      ctx.translate(this.x, this.y);
      const W = this.areaW;
      const H = this.areaH;
      const pad = 60;

      for (let i = 0; i < this.items.length; i++) {
        const p = this.items[i];
        let px = ((p.x0 + p.vx * t + Math.sin(t * p.freq + p.phase) * 24) % (W + pad * 2));
        let py = ((p.y0 + p.vy * t + Math.cos(t * p.freq * 0.8 + p.phase) * 18) % (H + pad * 2));
        if (px < -pad) px += W + pad * 2;
        if (py < -pad) py += H + pad * 2;
        px -= pad * 0.5;
        py -= pad * 0.5;

        ctx.save();
        ctx.translate(px, py);

        if (this.preset === "dust" || this.preset === "firefly") {
          const pulse = 0.45 + 0.55 * Math.sin(t * (p.freq * 1.4) + p.phase);
          const r = (this.preset === "firefly" ? 6.5 : 4.2) * p.size;
          const g = ctx.createRadialGradient(0, 0, 0, 0, 0, r * 2.2);
          g.addColorStop(0, this.preset === "firefly" ? "rgba(255, 245, 165, " + (0.9 * pulse) + ")" : "rgba(255, 244, 210, " + (0.62 * pulse) + ")");
          g.addColorStop(1, "rgba(255, 244, 210, 0)");
          ctx.fillStyle = g;
          ctx.beginPath();
          ctx.arc(0, 0, r * 2.2, 0, Math.PI * 2);
          ctx.fill();
        } else if (this.preset === "dandelion") {
          ctx.rotate(Math.sin(t * p.freq + p.phase) * 0.35);
          ctx.strokeStyle = "rgba(255, 250, 238, 0.88)";
          ctx.lineWidth = 1.1;
          ctx.beginPath();
          ctx.moveTo(0, 0);
          ctx.lineTo(0, 7 * p.size);
          ctx.stroke();
          for (let k = -2; k <= 2; k++) {
            ctx.beginPath();
            ctx.moveTo(0, 0);
            ctx.lineTo(k * 2.6 * p.size, -4.5 * p.size);
            ctx.stroke();
          }
          ctx.fillStyle = "#8D6E63";
          ctx.beginPath();
          ctx.arc(0, 7 * p.size, 1.4 * p.size, 0, Math.PI * 2);
          ctx.fill();
        } else if (this.preset === "butterfly") {
          const bobX = Math.sin(t * 2.2 + p.phase) * 8;
          const bobY = Math.cos(t * 3.1 + p.phase) * 6;
          const flap = Math.abs(Math.sin(t * 9.5 + p.phase));
          ctx.translate(bobX, bobY);
          ctx.rotate(Math.sin(t * 1.4 + p.phase) * 0.25 - 0.15);
          const wingW = (8.5 * p.size) * (0.25 + flap * 0.75);
          const wingH = 6.5 * p.size;
          ctx.fillStyle = p.tint > 0.45 ? this.colorA : this.colorB;
          ctx.strokeStyle = this.inkColor;
          ctx.lineWidth = 0.9;
          ctx.beginPath();
          ctx.ellipse(-wingW * 0.55, -wingH * 0.15, wingW * 0.65, wingH * 0.75, -0.35, 0, Math.PI * 2);
          ctx.ellipse(wingW * 0.55, -wingH * 0.15, wingW * 0.65, wingH * 0.75, 0.35, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
        } else {
          // Sakura / Blossom Petal
          ctx.rotate(t * p.spin + p.phase);
          ctx.scale(1, 0.55 + 0.45 * Math.sin(t * p.freq * 1.7 + p.phase));
          ctx.fillStyle = p.tint > 0.5 ? this.colorA : this.colorB;
          ctx.strokeStyle = this.inkColor;
          ctx.lineWidth = 0.8;
          const s = 5.5 * p.size;
          ctx.beginPath();
          ctx.moveTo(0, -s);
          ctx.quadraticCurveTo(s * 0.95, -s * 0.2, 0, s);
          ctx.quadraticCurveTo(-s * 0.95, -s * 0.2, 0, -s);
          ctx.fill();
          ctx.stroke();
        }

        ctx.restore();
      }
      ctx.restore();
    }
  }

  // --- Pre-baked Watercolor Paper Texture & Fast Halation Bloom PostFX ---
  class GhibliPostFX2D {
    constructor(width, height, opts = {}) {
      this.width = width;
      this.height = height;
      this.paperAlpha = opts.paperAlpha !== undefined ? opts.paperAlpha : 0.085;
      this.bloomAlpha = opts.bloomAlpha !== undefined ? opts.bloomAlpha : 0.24;
      this.vignetteAlpha = opts.vignetteAlpha !== undefined ? opts.vignetteAlpha : 0.22;
      this.warmthAlpha = opts.warmthAlpha !== undefined ? opts.warmthAlpha : 0.07;

      // Bake repeatable 256x256 cold-press watercolor paper grain ONCE
      this.paperCanvas = document.createElement("canvas");
      this.paperCanvas.width = 256;
      this.paperCanvas.height = 256;
      const pctx = this.paperCanvas.getContext("2d");
      const img = pctx.createImageData(256, 256);
      const rand = mulberry32(4242);
      for (let i = 0; i < img.data.length; i += 4) {
        const n = 232 + Math.floor((rand() - 0.5) * 34);
        img.data[i] = clamp(n + 4, 0, 255);
        img.data[i + 1] = clamp(n + 1, 0, 255);
        img.data[i + 2] = clamp(n - 5, 0, 255);
        img.data[i + 3] = 255;
      }
      pctx.putImageData(img, 0, 0);
      // Add subtle paper fiber strokes
      pctx.strokeStyle = "rgba(180, 165, 145, 0.14)";
      pctx.lineWidth = 0.7;
      for (let f = 0; f < 90; f++) {
        const fx = rand() * 256;
        const fy = rand() * 256;
        const ang = rand() * Math.PI * 2;
        const len = 4 + rand() * 10;
        pctx.beginPath();
        pctx.moveTo(fx, fy);
        pctx.lineTo(fx + Math.cos(ang) * len, fy + Math.sin(ang) * len);
        pctx.stroke();
      }
      this.paperPattern = null;

      // Reusable 1/4-res offscreen buffer for fast Ghibli halation bloom
      this.bloomCanvas = document.createElement("canvas");
      this.bloomCanvas.width = Math.max(64, Math.floor(width / 4));
      this.bloomCanvas.height = Math.max(64, Math.floor(height / 4));
      this.bloomCtx = this.bloomCanvas.getContext("2d");
    }

    resize(width, height) {
      if (this.width === width && this.height === height) return;
      this.width = width;
      this.height = height;
      this.bloomCanvas.width = Math.max(64, Math.floor(width / 4));
      this.bloomCanvas.height = Math.max(64, Math.floor(height / 4));
    }

    apply(ctx, sourceCanvas) {
      const W = this.width;
      const H = this.height;

      // 1. Soft Film Halation / Sunlit Glow (fast 1/4-res downscale + screen composite)
      if (this.bloomAlpha > 0.005 && sourceCanvas) {
        const bw = this.bloomCanvas.width;
        const bh = this.bloomCanvas.height;
        const bctx = this.bloomCtx;
        bctx.clearRect(0, 0, bw, bh);
        bctx.save();
        if ("filter" in bctx) {
          bctx.filter = "blur(6px) brightness(1.12)";
        }
        bctx.drawImage(sourceCanvas, 0, 0, bw, bh);
        bctx.restore();

        ctx.save();
        ctx.globalCompositeOperation = "screen";
        ctx.globalAlpha = this.bloomAlpha;
        ctx.drawImage(this.bloomCanvas, 0, 0, W, H);
        ctx.restore();
      }

      // 2. Warm Golden-Hour Color Grade Wash
      if (this.warmthAlpha > 0.002) {
        ctx.save();
        const wg = ctx.createLinearGradient(W, 0, 0, H);
        wg.addColorStop(0, "rgba(255, 224, 155, " + this.warmthAlpha + ")");
        wg.addColorStop(0.55, "rgba(255, 240, 210, " + (this.warmthAlpha * 0.35) + ")");
        wg.addColorStop(1, "rgba(110, 145, 200, " + (this.warmthAlpha * 0.55) + ")");
        ctx.globalCompositeOperation = "soft-light";
        ctx.fillStyle = wg;
        ctx.fillRect(0, 0, W, H);
        ctx.restore();
      }

      // 3. Watercolor Cold-Press Paper Texture
      if (this.paperAlpha > 0.002) {
        if (!this.paperPattern) {
          this.paperPattern = ctx.createPattern(this.paperCanvas, "repeat");
        }
        if (this.paperPattern) {
          ctx.save();
          ctx.globalCompositeOperation = "multiply";
          ctx.globalAlpha = this.paperAlpha;
          ctx.fillStyle = this.paperPattern;
          ctx.fillRect(0, 0, W, H);
          ctx.restore();
        }
      }

      // 4. Subtle Anime Celluloid Vignette
      if (this.vignetteAlpha > 0.002) {
        ctx.save();
        const vg = ctx.createRadialGradient(
          W * 0.5,
          H * 0.48,
          Math.min(W, H) * 0.34,
          W * 0.5,
          H * 0.5,
          Math.hypot(W, H) * 0.56
        );
        vg.addColorStop(0, "rgba(25, 20, 32, 0)");
        vg.addColorStop(1, "rgba(28, 22, 34, " + this.vignetteAlpha + ")");
        ctx.fillStyle = vg;
        ctx.fillRect(0, 0, W, H);
        ctx.restore();
      }
    }
  }

  // --- Helper Painting Primitives for Hand-Painted Ghibli Backgrounds ---
  function drawPaintedCloud(ctx, cx, cy, scale, opts = {}) {
    const lobes = opts.lobes || 6;
    const seed = opts.seed || 7;
    const topColor = opts.topColor || "#FFFDF5";
    const midColor = opts.midColor || "#F5EBDD";
    const shadowColor = opts.shadowColor || "#B9C9DF";
    const rimColor = opts.rimColor || "rgba(255, 255, 248, 0.9)";

    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(scale, scale);

    // Soft cool underside shadow puffs
    for (let i = 0; i < lobes; i++) {
      const f = i / Math.max(1, lobes - 1) - 0.5;
      const lx = f * 155 + Math.sin(i * 2.1 + seed) * 14;
      const ly = 14 + Math.abs(f) * 12 + Math.cos(i * 1.7 + seed) * 5;
      const r = (34 - Math.abs(f) * 20) * (0.9 + 0.2 * Math.sin(i + seed));
      const g = ctx.createRadialGradient(lx, ly - r * 0.25, r * 0.1, lx, ly, r);
      g.addColorStop(0, shadowColor);
      g.addColorStop(1, "rgba(185, 201, 223, 0)");
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.arc(lx, ly, r, 0, Math.PI * 2);
      ctx.fill();
    }

    // Billowing warm cream cumulus lobes
    for (let i = 0; i < lobes + 1; i++) {
      const f = i / Math.max(1, lobes) - 0.5;
      const lx = f * 148 + Math.cos(i * 2.7 + seed) * 10;
      const ly = -Math.cos(f * Math.PI) * 28 + Math.sin(i * 3.1 + seed) * 6;
      const r = (40 - Math.abs(f) * 24) * (0.92 + 0.18 * Math.cos(i * 1.9 + seed));
      const cg = ctx.createLinearGradient(lx, ly - r, lx, ly + r);
      cg.addColorStop(0, topColor);
      cg.addColorStop(0.65, midColor);
      cg.addColorStop(1, shadowColor);
      ctx.fillStyle = cg;
      ctx.beginPath();
      ctx.arc(lx, ly, r, 0, Math.PI * 2);
      ctx.fill();

      // Sunlit upper crescent highlight
      ctx.strokeStyle = rimColor;
      ctx.lineWidth = 2.2;
      ctx.beginPath();
      ctx.arc(lx, ly, r * 0.94, Math.PI * 1.12, Math.PI * 1.88);
      ctx.stroke();
    }

    ctx.restore();
  }

  function drawGodRays(ctx, W, H, t, opts = {}) {
    const rays = opts.count || 5;
    const originX = opts.originX !== undefined ? opts.originX : W * 0.82;
    const originY = opts.originY !== undefined ? opts.originY : -H * 0.12;
    const color = opts.color || "255, 240, 192";

    ctx.save();
    ctx.globalCompositeOperation = "screen";
    for (let i = 0; i < rays; i++) {
      const sway = Math.sin(t * 0.45 + i * 1.35) * 0.04;
      const ang = 2.02 + i * 0.12 + sway;
      const spread = 0.065 + 0.025 * Math.sin(t * 0.7 + i);
      const len = Math.hypot(W, H) * 1.25;
      const alpha = (0.065 + 0.03 * Math.sin(t * 0.8 + i * 2.1)) * (opts.intensity || 1);

      const x1 = originX + Math.cos(ang - spread) * len;
      const y1 = originY + Math.sin(ang - spread) * len;
      const x2 = originX + Math.cos(ang + spread) * len;
      const y2 = originY + Math.sin(ang + spread) * len;

      const rg = ctx.createLinearGradient(originX, originY, (x1 + x2) * 0.5, (y1 + y2) * 0.5);
      rg.addColorStop(0, "rgba(" + color + ", " + (alpha * 1.3) + ")");
      rg.addColorStop(0.55, "rgba(" + color + ", " + (alpha * 0.55) + ")");
      rg.addColorStop(1, "rgba(" + color + ", 0)");
      ctx.fillStyle = rg;
      ctx.beginPath();
      ctx.moveTo(originX, originY);
      ctx.lineTo(x1, y1);
      ctx.lineTo(x2, y2);
      ctx.closePath();
      ctx.fill();
    }
    ctx.restore();
  }

  function drawSwayingGrassRow(ctx, W, baseY, t, opts = {}) {
    const count = opts.count || 64;
    const maxH = opts.height || 54;
    const seed = opts.seed || 99;
    const colorDark = opts.colorDark || "#356333";
    const colorTip = opts.colorTip || "#8BC34A";
    const ink = opts.ink || "rgba(38, 56, 30, 0.55)";
    const windSpeed = opts.windSpeed || 2.1;
    const gust = opts.gust || 1.0;

    const rand = mulberry32(seed);
    ctx.save();
    for (let i = 0; i < count; i++) {
      const x = (i / Math.max(1, count - 1)) * (W + 40) - 20 + (rand() - 0.5) * 14;
      const h = maxH * (0.55 + rand() * 0.72);
      const w = 3.2 + rand() * 3.8;
      const curveOffset = (rand() - 0.5) * 10;
      const wave =
        Math.sin(x * 0.015 - t * windSpeed + rand() * 0.4) * 14 * gust +
        Math.sin(x * 0.042 - t * windSpeed * 1.7) * 5 * gust;

      const tipX = x + curveOffset + wave + 8 * gust;
      const tipY = baseY - h + Math.abs(wave) * 0.14;

      const g = ctx.createLinearGradient(x, baseY, tipX, tipY);
      g.addColorStop(0, colorDark);
      g.addColorStop(1, colorTip);
      ctx.fillStyle = g;
      ctx.strokeStyle = ink;
      ctx.lineWidth = 0.8;

      ctx.beginPath();
      ctx.moveTo(x - w * 0.5, baseY + 6);
      ctx.quadraticCurveTo(x + wave * 0.35 - w * 0.2, baseY - h * 0.55, tipX, tipY);
      ctx.quadraticCurveTo(x + wave * 0.35 + w * 0.35, baseY - h * 0.5, x + w * 0.5, baseY + 6);
      ctx.closePath();
      ctx.fill();
      ctx.stroke();

      // Occasional wildflower daisy or poppy
      if (opts.flowers && i % 7 === 0) {
        const fx = tipX;
        const fy = tipY + 2;
        const isPoppy = (i / 7) % 3 === 1;
        ctx.save();
        ctx.translate(fx, fy);
        ctx.fillStyle = isPoppy ? "#EF6C57" : "#FFFDF0";
        ctx.strokeStyle = "rgba(60, 42, 34, 0.65)";
        ctx.lineWidth = 0.7;
        for (let p = 0; p < 5; p++) {
          const pa = (p / 5) * Math.PI * 2 + t * 0.25;
          ctx.beginPath();
          ctx.ellipse(Math.cos(pa) * 3.6, Math.sin(pa) * 3.6, 2.8, 1.9, pa, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
        }
        ctx.fillStyle = isPoppy ? "#4A2C23" : "#FBC02D";
        ctx.beginPath();
        ctx.arc(0, 0, 2.1, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
      }
    }
    ctx.restore();
  }

  // --- SceneTree (Root Godot 2D Runner) ---
  class SceneTree {
    constructor(width, height, opts = {}) {
      this.width = width;
      this.height = height;
      this.camera = new Camera2D(opts.camera || {});
      this.parallax = new ParallaxBackground({ name: "ParallaxBackground" });
      this.world = new Node2D({ name: "World" });
      this.overlay = new Node2D({ name: "Overlay" });
      this.postFX = opts.postFX !== false ? new GhibliPostFX2D(width, height, opts.postFX || {}) : null;
      this.backgroundDrawer = opts.backgroundDrawer || null;
      this.lastTime = 0;
    }

    resize(width, height) {
      this.width = width;
      this.height = height;
      if (this.postFX) this.postFX.resize(width, height);
    }

    render(ctx, t, sourceCanvas) {
      const dt = Math.max(0, t - this.lastTime);
      this.lastTime = t;

      // Update nodes
      this.parallax.update(t, dt, this);
      this.world.update(t, dt, this);
      this.overlay.update(t, dt, this);

      const cam = this.camera;
      const camOff = cam.getEffectiveOffset(t);

      // 1. Sky / Backdrop
      ctx.clearRect(0, 0, this.width, this.height);
      if (this.backgroundDrawer) {
        this.backgroundDrawer(ctx, t, this);
      }

      // 2. ParallaxBackground + ParallaxLayers
      this.parallax.drawWithCamera(ctx, t, this, cam, camOff);

      // 3. Camera-transformed Main 2D World
      ctx.save();
      const ax = this.width * cam.anchorX;
      const ay = this.height * cam.anchorY;
      ctx.translate(ax, ay);
      if (cam.rotation !== 0) ctx.rotate(cam.rotation);
      ctx.scale(cam.zoom, cam.zoom);
      ctx.translate(-ax - camOff.x, -ay - camOff.y);
      this.world.draw(ctx, t, this);
      ctx.restore();

      // 4. Screen-space Overlay (God rays, foreground framing leaves, etc.)
      this.overlay.draw(ctx, t, this);

      // 5. Ghibli Watercolor Paper + Warm Halation + Vignette PostFX
      if (this.postFX) {
        this.postFX.apply(ctx, sourceCanvas);
      }
    }
  }

  const Godot2D = {
    SceneTree,
    Node2D,
    Camera2D,
    ParallaxBackground,
    ParallaxLayer,
    Skeleton2D,
    Bone2D,
    GPUParticles2D,
    GhibliPostFX2D,
    drawPaintedCloud,
    drawGodRays,
    drawSwayingGrassRow,
    clamp,
    lerp,
    smoothstep,
    fbm1,
    mulberry32,
  };

  global.Godot2D = Godot2D;
  global.G2D = Godot2D;
})(typeof window !== "undefined" ? window : globalThis);
