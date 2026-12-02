// ============================================================================
// GHIBLI ENGINE 2.5D — Procedural Anime & Painterly Rendering Engine
// Bundled for standalone offline Android execution (Anti-OOM)
// ============================================================================
window.GhibliEngine = {
  _tracked: [],
  _gradTex: null,

  track(res) {
    if (res && typeof res.dispose === "function") this._tracked.push(res);
    return res;
  },

  cleanup() {
    while (this._tracked.length) {
      const r = this._tracked.pop();
      try { r.dispose(); } catch (e) {}
    }
  },

  math: {
    sm: (a, b, x) => { const u = Math.min(1, Math.max(0, (x - a) / (b - a))); return u * u * (3 - 2 * u); },
    smoother: (a, b, x) => { const u = Math.min(1, Math.max(0, (x - a) / (b - a))); return u * u * u * (u * (u * 6 - 15) + 10); },
    mix: (a, b, u) => a + (b - a) * u,
    clamp: (x, a, b) => Math.min(b, Math.max(a, x)),
    wrapAngle: a => Math.atan2(Math.sin(a), Math.cos(a)),
    rng(seed) {
      let s = seed || 12345;
      return () => { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; };
    }
  },

  createToonGradient() {
    if (this._gradTex) return this._gradTex;
    const c = document.createElement("canvas");
    c.width = 256; c.height = 1;
    const g = c.getContext("2d");
    const gr = g.createLinearGradient(0, 0, 256, 0);
    gr.addColorStop(0.00, "#7c89a6");
    gr.addColorStop(0.32, "#a8b4c8");
    gr.addColorStop(0.46, "#e6eaf2");
    gr.addColorStop(0.82, "#fbfbf8");
    gr.addColorStop(1.00, "#ffffff");
    g.fillStyle = gr;
    g.fillRect(0, 0, 256, 1);
    const tex = new THREE.CanvasTexture(c);
    tex.minFilter = THREE.LinearFilter;
    tex.magFilter = THREE.LinearFilter;
    this._gradTex = tex;
    return tex;
  },

  createGhibliMaterial(opts = {}) {
    const grad = this.createToonGradient();
    const mat = new THREE.MeshToonMaterial({
      color: opts.color !== undefined ? opts.color : 0xffffff,
      map: opts.map || null,
      gradientMap: grad,
      vertexColors: !!opts.vertexColors,
      side: opts.side || THREE.FrontSide,
      transparent: !!opts.transparent,
      opacity: opts.opacity !== undefined ? opts.opacity : 1.0
    });
    const rimColor = new THREE.Color(opts.rimColor || 0xfff3c4);
    const rimStrength = opts.rimStrength !== undefined ? opts.rimStrength : 0.32;
    const shadowTint = new THREE.Color(opts.shadowTint || 0x6a7ca8);

    mat.onBeforeCompile = (sh) => {
      sh.uniforms.uRimColor = { value: rimColor };
      sh.uniforms.uRimStrength = { value: rimStrength };
      sh.uniforms.uShadowTint = { value: shadowTint };
      sh.fragmentShader =
        `uniform vec3 uRimColor; uniform float uRimStrength; uniform vec3 uShadowTint;\n` +
        sh.fragmentShader.replace(
          "#include <dithering_fragment>",
          `float lum = dot(gl_FragColor.rgb, vec3(0.299, 0.587, 0.114));
           gl_FragColor.rgb = mix(gl_FragColor.rgb * mix(vec3(1.0), uShadowTint, 0.22), gl_FragColor.rgb, smoothstep(0.25, 0.72, lum));
           float rim = smoothstep(0.48, 1.0, pow(1.0 - max(dot(normal, normalize(vViewPosition)), 0.0), 2.6));
           gl_FragColor.rgb += uRimColor * rim * uRimStrength;
           #include <dithering_fragment>`
        );
    };
    return this.track(mat);
  },

  addInkOutline(mesh, thickness = 0.006, color = 0x281f1a) {
    const outMat = this.track(new THREE.MeshBasicMaterial({ color, side: THREE.BackSide }));
    outMat.onBeforeCompile = (sh) => {
      sh.uniforms.uThick = { value: thickness };
      sh.vertexShader = `uniform float uThick;\n` + sh.vertexShader.replace(
        "#include <begin_vertex>",
        `vec3 transformed = position + normal * uThick;`
      );
    };
    const outlineMesh = new THREE.Mesh(mesh.geometry, outMat);
    outlineMesh.renderOrder = -1;
    mesh.add(outlineMesh);
    return outlineMesh;
  },

  smoothLathe(profileFn, steps = 36, radial = 44) {
    const pts = [];
    for (let i = 0; i <= steps; i++) {
      const u = i / steps;
      const [r, y] = profileFn(u);
      pts.push(new THREE.Vector2(Math.max(0.0001, r), y));
    }
    const geo = new THREE.LatheGeometry(pts, radial);
    geo.computeVertexNormals();
    return this.track(geo);
  },

  smoothLimb(points, radiusFn, tubularSegs = 28, radialSegs = 20) {
    const curve = new THREE.CatmullRomCurve3(points.map(p => new THREE.Vector3(p[0], p[1], p[2])));
    const frames = curve.computeFrenetFrames(tubularSegs, false);
    const pos = [], norm = [], uvs = [], idx = [];
    for (let i = 0; i <= tubularSegs; i++) {
      const u = i / tubularSegs;
      const pt = curve.getPointAt(u);
      const N = frames.normals[i], B = frames.binormals[i];
      const rad = radiusFn(u);
      for (let j = 0; j <= radialSegs; j++) {
        const v = (j / radialSegs) * Math.PI * 2;
        const sin = Math.sin(v), cos = -Math.cos(v);
        const nx = cos * N.x + sin * B.x;
        const ny = cos * N.y + sin * B.y;
        const nz = cos * N.z + sin * B.z;
        pos.push(pt.x + rad * nx, pt.y + rad * ny, pt.z + rad * nz);
        norm.push(nx, ny, nz);
        uvs.push(j / radialSegs, u);
      }
    }
    const stride = radialSegs + 1;
    for (let i = 0; i < tubularSegs; i++) {
      for (let j = 0; j < radialSegs; j++) {
        const a = i * stride + j, b = (i + 1) * stride + j;
        const c = (i + 1) * stride + (j + 1), d = i * stride + (j + 1);
        idx.push(a, b, d, b, c, d);
      }
    }
    const geo = new THREE.BufferGeometry();
    geo.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3));
    geo.setAttribute("normal", new THREE.Float32BufferAttribute(norm, 3));
    geo.setAttribute("uv", new THREE.Float32BufferAttribute(uvs, 2));
    geo.setIndex(idx);
    geo.computeVertexNormals();
    return this.track(geo);
  },

  createOrganicMound(rx, ry, rz, seed = 1.0) {
    const geo = new THREE.SphereGeometry(1, 64, 48);
    const p = geo.attributes.position;
    for (let i = 0; i < p.count; i++) {
      let x = p.getX(i), y = Math.max(-0.2, p.getY(i)), z = p.getZ(i);
      const undul = 1.0
        + 0.10 * Math.sin(x * 3.1 + seed) * Math.cos(z * 2.7)
        + 0.05 * Math.sin(y * 5.2 + x * 3.8 - seed);
      p.setXYZ(i, x * rx * undul, y * ry * undul, z * rz * undul);
    }
    geo.computeVertexNormals();
    return this.track(geo);
  },

  createGouacheTerrainTex(opts = {}) {
    const c = document.createElement("canvas");
    c.width = 1024; c.height = 1024;
    const g = c.getContext("2d");
    const r = this.math.rng(77);
    const bg = g.createLinearGradient(0, 0, 0, 1024);
    bg.addColorStop(0.0, opts.topColor || "#6ca33c");
    bg.addColorStop(0.45, opts.midColor || "#8cb64e");
    bg.addColorStop(0.85, opts.rockColor || "#a8946c");
    bg.addColorStop(1.0, "#646858");
    g.fillStyle = bg;
    g.fillRect(0, 0, 1024, 1024);

    for (let k = 0; k < 600; k++) {
      const x = r() * 1024, y = r() * 1024, yn = y / 1024;
      const rx = 20 + r() * 60, ry = 12 + r() * 34;
      const col = yn < 0.52
        ? `rgba(${90 + Math.floor(r() * 52)}, ${146 + Math.floor(r() * 48)}, 54, 0.38)`
        : `rgba(${168 + Math.floor(r() * 38)}, ${144 + Math.floor(r() * 32)}, 98, 0.40)`;
      const gr = g.createRadialGradient(x, y, 2, x, y, rx);
      gr.addColorStop(0, col);
      gr.addColorStop(1, "rgba(0,0,0,0)");
      g.fillStyle = gr;
      g.beginPath(); g.ellipse(x, y, rx, ry, (r() - 0.5) * 0.8, 0, Math.PI * 2); g.fill();
    }
    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 4;
    return this.track(tex);
  },

  createSkyDome(scene, opts = {}) {
    const uniforms = {
      uZ: { value: new THREE.Color(opts.zenithColor || 0x2682c4) },
      uH: { value: new THREE.Color(opts.horizonColor || 0x9ad6ec) },
      uSunC: { value: new THREE.Color(opts.sunColor || 0xfff5d6) },
      uSunDir: { value: (opts.sunDir || new THREE.Vector3(-0.5, 0.7, -0.6)).clone().normalize() }
    };
    const geo = this.track(new THREE.SphereGeometry(2600, 32, 16));
    const mat = this.track(new THREE.ShaderMaterial({
      uniforms, side: THREE.BackSide, depthWrite: false, fog: false,
      vertexShader: `varying vec3 vD; void main(){ vD = normalize(position); gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
      fragmentShader: `
        uniform vec3 uZ, uH, uSunC, uSunDir; varying vec3 vD;
        void main(){
          float y = vD.y;
          float t = pow(clamp(y, 0.0, 1.0), 0.52);
          vec3 c = mix(uH, uZ, t);
          if (y < 0.0) c = uH * 0.94;
          float s = max(dot(normalize(vD), normalize(uSunDir)), 0.0);
          c += uSunC * (pow(s, 480.0) * 1.2 + pow(s, 9.0) * 0.22);
          gl_FragColor = vec4(c, 1.0);
        }`
    }));
    const mesh = new THREE.Mesh(geo, mat);
    mesh.renderOrder = -10;
    mesh.frustumCulled = false;
    scene.add(mesh);
    return {
      mesh,
      update(t, st = {}) {
        const w = st.warm || 0;
        uniforms.uH.value.set(opts.horizonColor || 0x9ad6ec).lerp(new THREE.Color(0xffcfa0), w * 0.75);
        uniforms.uSunC.value.set(opts.sunColor || 0xfff5d6).lerp(new THREE.Color(0xffb870), w * 0.8);
      }
    };
  },

  createGhibliCloud(seed = 1, opts = {}) {
    const r = this.math.rng(seed);
    const c = document.createElement("canvas");
    c.width = 512; c.height = 256;
    const g = c.getContext("2d");

    for (let k = 0; k < 22; k++) {
      const u = 0.16 + 0.68 * r();
      const x = 512 * u;
      const y = 162 - Math.sin(((u - 0.14) / 0.72) * Math.PI) * 12;
      const rx = 36 + r() * 44, ry = 14 + r() * 14;
      const gr = g.createRadialGradient(x, y, 2, x, y, rx);
      gr.addColorStop(0, "rgba(128, 176, 192, 0.72)");
      gr.addColorStop(1, "rgba(128, 176, 192, 0)");
      g.fillStyle = gr;
      g.beginPath(); g.ellipse(x, y, rx, ry, 0, 0, Math.PI * 2); g.fill();
    }
    for (let k = 0; k < 34; k++) {
      const u = 0.14 + 0.72 * r();
      const arch = Math.sin(((u - 0.12) / 0.76) * Math.PI);
      const x = 512 * u;
      const y = 144 - arch * (25 + 48 * r());
      const rx = 32 + r() * 46, ry = 22 + r() * 28;
      const gr = g.createRadialGradient(x, y - ry * 0.25, 2, x, y, rx);
      gr.addColorStop(0, "rgba(255, 253, 245, 0.96)");
      gr.addColorStop(0.65, "rgba(246, 250, 248, 0.82)");
      gr.addColorStop(1, "rgba(246, 250, 248, 0)");
      g.fillStyle = gr;
      g.beginPath(); g.ellipse(x, y, rx, ry, 0, 0, Math.PI * 2); g.fill();
    }

    const tex = this.track(new THREE.CanvasTexture(c));
    const mat = this.track(new THREE.SpriteMaterial({ map: tex, transparent: true, depthWrite: false, fog: false, opacity: 0.96 }));
    const sprite = new THREE.Sprite(mat);
    const w = opts.width || 240;
    sprite.scale.set(w, w * 0.45, 1);
    return sprite;
  },

  createWaterSurface(opts = {}) {
    const uniforms = {
      uTime: { value: 0 },
      uShallowCol: { value: new THREE.Color(opts.shallowColor || 0x3f96aa) },
      uMidCol: { value: new THREE.Color(opts.midColor || 0x2d789c) },
      uDeepCol: { value: new THREE.Color(opts.deepColor || 0x225f88) },
      uShowPebbles: { value: opts.showPebbles !== false ? 1.0 : 0.0 }
    };
    const mat = this.track(new THREE.ShaderMaterial({
      uniforms,
      vertexShader: `
        uniform float uTime;
        varying vec3 vWorld;
        void main() {
          vec3 pos = position;
          pos.z += sin(pos.x * 0.25 + pos.y * 0.42 + uTime * 1.1) * 0.025;
          vec4 wp = modelMatrix * vec4(pos, 1.0);
          vWorld = wp.xyz;
          gl_Position = projectionMatrix * viewMatrix * wp;
        }`,
      fragmentShader: `
        uniform float uTime, uShowPebbles;
        uniform vec3 uShallowCol, uMidCol, uDeepCol;
        varying vec3 vWorld;

        float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
        float noise(vec2 p) {
          vec2 i = floor(p), f = fract(p);
          f = f * f * (3.0 - 2.0 * f);
          return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
                     mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
        }
        float pebblePattern(vec2 p) {
          vec2 i = floor(p), f = fract(p);
          float minDist = 1.0;
          for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
              vec2 nb = vec2(float(x), float(y));
              vec2 pt = 0.5 + 0.36 * sin(6.2831 * vec2(hash(i + nb), hash(i + nb + 19.1)));
              vec2 diff = nb + pt - f;
              diff.y *= 1.5;
              minDist = min(minDist, length(diff));
            }
          }
          return smoothstep(0.56, 0.18, minDist);
        }
        void main() {
          float distZ = max(0.0, -vWorld.z);
          float shallow = 1.0 - smoothstep(1.0, 18.0, distZ);
          vec3 col = mix(uShallowCol, uMidCol, smoothstep(1.5, 22.0, distZ));
          col = mix(col, uDeepCol, smoothstep(18.0, 95.0, distZ));

          if (uShowPebbles > 0.5) {
            vec2 bedUv = vWorld.xz * vec2(0.75, 1.05);
            float peb = pebblePattern(bedUv);
            float tone = noise(floor(bedUv) * 1.6);
            vec3 stoneCol = mix(vec3(0.32, 0.58, 0.52), vec3(0.54, 0.58, 0.44), tone);
            col = mix(col, stoneCol, shallow * peb * 0.65);

            vec2 darkUv = vWorld.xz * vec2(0.42, 1.35);
            darkUv.x += sin(darkUv.y * 1.8 + uTime * 0.45) * 0.35;
            float darkOval = smoothstep(0.68, 0.76, noise(darkUv * 1.45)) * shallow;
            col = mix(col, vec3(0.11, 0.25, 0.36), darkOval * 0.72);
          }

          vec2 wUv = vWorld.xz * vec2(0.24, 0.95);
          wUv.x += sin(wUv.y * 2.1 + uTime * 0.65) * 0.55;
          wUv.y += uTime * 0.14;
          float wn = noise(wUv * vec2(1.4, 2.6)) * 0.72 + noise(wUv * vec2(2.8, 4.2) + 3.1) * 0.28;
          float crest = smoothstep(0.68, 0.74, wn);
          vec3 foam = mix(vec3(0.70, 0.88, 0.94), vec3(0.94, 0.98, 1.0), smoothstep(5.0, 50.0, distZ));
          col = mix(col, foam, crest * 0.75);

          gl_FragColor = vec4(col, 1.0);
        }`
    }));
    const size = opts.size || 1400;
    const geo = this.track(new THREE.PlaneGeometry(size, size, 96, 96));
    const mesh = new THREE.Mesh(geo, mat);
    mesh.rotation.x = -Math.PI / 2;
    return {
      mesh,
      update(t, warm = 0) {
        uniforms.uTime.value = t;
        uniforms.uShallowCol.value.set(opts.shallowColor || 0x3f96aa).lerp(new THREE.Color(0xdca878), warm * 0.22);
      }
    };
  },

  createLushMeadow(opts = {}) {
    const r = this.math.rng(opts.seed || 55);
    const count = opts.count || 5000;
    const timeU = { value: 0 }, windU = { value: 1.0 };

    const bladeGeo = this.track(new THREE.BufferGeometry());
    bladeGeo.setAttribute("position", new THREE.BufferAttribute(new Float32Array([
      -0.028, 0, 0,  0.028, 0, 0,  0.014, 0.22, 0.01,
      -0.028, 0, 0,  0.014, 0.22, 0.01, -0.014, 0.22, 0.01,
      -0.014, 0.22, 0.01, 0.014, 0.22, 0.01, 0.0, 0.44, 0.03
    ]), 3));
    bladeGeo.setAttribute("color", new THREE.BufferAttribute(new Float32Array([
      0.18, 0.42, 0.14,  0.18, 0.42, 0.14,  0.46, 0.72, 0.24,
      0.18, 0.42, 0.14,  0.46, 0.72, 0.24,  0.46, 0.72, 0.24,
      0.46, 0.72, 0.24,  0.46, 0.72, 0.24,  0.76, 0.92, 0.36
    ]), 3));
    bladeGeo.computeVertexNormals();

    const grassMat = this.track(new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide }));
    grassMat.onBeforeCompile = sh => {
      sh.uniforms.uTime = timeU; sh.uniforms.uWind = windU;
      sh.vertexShader = `uniform float uTime; uniform float uWind;\n` + sh.vertexShader.replace(
        "#include <begin_vertex>",
        `vec3 transformed = vec3(position);
         #ifdef USE_INSTANCING
         vec4 wp = instanceMatrix * vec4(transformed, 1.0);
         #else
         vec4 wp = vec4(transformed, 1.0);
         #endif
         float wave = sin(uTime * 2.2 + wp.x * 0.85 + wp.z * 0.65) * 0.55 + sin(uTime * 3.8 + wp.x * 1.7) * 0.25 + 0.35;
         transformed.x += wave * uWind * position.y * 0.55;
         transformed.z -= wave * uWind * position.y * 0.35;`
      );
    };

    const grass = new THREE.InstancedMesh(bladeGeo, grassMat, count);
    const dummy = new THREE.Object3D(), col = new THREE.Color();
    const cx = opts.centerX || 0, cz = opts.centerZ || 0;
    const rx = opts.radiusX || 8, rz = opts.radiusZ || 8;

    for (let k = 0; k < count; k++) {
      const a = r() * Math.PI * 2, rad = Math.sqrt(r());
      const x = cx + Math.cos(a) * rad * rx;
      const z = cz + Math.sin(a) * rad * rz;
      const y = opts.heightFn ? opts.heightFn(x, z) : (opts.baseY || 0);
      const sc = 0.65 + r() * 0.85;
      dummy.position.set(x, y, z);
      dummy.rotation.set(0, r() * Math.PI * 2, 0);
      dummy.scale.set(sc, sc * (0.8 + r() * 0.5), sc);
      dummy.updateMatrix();
      grass.setMatrixAt(k, dummy.matrix);
      grass.setColorAt(k, col.setRGB(0.85 + r() * 0.3, 0.9 + r() * 0.2, 0.8 + r() * 0.3));
    }
    grass.frustumCulled = false;

    const fCount = Math.floor(count * 0.06);
    const flGeo = this.track(new THREE.IcosahedronGeometry(0.032, 0));
    flGeo.translate(0, 0.32, 0);
    const flowers = new THREE.InstancedMesh(flGeo, grassMat, fCount);
    const fCols = [0xfffdf0, 0xffe45e, 0xffa6c9, 0xa8d4ff];
    for (let k = 0; k < fCount; k++) {
      const a = r() * Math.PI * 2, rad = Math.sqrt(r());
      const x = cx + Math.cos(a) * rad * rx * 0.92;
      const z = cz + Math.sin(a) * rad * rz * 0.92;
      const y = opts.heightFn ? opts.heightFn(x, z) : (opts.baseY || 0);
      dummy.position.set(x, y, z);
      dummy.rotation.set(0, 0, 0);
      dummy.scale.setScalar(0.8 + r() * 0.6);
      dummy.updateMatrix();
      flowers.setMatrixAt(k, dummy.matrix);
      flowers.setColorAt(k, col.set(fCols[k % fCols.length]));
    }
    flowers.frustumCulled = false;

    return {
      grass,
      flowers,
      update(t, wind = 1.0) {
        timeU.value = t;
        windU.value = wind;
      }
    };
  },

  createAtmosphereParticles(opts = {}) {
    const r = this.math.rng(opts.seed || 91);
    const count = opts.count || 160;
    const area = opts.area || [12, 5, 12];
    const center = opts.center || [0, 1.5, 0];
    const pos = new Float32Array(count * 3);
    const meta = [];
    for (let k = 0; k < count; k++) {
      meta.push([(r() - 0.5) * area[0], r() * area[1], (r() - 0.5) * area[2], r() * 6.28, 0.4 + r() * 0.8]);
    }
    const geo = this.track(new THREE.BufferGeometry());
    geo.setAttribute("position", new THREE.BufferAttribute(pos, 3));
    const mat = this.track(new THREE.PointsMaterial({
      color: opts.color || 0xfff3c4, size: opts.size || 0.055, transparent: true, opacity: 0.72, blending: THREE.AdditiveBlending, depthWrite: false
    }));
    const points = new THREE.Points(geo, mat);
    points.frustumCulled = false;
    return {
      points,
      update(t, wind = 1.0) {
        for (let k = 0; k < count; k++) {
          const m = meta[k];
          const x = ((m[0] + t * 0.45 * wind * m[4] + area[0] * 0.5) % area[0]) - area[0] * 0.5;
          const y = m[1] + Math.sin(t * 0.9 + m[3]) * 0.35;
          const z = m[2] + Math.cos(t * 0.7 + m[3]) * 0.35;
          pos[k * 3] = center[0] + x;
          pos[k * 3 + 1] = center[1] + y;
          pos[k * 3 + 2] = center[2] + z;
        }
        geo.attributes.position.needsUpdate = true;
      }
    };
  },

  createGhibliCharacter(cfg = {}) {
    const root = new THREE.Group();
    const skinMat = this.createGhibliMaterial({ color: cfg.skinColor || 0xf6c59a, rimStrength: 0.25 });
    const shirtMat = this.createGhibliMaterial({ color: cfg.shirtColor || 0xf5c224, rimStrength: 0.32 });
    const scarfMat = this.createGhibliMaterial({ color: cfg.scarfColor || 0xe6563e, rimStrength: 0.35 });
    const shortsMat = this.createGhibliMaterial({ color: cfg.shortsColor || 0x354860, rimStrength: 0.20 });
    const hairMat = this.createGhibliMaterial({ color: cfg.hairColor || 0x2a211d, rimStrength: 0.38, rimColor: 0xffe8a8 });
    const undercutMat = this.createGhibliMaterial({ color: cfg.undercutColor || 0x8e959c, rimStrength: 0.15 });
    const shoeMat = this.createGhibliMaterial({ color: cfg.shoeColor || 0xd6543c, rimStrength: 0.20 });

    const hipPivot = new THREE.Group();
    hipPivot.position.y = 0.52;
    root.add(hipPivot);

    for (const sg of [-1, 1]) {
      const pantGeo = this.smoothLimb([[sg * 0.085, 0.52, 0], [sg * 0.092, 0.36, 0.01], [sg * 0.095, 0.24, 0]], u => this.math.mix(0.082, 0.072, u), 14, 16);
      const pant = new THREE.Mesh(pantGeo, shortsMat);
      this.addInkOutline(pant, 0.005);

      const legGeo = this.smoothLimb([[sg * 0.095, 0.26, 0], [sg * 0.095, 0.14, -0.01], [sg * 0.095, 0.04, 0.01]], u => this.math.mix(0.052, 0.042, u), 14, 16);
      const leg = new THREE.Mesh(legGeo, skinMat);
      this.addInkOutline(leg, 0.0045);

      const shoe = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.068, 16, 12)), shoeMat);
      shoe.scale.set(0.85, 0.55, 1.45);
      shoe.position.set(sg * 0.095, 0.025, 0.035);
      this.addInkOutline(shoe, 0.0045);
      root.add(pant, leg, shoe);
    }

    const torsoPivot = new THREE.Group();
    hipPivot.add(torsoPivot);

    const torsoGeo = this.smoothLathe(u => {
      if (u < 0.72) return [0.165 - 0.012 * Math.sin((u / 0.72) * Math.PI), u * 0.44];
      const t = (u - 0.72) / 0.28;
      return [this.math.mix(0.168, 0.056, Math.pow(t, 0.72)), u * 0.44];
    }, 28, 36);
    torsoGeo.scale(1.06, 1.0, 0.84);
    const torsoMesh = new THREE.Mesh(torsoGeo, shirtMat);
    torsoMesh.castShadow = true;
    this.addInkOutline(torsoMesh, 0.0055);
    torsoPivot.add(torsoMesh);

    const scarfPivot = new THREE.Group();
    scarfPivot.position.set(0, 0.40, 0);
    torsoPivot.add(scarfPivot);
    const scarfRing = new THREE.Mesh(this.track(new THREE.TorusGeometry(0.095, 0.028, 12, 24)), scarfMat);
    scarfRing.rotation.x = Math.PI / 2 + 0.12;
    this.addInkOutline(scarfRing, 0.004);
    const scarfTailGeo = this.smoothLimb([[0.05, 0, -0.08], [0.09, -0.05, -0.22], [0.12, -0.02, -0.38]], u => this.math.mix(0.036, 0.014, u), 16, 12);
    scarfTailGeo.scale(1.4, 0.4, 1.0);
    const scarfTail = new THREE.Mesh(scarfTailGeo, scarfMat);
    this.addInkOutline(scarfTail, 0.004);
    scarfPivot.add(scarfRing, scarfTail);

    const armL = new THREE.Group(), armR = new THREE.Group();
    armL.position.set(0.16, 0.36, 0); armR.position.set(-0.16, 0.36, 0);
    torsoPivot.add(armL, armR);
    for (const [ag, sg] of [[armL, 1], [armR, -1]]) {
      const sleeveGeo = this.smoothLimb([[0, 0, 0], [sg * 0.04, -0.08, 0.01], [sg * 0.06, -0.14, 0.02]], u => this.math.mix(0.064, 0.058, u), 12, 16);
      const sleeve = new THREE.Mesh(sleeveGeo, shirtMat);
      this.addInkOutline(sleeve, 0.0045);

      const limbGeo = this.smoothLimb([[sg * 0.05, -0.11, 0.01], [sg * 0.07, -0.25, 0.03], [sg * 0.06, -0.38, 0.05]], u => this.math.mix(0.046, 0.034, u), 16, 16);
      const limb = new THREE.Mesh(limbGeo, skinMat);
      this.addInkOutline(limb, 0.004);

      const hand = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.036, 14, 12)), skinMat);
      hand.position.set(sg * 0.06, -0.39, 0.05);
      hand.scale.set(0.85, 1.15, 0.95);
      this.addInkOutline(hand, 0.0035);
      ag.add(sleeve, limb, hand);
    }

    const headPivot = new THREE.Group();
    headPivot.position.set(0, 0.43, 0.01);
    torsoPivot.add(headPivot);

    const neck = new THREE.Mesh(this.smoothLathe(u => [this.math.mix(0.058, 0.048, u), u * 0.08], 10, 20), skinMat);
    this.addInkOutline(neck, 0.004);
    headPivot.add(neck);

    const headGeo = this.track(new THREE.SphereGeometry(0.195, 44, 36));
    {
      const p = headGeo.attributes.position;
      for (let i = 0; i < p.count; i++) {
        let x = p.getX(i), y = p.getY(i), z = p.getZ(i);
        const yn = y / 0.195;
        const cheek = Math.exp(-Math.pow((yn + 0.20) / 0.36, 2)) * 0.014;
        const jaw = yn < -0.35 ? (1.0 - (-yn - 0.35) * 0.15) : 1.0;
        x = x * (0.95 + cheek * 2.2) * jaw;
        y = y * 1.03;
        z = z * (1.02 + cheek * 1.6) * jaw;
        if (z > 0.15 && Math.abs(x) < 0.028 && yn > -0.20 && yn < 0.04) {
          z += 0.020 * Math.cos((x / 0.028) * Math.PI * 0.5) * Math.sin(((yn + 0.20) / 0.24) * Math.PI);
        }
        p.setXYZ(i, x, y, z);
      }
      headGeo.computeVertexNormals();
    }
    const headMesh = new THREE.Mesh(headGeo, skinMat);
    headMesh.position.set(0, 0.22, 0.01);
    headMesh.castShadow = true;
    this.addInkOutline(headMesh, 0.0055);
    headPivot.add(headMesh);

    const undercutGeo = this.track(new THREE.SphereGeometry(0.199, 36, 24, 0, Math.PI * 2, Math.PI * 0.42, Math.PI * 0.42));
    undercutGeo.scale(0.96, 1.03, 1.03);
    const undercutMesh = new THREE.Mesh(undercutGeo, undercutMat);
    undercutMesh.position.set(0, 0.222, 0.004);
    undercutMesh.rotation.x = -0.15;
    this.addInkOutline(undercutMesh, 0.0045);
    headPivot.add(undercutMesh);

    const hairGeo = this.track(new THREE.SphereGeometry(0.212, 48, 28, 0, Math.PI * 2, 0, Math.PI * 0.54));
    {
      const p = hairGeo.attributes.position;
      for (let i = 0; i < p.count; i++) {
        let x = p.getX(i), y = p.getY(i), z = p.getZ(i);
        const phi = Math.atan2(x, z);
        const theta = Math.acos(this.math.clamp(y / 0.212, -1, 1));
        const rimRatio = this.math.clamp(theta / (Math.PI * 0.54), 0, 1);
        const earArch = Math.exp(-Math.pow((Math.abs(phi) - 1.62) / 0.48, 2)) * 0.024;
        const strand = (Math.sin(phi * 13.0) * 0.005 + Math.cos(phi * 21.0) * 0.0025) * Math.pow(rimRatio, 3.0);
        y += (earArch + strand) * Math.pow(rimRatio, 1.8);
        p.setXYZ(i, x * 0.96, y, z * 1.04);
      }
      hairGeo.computeVertexNormals();
    }
    const hairMesh = new THREE.Mesh(hairGeo, hairMat);
    hairMesh.position.set(0, 0.232, 0.008);
    hairMesh.rotation.x = -0.14;
    this.addInkOutline(hairMesh, 0.0055);
    headPivot.add(hairMesh);

    const tuftGeo = this.smoothLimb([[0, 0, 0], [0, 0.015, -0.06], [0, 0.028, -0.13]], u => 0.030 * Math.sin((1 - u) * Math.PI * 0.5), 14, 10);
    tuftGeo.scale(1.0, 0.35, 1.0);
    const tuft = new THREE.Mesh(tuftGeo, hairMat);
    tuft.position.set(0.01, 0.34, -0.15);
    this.addInkOutline(tuft, 0.0035);
    headPivot.add(tuft);

    const eyes = [], brows = [];
    const whiteMat = this.track(new THREE.MeshBasicMaterial({ color: 0xffffff }));
    const irisMat = this.track(new THREE.MeshBasicMaterial({ color: cfg.eyeColor || 0x261a14 }));
    for (const sg of [-1, 1]) {
      const eg = new THREE.Group();
      const az = sg * 0.38;
      eg.position.set(Math.sin(az) * 0.185, 0.215, Math.cos(az) * 0.185);
      eg.rotation.y = az;
      headPivot.add(eg);

      const sclera = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.028, 16, 12)), whiteMat);
      sclera.scale.set(0.84, 1.22, 0.28);
      this.addInkOutline(sclera, 0.0022);
      const iris = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.018, 14, 10)), irisMat);
      iris.position.set(-sg * 0.002, 0.001, 0.008);
      iris.scale.set(0.82, 1.22, 0.28);
      const glint = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.0055, 8, 8)), whiteMat);
      glint.position.set(sg * 0.003, 0.008, 0.012);
      eg.add(sclera, iris, glint);
      eyes.push(eg);

      const brow = new THREE.Mesh(this.track(new THREE.BoxGeometry(0.044, 0.008, 0.008)), irisMat);
      brow.position.set(Math.sin(az) * 0.189, 0.256, Math.cos(az) * 0.189);
      brow.rotation.y = az;
      headPivot.add(brow);
      brows.push(brow);
    }

    const mouth = new THREE.Mesh(this.track(new THREE.SphereGeometry(0.012, 12, 10)), this.track(new THREE.MeshBasicMaterial({ color: 0x9c463c })));
    mouth.position.set(0, 0.14, 0.189);
    mouth.scale.set(1.0, 0.45, 0.30);
    headPivot.add(mouth);

    const _headWorld = new THREE.Vector3();

    return {
      root,
      bones: { hipPivot, torsoPivot, headPivot, armL, armR, scarfPivot, tuft },
      getHeadWorldPosition(out = _headWorld) {
        headMesh.updateMatrixWorld(true);
        return headMesh.getWorldPosition(out);
      },
      update(t, st = {}) {
        const wind = st.windStrength !== undefined ? st.windStrength : 1.0;
        const wonder = st.wonder || 0;
        const blink = st.blink || 0;
        const talk = st.talking || 0;

        const breath = Math.sin(t * 2.1);
        hipPivot.position.y = 0.52 + breath * 0.008;
        torsoPivot.rotation.x = 0.03 + breath * 0.012 - wonder * 0.04;
        torsoPivot.rotation.z = Math.sin(t * 0.9) * 0.018;

        headPivot.rotation.y = (st.headYaw || 0) + Math.sin(t * 0.7) * 0.04;
        headPivot.rotation.x = (st.headPitch || 0) + breath * 0.015;

        scarfTail.rotation.y = Math.sin(t * 4.5) * 0.18 * wind + Math.cos(t * 7.2) * 0.08 * wind;
        scarfTail.rotation.x = 0.12 * wind + Math.sin(t * 5.8) * 0.10 * wind;
        tuft.rotation.x = Math.sin(t * 3.8) * 0.08 * wind;

        armL.rotation.z = 0.08 + breath * 0.02 + Math.sin(t * 1.3) * 0.02 * wind;
        armR.rotation.z = -0.08 - breath * 0.02 - Math.sin(t * 1.3 + 0.5) * 0.02 * wind;

        const eyeY = (1.0 - blink * 0.92) * (1.0 + wonder * 0.22);
        eyes.forEach(e => e.scale.set(1.0 + wonder * 0.06, Math.max(0.08, eyeY), 1.0));
        brows.forEach((b, idx) => {
          const sg = idx === 0 ? -1 : 1;
          b.position.y = 0.256 + wonder * 0.012;
          b.rotation.z = -sg * (0.06 - wonder * 0.12);
        });
        mouth.scale.set(1.0 - wonder * 0.18, 0.45 + wonder * 0.65 + talk * 0.5, 0.30);
      }
    };
  },

  createCameraRig(shots, opts = {}) {
    const blend = opts.blendDuration || 1.4;
    const { smoother, mix } = this.math;
    const posA = new THREE.Vector3(), lookA = new THREE.Vector3();
    const posB = new THREE.Vector3(), lookB = new THREE.Vector3();

    const evalShot = (s, t, outPos, outLook) => {
      const e = smoother(s.start, s.end, t);
      s.eval(e, outPos, outLook);
      return {
        fov: Array.isArray(s.fov) ? mix(s.fov[0], s.fov[1], e) : (s.fov || 36),
        aperture: Array.isArray(s.aperture) ? mix(s.aperture[0], s.aperture[1], e) : (s.aperture || 1.5),
        shake: s.shake !== undefined ? s.shake : 0.004
      };
    };

    return {
      update(cam, t, aspect) {
        let idx = 0;
        while (idx < shots.length - 1 && t >= shots[idx].end) idx++;
        const cur = shots[idx];
        const meta = evalShot(cur, t, posA, lookA);

        if (idx > 0) {
          const dt = t - cur.start;
          if (dt < blend * 0.5) {
            const w = smoother(-blend * 0.5, blend * 0.5, dt);
            const prevMeta = evalShot(shots[idx - 1], t, posB, lookB);
            posA.lerpVectors(posB, posA, w);
            lookA.lerpVectors(lookB, lookA, w);
            meta.fov = mix(prevMeta.fov, meta.fov, w);
            meta.aperture = mix(prevMeta.aperture, meta.aperture, w);
          }
        }
        if (idx < shots.length - 1) {
          const dt = cur.end - t;
          if (dt < blend * 0.5) {
            const w = smoother(-blend * 0.5, blend * 0.5, -dt);
            const nextMeta = evalShot(shots[idx + 1], t, posB, lookB);
            posA.lerpVectors(posA, posB, w);
            lookA.lerpVectors(lookA, lookB, w);
            meta.fov = mix(meta.fov, nextMeta.fov, w);
            meta.aperture = mix(meta.aperture, nextMeta.aperture, w);
          }
        }

        const shk = meta.shake;
        posA.x += (Math.sin(t * 0.85) + 0.35 * Math.sin(t * 1.8)) * shk;
        posA.y += (Math.sin(t * 1.05 + 2.0) + 0.35 * Math.sin(t * 2.0)) * shk;

        cam.position.copy(posA);
        cam.lookAt(lookA);
        cam.fov = meta.fov;
        cam.aspect = aspect;
        cam.updateProjectionMatrix();
        return meta;
      }
    };
  },

  createGhibliComposer(renderer, scene, cam, W, H, opts = {}) {
    const ssaa = opts.ssaa || 1.35;
    const rw = Math.round(W * ssaa), rh = Math.round(H * ssaa);
    const rt = this.track(new THREE.WebGLRenderTarget(rw, rh, {
      minFilter: THREE.LinearFilter, magFilter: THREE.LinearFilter, format: THREE.RGBAFormat, depthBuffer: true, stencilBuffer: false
    }));
    rt.depthTexture = this.track(new THREE.DepthTexture(rw, rh));
    rt.depthTexture.type = THREE.UnsignedIntType;

    const postU = {
      tColor: { value: rt.texture },
      tDepth: { value: rt.depthTexture },
      uNear: { value: cam.near },
      uFar: { value: cam.far },
      uFocus: { value: 2.5 },
      uAp: { value: 1.5 },
      uMaxB: { value: (opts.maxBlur || 12) * ssaa },
      uMinB: { value: 0.4 * ssaa },
      uTexel: { value: new THREE.Vector2(1 / rw, 1 / rh) },
      uBloom: { value: opts.bloomStrength !== undefined ? opts.bloomStrength : 0.45 },
      uVig: { value: opts.vignette !== undefined ? opts.vignette : 0.24 },
      uWarm: { value: 0 },
      uFade: { value: 0 },
      uTime: { value: 0 }
    };

    const postMat = this.track(new THREE.ShaderMaterial({
      uniforms: postU, depthTest: false, depthWrite: false,
      vertexShader: `varying vec2 vUv; void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }`,
      fragmentShader: `
        uniform sampler2D tColor, tDepth;
        uniform float uNear, uFar, uFocus, uAp, uMaxB, uMinB, uBloom, uVig, uWarm, uFade, uTime;
        uniform vec2 uTexel;
        varying vec2 vUv;

        float linZ(float d) {
          float z = d * 2.0 - 1.0;
          return (2.0 * uNear * uFar) / (uFar + uNear - z * (uFar - uNear));
        }
        float cocPx(vec2 uv) {
          float z = linZ(texture2D(tDepth, uv).x);
          return clamp(uAp * abs(1.0 / uFocus - 1.0 / z) * uMaxB, uMinB, uMaxB);
        }
        float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

        void main() {
          float c0 = cocPx(vUv);
          vec3 acc = texture2D(tColor, vUv).rgb;
          float wsum = 1.0;
          float rot = hash(vUv * 1731.0 + uTime) * 6.2832;
          for (int i = 1; i < 20; i++) {
            float fi = float(i);
            float r = sqrt(fi / 20.0);
            float a = fi * 2.39996 + rot;
            vec2 off = vec2(cos(a), sin(a)) * r * c0;
            vec2 uv = vUv + off * uTexel;
            float cs = cocPx(uv);
            float w = clamp(cs / max(length(off), 1.0), 0.0, 1.0);
            acc += texture2D(tColor, uv).rgb * w;
            wsum += w;
          }
          vec3 col = acc / wsum;

          vec3 glow = vec3(0.0);
          for (int k = 0; k < 8; k++) {
            float a = float(k) * 0.7854;
            vec2 uv = vUv + vec2(cos(a), sin(a)) * uTexel * 20.0 * uMinB;
            glow += max(texture2D(tColor, uv).rgb - 0.74, 0.0);
          }
          col += glow * 0.12 * uBloom;

          float lum = dot(col, vec3(0.299, 0.587, 0.114));
          col = mix(vec3(lum), col, 1.15);
          col = mix(col, col * col * (3.0 - 2.0 * col), 0.18);
          col *= mix(vec3(0.98, 1.01, 1.02), vec3(1.07, 0.99, 0.90), clamp(lum * 0.45 + uWarm * 0.65, 0.0, 1.0));

          vec2 q = vUv - 0.5;
          float vg = smoothstep(0.45, 0.98, length(q * vec2(1.0, 0.85)));
          col *= 1.0 - vg * uVig;
          col += (hash(vUv * 977.0 + uTime) - 0.5) * 0.015;
          col = mix(col, vec3(0.0), uFade);
          gl_FragColor = vec4(col, 1.0);
        }`
    }));
    const postScene = new THREE.Scene(), postCam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    postScene.add(new THREE.Mesh(this.track(new THREE.PlaneGeometry(2, 2)), postMat));

    return {
      render(t, st = {}) {
        postU.uFocus.value = st.focusDistance || 2.5;
        postU.uAp.value = st.aperture !== undefined ? st.aperture : 1.5;
        postU.uWarm.value = st.warmth || 0;
        postU.uFade.value = st.fade || 0;
        postU.uTime.value = (t * 24) % 97;
        postU.uNear.value = cam.near;
        postU.uFar.value = cam.far;
        renderer.setRenderTarget(rt);
        renderer.clear();
        renderer.render(scene, cam);
        renderer.setRenderTarget(null);
        renderer.clear();
        renderer.render(postScene, postCam);
      }
    };
  }
};

window.AnimeEngine = Object.assign({}, window.GhibliEngine, {
  toonMat(opts) { return window.GhibliEngine.createGhibliMaterial(opts); },
  addOutline(m, t, c) { return window.GhibliEngine.addInkOutline(m, t, c); },
  createCloudSprite(s) { return window.GhibliEngine.createGhibliCloud(s); },
  createCharacter(cfg) { return window.GhibliEngine.createGhibliCharacter(cfg); },
  createComposer(r, s, c, w, h, ssaa) {
    const comp = window.GhibliEngine.createGhibliComposer(r, s, c, w, h, { ssaa });
    return {
      render(t, fade = 0) { comp.render(t, { fade, aperture: 0.4 }); }
    };
  },
  createVFXSystem(scene) {
    const atm = window.GhibliEngine.createAtmosphereParticles({ count: 160 });
    scene.add(atm.points);
    return {
      update(t, opt = {}) { atm.update(t, (opt.windSpeed || 3.0) / 3.0); }
    };
  }
});
