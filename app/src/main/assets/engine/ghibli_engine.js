/*
 * ToonForge 2D / GhibliEngine & Modular ToonAssets Engine
 * Compatible with default_scene.js, AI-generated Three.js scenes, and ToonSceneSpec.
 */
(function (global) {
  "use strict";

  const trackedDisposables = new Set();
  function track(obj) {
    if (obj) trackedDisposables.add(obj);
    return obj;
  }

  function clamp(v, lo, hi) { return v < lo ? lo : (v > hi ? hi : v); }
  function mix(a, b, t) { return a + (b - a) * t; }
  function sm(a, b, x) {
    const t = clamp((x - a) / ((b - a) || 1e-6), 0, 1);
    return t * t * (3 - 2 * t);
  }
  function smoother(a, b, x) {
    const t = clamp((x - a) / ((b - a) || 1e-6), 0, 1);
    return t * t * t * (t * (t * 6 - 15) + 10);
  }

  function addInkOutline(mesh, thickness, colorHex) {
    if (!mesh || !mesh.geometry) return null;
    const mat = track(new THREE.MeshBasicMaterial({
      color: colorHex != null ? colorHex : 0x1e222a,
      side: THREE.BackSide
    }));
    const out = new THREE.Mesh(mesh.geometry, mat);
    const s = 1 + (thickness || 0.015);
    out.scale.set(s, s, s);
    mesh.add(out);
    return out;
  }

  function createGhibliMaterial(opts) {
    const o = opts || {};
    const mat = new THREE.MeshStandardMaterial({
      color: o.color != null ? o.color : 0xffffff,
      map: o.map || null,
      roughness: o.roughness != null ? o.roughness : 0.78,
      metalness: o.metalness != null ? o.metalness : 0.04,
      emissive: o.rimColor != null ? new THREE.Color(o.rimColor) : new THREE.Color(0x000000),
      emissiveIntensity: o.rimStrength != null ? o.rimStrength * 0.25 : 0.0
    });
    return track(mat);
  }

  function createGhibliComposer(renderer, scene, cam, W, H, opts) {
    const o = opts || {};
    const fadeOverlayScene = new THREE.Scene();
    const fadeCam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    const fadeMat = track(new THREE.MeshBasicMaterial({
      color: 0x05050b,
      transparent: true,
      opacity: 0,
      depthTest: false,
      depthWrite: false
    }));
    const fadeQuad = new THREE.Mesh(track(new THREE.PlaneGeometry(2, 2)), fadeMat);
    fadeOverlayScene.add(fadeQuad);

    const warmMat = track(new THREE.MeshBasicMaterial({
      color: 0xffb366,
      transparent: true,
      opacity: 0,
      blending: THREE.AdditiveBlending,
      depthTest: false,
      depthWrite: false
    }));
    const warmQuad = new THREE.Mesh(fadeQuad.geometry, warmMat);
    fadeOverlayScene.add(warmQuad);

    renderer.toneMapping = THREE.ACESFilmicToneMapping || THREE.NoToneMapping;
    renderer.toneMappingExposure = 1.08;

    return {
      render(t, state) {
        const st = state || {};
        renderer.clear(true, true, true);
        renderer.render(scene, cam);
        const fade = clamp(st.fade || 0, 0, 1);
        const warmth = clamp(st.warmth || 0, 0, 1);
        if (fade > 0.005 || warmth > 0.005) {
          fadeMat.opacity = fade * 0.85;
          warmMat.opacity = warmth * 0.09;
          renderer.render(fadeOverlayScene, fadeCam);
        }
      }
    };
  }

  function createSkyDome(scene, opts) {
    const o = opts || {};
    const uniforms = {
      uZenith: { value: new THREE.Color(o.zenithColor != null ? o.zenithColor : 0x2682c4) },
      uHorizon: { value: new THREE.Color(o.horizonColor != null ? o.horizonColor : 0x9ad6ec) },
      uSunColor: { value: new THREE.Color(o.sunColor != null ? o.sunColor : 0xfff5d6) },
      uSunDir: { value: (o.sunDir || new THREE.Vector3(-0.4, 0.5, -0.7)).clone().normalize() },
      uWarm: { value: 0.0 }
    };
    const mat = track(new THREE.ShaderMaterial({
      side: THREE.BackSide,
      depthWrite: false,
      uniforms,
      vertexShader: `
        varying vec3 vDir;
        void main() {
          vDir = normalize(position);
          gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
        }
      `,
      fragmentShader: `
        uniform vec3 uZenith;
        uniform vec3 uHorizon;
        uniform vec3 uSunColor;
        uniform vec3 uSunDir;
        uniform float uWarm;
        varying vec3 vDir;
        void main() {
          float h = clamp(vDir.y * 0.85 + 0.15, 0.0, 1.0);
          vec3 sky = mix(uHorizon, uZenith, pow(h, 0.65));
          vec3 sunset = vec3(0.98, 0.56, 0.34);
          sky = mix(sky, mix(sunset, sky, h), uWarm * 0.72);
          float sunDot = max(0.0, dot(normalize(vDir), uSunDir));
          sky += uSunColor * pow(sunDot, 22.0) * 0.45;
          sky += uSunColor * pow(sunDot, 160.0) * 0.85;
          gl_FragColor = vec4(sky, 1.0);
        }
      `
    }));
    const mesh = new THREE.Mesh(track(new THREE.SphereGeometry(1600, 28, 18)), mat);
    if (scene) scene.add(mesh);
    return {
      mesh,
      update(t, st) {
        uniforms.uWarm.value = st && st.warm != null ? st.warm : 0.0;
      }
    };
  }

  function createGhibliCloud(seed, opts) {
    const o = opts || {};
    const w = o.width || 220;
    const g = new THREE.Group();
    const mat = track(new THREE.MeshLambertMaterial({ color: 0xfefdf9, emissive: 0xe8eff8, emissiveIntensity: 0.25 }));
    const puffs = 5;
    for (let i = 0; i < puffs; i++) {
      const r = (w * 0.16) * (0.65 + ((seed + i * 7) % 5) * 0.12);
      const m = new THREE.Mesh(track(new THREE.SphereGeometry(r, 12, 10)), mat);
      m.position.set((i - 2) * (w * 0.14), Math.sin(i * 1.4 + seed) * r * 0.25, ((i % 2) - 0.5) * r * 0.4);
      m.scale.set(1.25, 0.68, 0.85);
      g.add(m);
    }
    return g;
  }

  function createWaterSurface(opts) {
    const o = opts || {};
    const size = o.size || 1200;
    const uniforms = {
      uTime: { value: 0 },
      uWarm: { value: 0 },
      uShallow: { value: new THREE.Color(o.shallowColor != null ? o.shallowColor : 0x3f96aa) },
      uDeep: { value: new THREE.Color(o.deepColor != null ? o.deepColor : 0x225f88) }
    };
    const mat = track(new THREE.ShaderMaterial({
      uniforms,
      vertexShader: `
        varying vec2 vUv;
        void main() {
          vUv = uv;
          gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
        }
      `,
      fragmentShader: `
        uniform float uTime;
        uniform float uWarm;
        uniform vec3 uShallow;
        uniform vec3 uDeep;
        varying vec2 vUv;
        void main() {
          float wave = sin(vUv.x * 75.0 + uTime * 2.1) * cos(vUv.y * 55.0 - uTime * 1.6);
          vec3 base = mix(uShallow, uDeep, clamp(vUv.y * 0.9, 0.0, 1.0));
          float glint = smoothstep(0.55, 0.96, wave);
          vec3 col = base + vec3(0.32, 0.42, 0.48) * glint * (0.65 + uWarm * 0.4);
          gl_FragColor = vec4(col, 1.0);
        }
      `
    }));
    const geo = track(new THREE.PlaneGeometry(size, size, 1, 1));
    const mesh = new THREE.Mesh(geo, mat);
    mesh.rotation.x = -Math.PI / 2;
    return {
      mesh,
      update(t, warmShift) {
        uniforms.uTime.value = t;
        uniforms.uWarm.value = warmShift || 0;
      }
    };
  }

  function createGouacheTerrainTex(opts) {
    const o = opts || {};
    const c = document.createElement("canvas");
    c.width = 256; c.height = 256;
    const ctx = c.getContext("2d");
    const g = ctx.createLinearGradient(0, 0, 0, 256);
    g.addColorStop(0, o.topColor || "#6ca33c");
    g.addColorStop(0.55, o.midColor || "#8cb64e");
    g.addColorStop(1, o.rockColor || "#a8946c");
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 256, 256);
    for (let i = 0; i < 240; i++) {
      ctx.fillStyle = i % 2 === 0 ? "rgba(255,255,215,0.08)" : "rgba(40,68,26,0.09)";
      const x = (i * 53) % 256;
      const y = (i * 97) % 256;
      ctx.beginPath();
      ctx.ellipse(x, y, 16 + (i % 14), 5 + (i % 6), (i % 5) * 0.2, 0, Math.PI * 2);
      ctx.fill();
    }
    const tex = track(new THREE.CanvasTexture(c));
    tex.encoding = THREE.sRGBEncoding;
    tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
    return tex;
  }

  function createOrganicMound(rx, h, rz, flatten) {
    const geo = track(new THREE.SphereGeometry(1, 28, 18, 0, Math.PI * 2, 0, Math.PI * 0.55));
    const pos = geo.attributes.position;
    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i) * (rx || 8);
      const y = pos.getY(i) * (h || 3);
      const z = pos.getZ(i) * (rz || 8);
      const ripple = Math.sin(x * 0.4) * Math.cos(z * 0.4) * 0.14;
      pos.setXYZ(i, x, y + ripple, z);
    }
    geo.computeVertexNormals();
    return geo;
  }

  function createLushMeadow(opts) {
    const o = opts || {};
    const count = Math.min(2200, o.count || 1200);
    const rx = o.radiusX || 7;
    const rz = o.radiusZ || 6;
    const cx = o.centerX || 0;
    const cz = o.centerZ || 0;
    const hFn = o.heightFn || (() => (o.baseY != null ? o.baseY : 0));

    const bladeGeo = track(new THREE.ConeGeometry(0.035, 0.28, 3));
    bladeGeo.translate(0, 0.14, 0);
    const grassMat = track(new THREE.MeshLambertMaterial({ color: 0x6ba83e }));
    const grass = new THREE.InstancedMesh(bladeGeo, grassMat, count);

    const flowerCount = Math.max(40, Math.floor(count / 18));
    const flowerGeo = track(new THREE.SphereGeometry(0.045, 6, 5));
    const flowerMat = track(new THREE.MeshBasicMaterial({ color: 0xfff3a8 }));
    const flowers = new THREE.InstancedMesh(flowerGeo, flowerMat, flowerCount);

    const seeds = [];
    const dummy = new THREE.Object3D();
    for (let i = 0; i < count; i++) {
      const a = (i * 2.39996) % (Math.PI * 2);
      const r = Math.sqrt((i + 0.5) / count);
      const x = cx + Math.cos(a) * rx * r;
      const z = cz + Math.sin(a) * rz * r;
      const y = hFn(x, z);
      seeds.push({ x, y, z, s: 0.7 + (i % 5) * 0.18, ph: i * 0.37 });
      dummy.position.set(x, y, z);
      dummy.scale.setScalar(0.7 + (i % 5) * 0.18);
      dummy.updateMatrix();
      grass.setMatrixAt(i, dummy.matrix);
      if (i < flowerCount) {
        dummy.position.set(x, y + 0.24, z);
        dummy.updateMatrix();
        flowers.setMatrixAt(i, dummy.matrix);
      }
    }
    grass.instanceMatrix.needsUpdate = true;
    flowers.instanceMatrix.needsUpdate = true;

    return {
      grass,
      flowers,
      update(t, windStrength) {
        const w = windStrength != null ? windStrength : 1.0;
        const sway = Math.sin(t * 2.2) * 0.18 * w;
        grass.rotation.z = sway * 0.025;
        flowers.rotation.z = sway * 0.03;
      }
    };
  }

  function createAtmosphereParticles(opts) {
    const o = opts || {};
    const count = o.count || 140;
    const area = o.area || [10, 4, 10];
    const center = o.center || [0, 1.5, 0];
    const pos = new Float32Array(count * 3);
    const base = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      const x = center[0] + (Math.random() - 0.5) * area[0];
      const y = center[1] + (Math.random() - 0.5) * area[1];
      const z = center[2] + (Math.random() - 0.5) * area[2];
      pos[i * 3] = base[i * 3] = x;
      pos[i * 3 + 1] = base[i * 3 + 1] = y;
      pos[i * 3 + 2] = base[i * 3 + 2] = z;
    }
    const geo = track(new THREE.BufferGeometry());
    geo.setAttribute("position", new THREE.BufferAttribute(pos, 3));
    const mat = track(new THREE.PointsMaterial({
      color: o.color != null ? o.color : 0xfff2be,
      size: o.size || 0.09,
      transparent: true,
      opacity: 0.85,
      blending: THREE.AdditiveBlending,
      depthWrite: false
    }));
    const points = new THREE.Points(geo, mat);
    return {
      points,
      update(t, windStrength) {
        const w = windStrength != null ? windStrength : 1.0;
        const arr = geo.attributes.position.array;
        for (let i = 0; i < count; i++) {
          arr[i * 3] = base[i * 3] + Math.sin(t * 0.9 + i) * 0.35 * w;
          arr[i * 3 + 1] = base[i * 3 + 1] + Math.cos(t * 0.7 + i * 0.5) * 0.22;
        }
        geo.attributes.position.needsUpdate = true;
      }
    };
  }

  function createCameraRig(shots, opts) {
    const blend = (opts && opts.blendDuration) || 1.2;
    const tmpPos = new THREE.Vector3();
    const tmpLook = new THREE.Vector3();
    const prevPos = new THREE.Vector3();
    const prevLook = new THREE.Vector3();

    return {
      update(cam, t, aspect) {
        let activeIdx = shots.length - 1;
        for (let i = 0; i < shots.length; i++) {
          if (t >= shots[i].start && t <= shots[i].end) { activeIdx = i; break; }
        }
        const s = shots[activeIdx];
        const e = clamp((t - s.start) / Math.max(0.01, s.end - s.start), 0, 1);
        s.eval(e, tmpPos, tmpLook);
        let fov = s.fov ? mix(s.fov[0], s.fov[1], e) : 38;
        let aperture = s.aperture || 1.8;

        if (activeIdx > 0 && t - s.start < blend) {
          const prev = shots[activeIdx - 1];
          prev.eval(1.0, prevPos, prevLook);
          const b = sm(0, blend, t - s.start);
          tmpPos.lerpVectors(prevPos, tmpPos, b);
          tmpLook.lerpVectors(prevLook, tmpLook, b);
          const pFov = prev.fov ? prev.fov[1] : 38;
          fov = mix(pFov, fov, b);
        }

        cam.fov = fov;
        if (aspect) cam.aspect = aspect;
        cam.position.copy(tmpPos);
        cam.lookAt(tmpLook);
        cam.updateProjectionMatrix();
        return { fov, aperture };
      }
    };
  }

  // ---- Organic Articulated Character Builder (Hero Boy / Spirit Girl) ----
  function createGhibliCharacter(opts) {
    const o = opts || {};
    const root = new THREE.Group();
    const bodyPivot = new THREE.Group();
    root.add(bodyPivot);

    const skinMat = createGhibliMaterial({ color: o.skinColor || 0xf6c59a });
    const hairMat = createGhibliMaterial({ color: o.hairColor || 0x2a211d });
    const shirtMat = createGhibliMaterial({ color: o.shirtColor || 0xf5c224 });
    const shortsMat = createGhibliMaterial({ color: o.shortsColor || 0x354860 });
    const scarfMat = createGhibliMaterial({ color: o.scarfColor || 0xe6563e });
    const shoeMat = createGhibliMaterial({ color: 0x5c3a21 });
    const eyeWhiteMat = track(new THREE.MeshBasicMaterial({ color: 0xffffff }));
    const eyePupilMat = track(new THREE.MeshBasicMaterial({ color: o.eyeColor || 0x261a14 }));
    const blushMat = track(new THREE.MeshBasicMaterial({ color: 0xf472b6, transparent: true, opacity: 0.45 }));
    const sweatMat = track(new THREE.MeshBasicMaterial({ color: 0x38bdf8, transparent: true, opacity: 0.9 }));

    // Legs
    const legGeo = track(new THREE.CylinderGeometry(0.065, 0.055, 0.44, 10));
    legGeo.translate(0, -0.22, 0);
    const leftLeg = new THREE.Group();
    leftLeg.position.set(-0.09, 0.46, 0);
    const leftLegMesh = new THREE.Mesh(legGeo, shortsMat);
    const shoeGeo = track(new THREE.BoxGeometry(0.11, 0.08, 0.19));
    const lShoe = new THREE.Mesh(shoeGeo, shoeMat);
    lShoe.position.set(0, -0.44, 0.03);
    leftLeg.add(leftLegMesh, lShoe);

    const rightLeg = new THREE.Group();
    rightLeg.position.set(0.09, 0.46, 0);
    const rightLegMesh = new THREE.Mesh(legGeo, shortsMat);
    const rShoe = new THREE.Mesh(shoeGeo, shoeMat);
    rShoe.position.set(0, -0.44, 0.03);
    rightLeg.add(rightLegMesh, rShoe);

    // Torso
    const torso = new THREE.Mesh(track(new THREE.CylinderGeometry(0.14, 0.16, 0.44, 12)), shirtMat);
    torso.position.set(0, 0.68, 0);
    addInkOutline(torso, 0.02, 0x1a1c24);

    // Scarf & flowing tail
    const scarf = new THREE.Mesh(track(new THREE.TorusGeometry(0.135, 0.042, 8, 16)), scarfMat);
    scarf.rotation.x = Math.PI / 2;
    scarf.position.set(0, 0.90, 0);
    const scarfTail = new THREE.Mesh(track(new THREE.BoxGeometry(0.08, 0.34, 0.03)), scarfMat);
    scarfTail.position.set(0, -0.15, -0.14);
    scarf.add(scarfTail);

    // Arms
    const armGeo = track(new THREE.CylinderGeometry(0.045, 0.04, 0.36, 8));
    armGeo.translate(0, -0.16, 0);
    const leftArm = new THREE.Group();
    leftArm.position.set(-0.19, 0.86, 0);
    leftArm.add(new THREE.Mesh(armGeo, shirtMat));
    const lHand = new THREE.Mesh(track(new THREE.SphereGeometry(0.05, 8, 8)), skinMat);
    lHand.position.set(0, -0.34, 0);
    leftArm.add(lHand);

    const rightArm = new THREE.Group();
    rightArm.position.set(0.19, 0.86, 0);
    rightArm.add(new THREE.Mesh(armGeo, shirtMat));
    const rHand = new THREE.Mesh(track(new THREE.SphereGeometry(0.05, 8, 8)), skinMat);
    rHand.position.set(0, -0.34, 0);
    rightArm.add(rHand);

    // Head + Expressive Face
    const headGroup = new THREE.Group();
    headGroup.position.set(0, 1.07, 0);
    const headMesh = new THREE.Mesh(track(new THREE.SphereGeometry(0.195, 16, 14)), skinMat);
    addInkOutline(headMesh, 0.02, 0x1a1c24);
    const hairDome = new THREE.Mesh(track(new THREE.SphereGeometry(0.208, 16, 12, 0, Math.PI * 2, 0, Math.PI * 0.62)), hairMat);
    hairDome.position.set(0, 0.02, -0.015);

    const eyeGeo = track(new THREE.SphereGeometry(0.036, 8, 8));
    const pupilGeo = track(new THREE.SphereGeometry(0.021, 8, 8));
    const lEye = new THREE.Mesh(eyeGeo, eyeWhiteMat); lEye.position.set(-0.07, 0.01, 0.165);
    const rEye = new THREE.Mesh(eyeGeo, eyeWhiteMat); rEye.position.set(0.07, 0.01, 0.165);
    const lPupil = new THREE.Mesh(pupilGeo, eyePupilMat); lPupil.position.set(-0.07, 0.01, 0.192);
    const rPupil = new THREE.Mesh(pupilGeo, eyePupilMat); rPupil.position.set(0.07, 0.01, 0.192);

    const browGeo = track(new THREE.BoxGeometry(0.07, 0.015, 0.015));
    const lBrow = new THREE.Mesh(browGeo, hairMat); lBrow.position.set(-0.07, 0.068, 0.185);
    const rBrow = new THREE.Mesh(browGeo, hairMat); rBrow.position.set(0.07, 0.068, 0.185);

    const mouthMesh = new THREE.Mesh(track(new THREE.SphereGeometry(0.028, 8, 6)), track(new THREE.MeshBasicMaterial({ color: 0x993333 })));
    mouthMesh.position.set(0, -0.068, 0.178);
    mouthMesh.scale.set(1.2, 0.4, 0.5);

    const blushL = new THREE.Mesh(track(new THREE.SphereGeometry(0.03, 6, 6)), blushMat); blushL.position.set(-0.11, -0.035, 0.16);
    const blushR = new THREE.Mesh(track(new THREE.SphereGeometry(0.03, 6, 6)), blushMat); blushR.position.set(0.11, -0.035, 0.16);

    const sweatDrop = new THREE.Mesh(track(new THREE.ConeGeometry(0.025, 0.07, 6)), sweatMat);
    sweatDrop.position.set(0.16, 0.08, 0.14);
    sweatDrop.visible = false;

    headGroup.add(headMesh, hairDome, lEye, rEye, lPupil, rPupil, lBrow, rBrow, mouthMesh, blushL, blushR, sweatDrop);
    bodyPivot.add(leftLeg, rightLeg, torso, scarf, leftArm, rightArm, headGroup);

    const headWorld = new THREE.Vector3();

    return {
      root,
      update(t, st) {
        const s = st || {};
        const em = s.emotion || "calm";
        const walkSpd = s.walkSpeed != null ? s.walkSpeed : (s.action === "run" ? 9.5 : (s.action === "walk" ? 5.0 : 0));
        const blink = s.blink != null ? s.blink : ((t % 3.5 > 3.35) ? 1 : 0);
        const wind = s.windStrength != null ? s.windStrength : 1.0;

        if (walkSpd > 0.1) {
          const swing = Math.sin(t * walkSpd) * (s.action === "run" ? 0.72 : 0.44);
          leftLeg.rotation.x = swing;
          rightLeg.rotation.x = -swing;
          leftArm.rotation.x = -swing * 0.8;
          rightArm.rotation.x = swing * 0.8;
          bodyPivot.position.y = Math.abs(Math.sin(t * walkSpd)) * (s.action === "run" ? 0.09 : 0.04);
        } else {
          const breath = Math.sin(t * 2.2) * 0.015;
          leftLeg.rotation.x = 0;
          rightLeg.rotation.x = 0;
          leftArm.rotation.x = Math.sin(t * 1.6) * 0.06;
          rightArm.rotation.x = -Math.sin(t * 1.6) * 0.06;
          bodyPivot.position.y = breath;
        }

        headGroup.rotation.y = s.headYaw || Math.sin(t * 0.9) * 0.1;
        headGroup.rotation.x = s.headPitch || 0;
        scarfTail.rotation.x = 0.28 + Math.sin(t * 4.5 * wind) * 0.22;

        // Blink & Emotion Expressions
        const eyeScaleY = Math.max(0.1, 1 - blink * 0.9);
        lEye.scale.y = rEye.scale.y = eyeScaleY;
        lPupil.scale.y = rPupil.scale.y = eyeScaleY;
        sweatDrop.visible = em === "scared";

        if (em === "angry") {
          lBrow.rotation.z = -0.35; rBrow.rotation.z = 0.35;
          mouthMesh.scale.set(1.4, 0.7, 0.5);
        } else if (em === "scared") {
          lBrow.rotation.z = 0.35; rBrow.rotation.z = -0.35;
          mouthMesh.scale.set(0.95, 1.45, 0.5);
          sweatDrop.position.y = 0.08 - ((t * 0.8) % 0.08);
        } else if (em === "happy" || em === "wonder") {
          lBrow.rotation.z = 0.14; rBrow.rotation.z = -0.14;
          mouthMesh.scale.set(1.3, 0.9, 0.5);
        } else {
          lBrow.rotation.z = 0; rBrow.rotation.z = 0;
          mouthMesh.scale.set(1.0, 0.35, 0.5);
        }
      },
      getHeadWorldPosition(outVec) {
        headGroup.getWorldPosition(headWorld);
        if (outVec) outVec.copy(headWorld);
        return headWorld;
      }
    };
  }

  // ---- Organic 3D/2.5D Cute Wolf Cub Character ----
  function createWolfCubCharacter(opts) {
    const o = opts || {};
    const root = new THREE.Group();
    const darkFur = createGhibliMaterial({ color: 0x222633 });
    const silverFur = createGhibliMaterial({ color: 0xe6ebf5 });
    const noseMat = createGhibliMaterial({ color: 0x101219 });
    const eyeWhite = track(new THREE.MeshBasicMaterial({ color: 0xffffff }));
    const pupilMat = track(new THREE.MeshBasicMaterial({ color: 0x1a1530 }));
    const sweatMat = track(new THREE.MeshBasicMaterial({ color: 0x38bdf8 }));

    const bodyGroup = new THREE.Group();
    root.add(bodyGroup);

    // Torso + Silver Chest Fluff
    const torso = new THREE.Mesh(track(new THREE.SphereGeometry(0.32, 14, 12)), darkFur);
    torso.scale.set(0.92, 0.85, 1.35);
    torso.position.set(0, 0.42, 0);
    addInkOutline(torso, 0.022, 0x101218);

    const ruff = new THREE.Mesh(track(new THREE.SphereGeometry(0.24, 12, 10)), silverFur);
    ruff.position.set(0, 0.44, 0.30);
    ruff.scale.set(1.05, 0.92, 0.85);

    // Fluffy Tail with silver tip
    const tailGroup = new THREE.Group();
    tailGroup.position.set(0, 0.52, -0.38);
    const tailBase = new THREE.Mesh(track(new THREE.ConeGeometry(0.14, 0.48, 10)), darkFur);
    tailBase.rotation.x = -0.65;
    tailBase.position.set(0, 0.16, -0.14);
    const tailTip = new THREE.Mesh(track(new THREE.SphereGeometry(0.13, 10, 8)), silverFur);
    tailTip.position.set(0, 0.34, -0.28);
    tailGroup.add(tailBase, tailTip);

    // 4 Organic Legs
    const legGeo = track(new THREE.CylinderGeometry(0.075, 0.06, 0.34, 8));
    legGeo.translate(0, -0.17, 0);
    function makePawLeg(x, z) {
      const g = new THREE.Group();
      g.position.set(x, 0.36, z);
      g.add(new THREE.Mesh(legGeo, darkFur));
      const paw = new THREE.Mesh(track(new THREE.SphereGeometry(0.075, 8, 8)), silverFur);
      paw.position.set(0, -0.33, 0.03);
      g.add(paw);
      return g;
    }
    const legFL = makePawLeg(-0.15, 0.24);
    const legFR = makePawLeg(0.15, 0.24);
    const legBL = makePawLeg(-0.15, -0.22);
    const legBR = makePawLeg(0.15, -0.22);

    // Head + Pointed Ears + Expressive Face
    const head = new THREE.Group();
    head.position.set(0, 0.72, 0.32);
    const skull = new THREE.Mesh(track(new THREE.SphereGeometry(0.27, 16, 14)), darkFur);
    addInkOutline(skull, 0.02, 0x101218);
    const snout = new THREE.Mesh(track(new THREE.SphereGeometry(0.16, 12, 10)), silverFur);
    snout.position.set(0, -0.06, 0.18);
    snout.scale.set(1.15, 0.85, 1.0);
    const nose = new THREE.Mesh(track(new THREE.SphereGeometry(0.042, 8, 8)), noseMat);
    nose.position.set(0, -0.02, 0.32);

    const earGeo = track(new THREE.ConeGeometry(0.095, 0.24, 8));
    const lEar = new THREE.Mesh(earGeo, darkFur); lEar.position.set(-0.14, 0.26, -0.02); lEar.rotation.z = 0.25;
    const rEar = new THREE.Mesh(earGeo, darkFur); rEar.position.set(0.14, 0.26, -0.02); rEar.rotation.z = -0.25;

    const eGeo = track(new THREE.SphereGeometry(0.055, 10, 8));
    const pGeo = track(new THREE.SphereGeometry(0.034, 8, 8));
    const lEye = new THREE.Mesh(eGeo, eyeWhite); lEye.position.set(-0.11, 0.04, 0.22);
    const rEye = new THREE.Mesh(eGeo, eyeWhite); rEye.position.set(0.11, 0.04, 0.22);
    const lPupil = new THREE.Mesh(pGeo, pupilMat); lPupil.position.set(-0.11, 0.04, 0.265);
    const rPupil = new THREE.Mesh(pGeo, pupilMat); rPupil.position.set(0.11, 0.04, 0.265);

    const sweat = new THREE.Mesh(track(new THREE.ConeGeometry(0.032, 0.09, 6)), sweatMat);
    sweat.position.set(-0.22, 0.14, 0.14);
    sweat.visible = false;

    head.add(skull, snout, nose, lEar, rEar, lEye, rEye, lPupil, rPupil, sweat);
    bodyGroup.add(torso, ruff, tailGroup, legFL, legFR, legBL, legBR, head);

    const headWorld = new THREE.Vector3();
    return {
      root,
      update(t, st) {
        const s = st || {};
        const action = s.action || "walk";
        const speed = action === "run" ? 11.0 : (action === "leap" ? 7.0 : (action === "idle" ? 2.5 : 5.5));
        const stride = s.isSitting ? 0.05 : (action === "run" ? 0.68 : 0.42);
        const phase = t * speed;

        legFL.rotation.x = Math.sin(phase) * stride;
        legBR.rotation.x = Math.sin(phase) * stride;
        legFR.rotation.x = -Math.sin(phase) * stride;
        legBL.rotation.x = -Math.sin(phase) * stride;

        if (s.isSitting) {
          bodyGroup.position.y = -0.06;
          bodyGroup.rotation.x = -0.22;
        } else if (action === "leap") {
          const hop = Math.max(0, Math.sin(phase * 0.7));
          bodyGroup.position.y = hop * 0.45;
          bodyGroup.rotation.x = -hop * 0.18;
        } else {
          bodyGroup.position.y = Math.abs(Math.sin(phase)) * 0.07;
          bodyGroup.rotation.x = Math.sin(phase * 2) * 0.04;
        }

        tailGroup.rotation.y = Math.sin(t * 6.5) * 0.35;
        tailGroup.rotation.x = Math.cos(t * 4.0) * 0.12;
        head.rotation.y = s.headYaw || Math.sin(t * 1.4) * 0.12;
        head.rotation.x = s.headPitch || Math.sin(t * 2.1) * 0.05;

        const blink = ((t % 3.6) > 3.45) ? 0.15 : 1.0;
        lEye.scale.y = rEye.scale.y = blink;
        lPupil.scale.y = rPupil.scale.y = blink;
        sweat.visible = s.emotion === "scared";
      },
      getHeadWorldPosition(out) {
        head.getWorldPosition(headWorld);
        if (out) out.copy(headWorld);
        return headWorld;
      }
    };
  }

  // ---- Modular Callable Assets & Dynamic AI DNA Registry ----
  const customCatalog = new Map();

  function parseHexColor(val, fallback) {
    if (typeof val === "number" && !isNaN(val)) return val;
    if (typeof val === "string") {
      const cleaned = val.trim().replace(/^#/, "").replace(/^0x/i, "");
      if (/^[0-9a-fA-F]{6}$/.test(cleaned)) {
        return parseInt(cleaned, 16);
      }
    }
    return fallback;
  }

  function colorIntToCss(col) {
    return "#" + ("000000" + (col & 0xffffff).toString(16)).slice(-6);
  }

  function createCustomCharacter(dnaInput, opts) {
    const dna = Object.assign({}, dnaInput || {}, opts || {});
    const pal = dna.palette || {};
    const prop = dna.proportions || {};
    const det = dna.details || {};

    const bodyType = String(dna.bodyType || "humanoid").toLowerCase();
    const primaryCol = parseHexColor(pal.primary, 0x3b82f6);
    const secondaryCol = parseHexColor(pal.secondary, 0x1e293b);
    const accentCol = parseHexColor(pal.accent, 0xf59e0b);
    const skinCol = parseHexColor(pal.skin, 0xf6c59a);
    const hairCol = parseHexColor(pal.hair, 0x2a211d);
    const eyeCol = parseHexColor(pal.eyes, 0x1f2937);
    const outlineCol = parseHexColor(pal.outline, 0x141622);

    const headScale = clamp(Number(prop.headScale || 1.0), 0.7, 1.65);
    const torsoH = clamp(Number(prop.torsoHeight || 1.0), 0.65, 1.4);
    const torsoW = clamp(Number(prop.torsoWidth || 1.0), 0.7, 1.5);
    const earType = String(prop.earType || "human").toLowerCase();
    const tailType = String(prop.tailType || "none").toLowerCase();
    const headwear = String(prop.headwear || "none").toLowerCase();

    if (bodyType.includes("quad") || bodyType.includes("animal") || bodyType.includes("wolf") || bodyType.includes("cat_4")) {
      const root = new THREE.Group();
      const bodyGroup = new THREE.Group();
      root.add(bodyGroup);
      const furMat = createGhibliMaterial({ color: primaryCol });
      const bellyMat = createGhibliMaterial({ color: secondaryCol });
      const accentMat = createGhibliMaterial({ color: accentCol });
      const noseMat = createGhibliMaterial({ color: outlineCol });
      const eyeWMat = track(new THREE.MeshBasicMaterial({ color: 0xffffff }));
      const pupilMat = track(new THREE.MeshBasicMaterial({ color: eyeCol }));
      const sweatMat = track(new THREE.MeshBasicMaterial({ color: 0x38bdf8 }));

      const torso = new THREE.Mesh(track(new THREE.SphereGeometry(0.32, 14, 12)), furMat);
      torso.scale.set(0.92 * torsoW, 0.85 * torsoH, 1.35);
      torso.position.set(0, 0.42, 0);
      addInkOutline(torso, 0.022, outlineCol);

      const ruff = new THREE.Mesh(track(new THREE.SphereGeometry(0.23, 12, 10)), bellyMat);
      ruff.position.set(0, 0.44, 0.28);
      ruff.scale.set(1.05, 0.92, 0.85);

      const tailGroup = new THREE.Group();
      tailGroup.position.set(0, 0.52, -0.38);
      if (tailType !== "none") {
        const tailBase = new THREE.Mesh(track(new THREE.ConeGeometry(0.13, 0.48, 10)), furMat);
        tailBase.rotation.x = -0.65;
        tailBase.position.set(0, 0.16, -0.14);
        const tailTip = new THREE.Mesh(track(new THREE.SphereGeometry(0.12, 10, 8)), bellyMat);
        tailTip.position.set(0, 0.34, -0.28);
        tailGroup.add(tailBase, tailTip);
      }

      const legGeo = track(new THREE.CylinderGeometry(0.075, 0.06, 0.34, 8));
      legGeo.translate(0, -0.17, 0);
      function mkLeg(x, z) {
        const g = new THREE.Group();
        g.position.set(x, 0.36, z);
        g.add(new THREE.Mesh(legGeo, furMat));
        const paw = new THREE.Mesh(track(new THREE.SphereGeometry(0.075, 8, 8)), bellyMat);
        paw.position.set(0, -0.33, 0.03);
        g.add(paw);
        return g;
      }
      const legFL = mkLeg(-0.15, 0.24), legFR = mkLeg(0.15, 0.24);
      const legBL = mkLeg(-0.15, -0.22), legBR = mkLeg(0.15, -0.22);

      const head = new THREE.Group();
      head.position.set(0, 0.72, 0.32);
      head.scale.setScalar(headScale);
      const skull = new THREE.Mesh(track(new THREE.SphereGeometry(0.27, 16, 14)), furMat);
      addInkOutline(skull, 0.02, outlineCol);
      const snout = new THREE.Mesh(track(new THREE.SphereGeometry(0.15, 12, 10)), bellyMat);
      snout.position.set(0, -0.06, 0.18);
      snout.scale.set(1.15, 0.85, 1.0);
      const nose = new THREE.Mesh(track(new THREE.SphereGeometry(0.04, 8, 8)), noseMat);
      nose.position.set(0, -0.02, 0.31);

      const earLen = earType.includes("bunny") ? 0.38 : 0.24;
      const earGeo = track(new THREE.ConeGeometry(0.09, earLen, 8));
      const lEar = new THREE.Mesh(earGeo, furMat); lEar.position.set(-0.14, 0.24 + earLen * 0.2, -0.02); lEar.rotation.z = 0.22;
      const rEar = new THREE.Mesh(earGeo, furMat); rEar.position.set(0.14, 0.24 + earLen * 0.2, -0.02); rEar.rotation.z = -0.22;

      const eGeo = track(new THREE.SphereGeometry(0.056, 10, 8));
      const pGeo = track(new THREE.SphereGeometry(0.034, 8, 8));
      const lEye = new THREE.Mesh(eGeo, eyeWMat); lEye.position.set(-0.11, 0.04, 0.22);
      const rEye = new THREE.Mesh(eGeo, eyeWMat); rEye.position.set(0.11, 0.04, 0.22);
      const lPupil = new THREE.Mesh(pGeo, pupilMat); lPupil.position.set(-0.11, 0.04, 0.265);
      const rPupil = new THREE.Mesh(pGeo, pupilMat); rPupil.position.set(0.11, 0.04, 0.265);

      const sweat = new THREE.Mesh(track(new THREE.ConeGeometry(0.032, 0.09, 6)), sweatMat);
      sweat.position.set(-0.22, 0.14, 0.14);
      sweat.visible = false;

      if (prop.scarf) {
        const sc = new THREE.Mesh(track(new THREE.TorusGeometry(0.22, 0.045, 8, 16)), accentMat);
        sc.rotation.x = Math.PI / 2;
        sc.position.set(0, 0.56, 0.22);
        bodyGroup.add(sc);
      }
      if (headwear.includes("cap") || headwear.includes("hat")) {
        const cap = new THREE.Mesh(track(new THREE.ConeGeometry(0.18, 0.18, 12)), accentMat);
        cap.position.set(0, 0.30, 0);
        head.add(cap);
      }

      head.add(skull, snout, nose, lEar, rEar, lEye, rEye, lPupil, rPupil, sweat);
      bodyGroup.add(torso, ruff, tailGroup, legFL, legFR, legBL, legBR, head);

      const headWorld = new THREE.Vector3();
      return {
        root,
        update(t, st) {
          const s = st || {};
          const action = s.action || dna.defaultAction || "walk";
          const em = s.emotion || dna.defaultEmotion || "happy";
          const speed = action === "run" ? 11.0 : (action === "leap" ? 7.0 : (action === "idle" ? 2.5 : 5.5));
          const stride = action === "idle" ? 0.05 : (action === "run" ? 0.68 : 0.42);
          const phase = t * speed;
          legFL.rotation.x = Math.sin(phase) * stride;
          legBR.rotation.x = Math.sin(phase) * stride;
          legFR.rotation.x = -Math.sin(phase) * stride;
          legBL.rotation.x = -Math.sin(phase) * stride;
          if (action === "leap") {
            const hop = Math.max(0, Math.sin(phase * 0.7));
            bodyGroup.position.y = hop * 0.45;
            bodyGroup.rotation.x = -hop * 0.18;
          } else {
            bodyGroup.position.y = Math.abs(Math.sin(phase)) * 0.07;
            bodyGroup.rotation.x = Math.sin(phase * 2) * 0.04;
          }
          tailGroup.rotation.y = Math.sin(t * 6.5) * 0.35;
          head.rotation.y = s.headYaw || Math.sin(t * 1.4) * 0.12;
          head.rotation.x = s.headPitch || Math.sin(t * 2.1) * 0.05;
          const blink = ((t % 3.6) > 3.45) ? 0.15 : 1.0;
          lEye.scale.y = rEye.scale.y = blink;
          lPupil.scale.y = rPupil.scale.y = blink;
          sweat.visible = em === "scared";
          if (sweat.visible) sweat.position.y = 0.14 - ((t * 0.7) % 0.08);
        },
        getHeadWorldPosition(out) {
          head.getWorldPosition(headWorld);
          if (out) out.copy(headWorld);
          return headWorld;
        }
      };
    }

    return createIllustrated2DCharacter(dna);
  }

  function shadeCssColor(hexCss, amount) {
    const c = parseHexColor(hexCss, 0x808080);
    const r = clamp(((c >> 16) & 255) + amount, 0, 255);
    const g = clamp(((c >> 8) & 255) + amount, 0, 255);
    const b = clamp((c & 255) + amount, 0, 255);
    return "#" + ((1 << 24) + (r << 16) + (g << 8) + b).toString(16).slice(1);
  }

  function roundedRectPath(ctx, x, y, w, h, r) {
    const rr = Math.min(r, w * 0.5, h * 0.5);
    ctx.beginPath();
    ctx.moveTo(x + rr, y);
    ctx.lineTo(x + w - rr, y);
    ctx.quadraticCurveTo(x + w, y, x + w, y + rr);
    ctx.lineTo(x + w, y + h - rr);
    ctx.quadraticCurveTo(x + w, y + h, x + w - rr, y + h);
    ctx.lineTo(x + rr, y + h);
    ctx.quadraticCurveTo(x, y + h, x, y + h - rr);
    ctx.lineTo(x, y + rr);
    ctx.quadraticCurveTo(x, y, x + rr, y);
    ctx.closePath();
  }

  function makePuppetCanvasTex(w, h, drawFn) {
    const cv = document.createElement("canvas");
    cv.width = w;
    cv.height = h;
    const ctx = cv.getContext("2d");
    ctx.lineJoin = "round";
    ctx.lineCap = "round";
    drawFn(ctx, w, h);
    const tex = new THREE.CanvasTexture(cv);
    tex.encoding = THREE.sRGBEncoding;
    tex.magFilter = THREE.LinearFilter;
    tex.minFilter = THREE.LinearMipmapLinearFilter;
    tex.needsUpdate = true;
    return track(tex);
  }

  function drawFabricPattern(ctx, x, y, w, h, pattern, patternCss) {
    if (!pattern || pattern === "solid" || pattern === "none") return;
    ctx.save();
    ctx.strokeStyle = patternCss;
    ctx.fillStyle = patternCss;
    if (pattern === "plaid") {
      ctx.globalAlpha = 0.42;
      ctx.lineWidth = 2.6;
      for (let gx = x; gx <= x + w; gx += 14) {
        ctx.beginPath(); ctx.moveTo(gx, y); ctx.lineTo(gx, y + h); ctx.stroke();
      }
      for (let gy = y; gy <= y + h; gy += 14) {
        ctx.beginPath(); ctx.moveTo(x, gy); ctx.lineTo(x + w, gy); ctx.stroke();
      }
      ctx.globalAlpha = 0.16;
      ctx.lineWidth = 5;
      for (let gx = x + 7; gx <= x + w; gx += 28) {
        ctx.beginPath(); ctx.moveTo(gx, y); ctx.lineTo(gx, y + h); ctx.stroke();
      }
    } else if (pattern === "striped") {
      ctx.globalAlpha = 0.35;
      ctx.lineWidth = 4;
      for (let gx = x; gx <= x + w; gx += 16) {
        ctx.beginPath(); ctx.moveTo(gx, y); ctx.lineTo(gx, y + h); ctx.stroke();
      }
    } else if (pattern === "dots") {
      ctx.globalAlpha = 0.4;
      for (let gx = x + 8; gx <= x + w; gx += 18) {
        for (let gy = y + 8; gy <= y + h; gy += 18) {
          ctx.beginPath(); ctx.arc(gx, gy, 3.2, 0, Math.PI * 2); ctx.fill();
        }
      }
    }
    ctx.restore();
  }

  function createIllustrated2DCharacter(dna) {
    const pal = dna.palette || {};
    const prop = dna.proportions || {};
    const det = dna.details || {};

    const bodyType = String(dna.bodyType || "humanoid").toLowerCase();
    const isChibi = bodyType.includes("chibi") || bodyType.includes("spirit") || bodyType.includes("creature");
    const bodyBuild = String(dna.bodyBuild || (Number(prop.torsoWidth) >= 1.18 ? "chubby" : "average")).toLowerCase();
    const outfit = String(dna.outfit || (prop.scarf ? "jacket" : "casual_tee")).toLowerCase();
    const pattern = String(dna.pattern || "solid").toLowerCase();
    const hairStyle = String(dna.hairStyle || "short").toLowerCase();
    const glassesStyle = String(dna.glassesStyle || (prop.glasses ? "round_thick" : "none")).toLowerCase();
    const earType = String(prop.earType || "human").toLowerCase();
    const tailType = String(prop.tailType || "none").toLowerCase();
    const headwear = String(prop.headwear || "none").toLowerCase();

    const primaryCss = colorIntToCss(parseHexColor(pal.primary, 0x3b82f6));
    const secondaryCss = colorIntToCss(parseHexColor(pal.secondary, 0x2b4c7e));
    const accentCss = colorIntToCss(parseHexColor(pal.accent, 0xf59e0b));
    const patternCss = colorIntToCss(parseHexColor(pal.patternHex, parseHexColor(pal.outline, 0x5c4b3b)));
    const innerCss = colorIntToCss(parseHexColor(pal.innerHex, 0xf8fafc));
    const shoeCss = colorIntToCss(parseHexColor(pal.shoes, 0x7c4a2d));
    const skinCss = colorIntToCss(parseHexColor(pal.skin, 0xf6c59a));
    const hairCss = colorIntToCss(parseHexColor(pal.hair, 0x1a1c24));
    const eyeCss = colorIntToCss(parseHexColor(pal.eyes, 0x1e293b));
    const outlineCss = colorIntToCss(parseHexColor(pal.outline, 0x141622));

    const skinShadow = shadeCssColor(skinCss, -24);
    const primaryShadow = shadeCssColor(primaryCss, -28);
    const primaryLight = shadeCssColor(primaryCss, 18);
    const secondaryShadow = shadeCssColor(secondaryCss, -24);
    const hairHighlight = shadeCssColor(hairCss, 48);

    const headScale = clamp(Number(prop.headScale || (isChibi ? 1.18 : 1.0)), 0.8, 1.45);
    const torsoH = clamp(Number(prop.torsoHeight || 1.0), 0.72, 1.3);
    const baseBuildW = bodyBuild === "chubby" ? 1.28 : (bodyBuild === "slim" ? 0.86 : 1.0);
    const torsoW = clamp(Number(prop.torsoWidth || 1.0) * (bodyBuild === "chubby" && Number(prop.torsoWidth || 1) < 1.12 ? 1.24 : 1.0), 0.8, 1.42);
    const wMul = Math.max(baseBuildW * 0.9, torsoW);

    const root = new THREE.Group();
    const bodyPivot = new THREE.Group();
    root.add(bodyPivot);

    function makePlane(tex, pw, ph, zOffset) {
      const mat = track(new THREE.MeshBasicMaterial({
        map: tex,
        transparent: true,
        depthWrite: false,
        side: THREE.DoubleSide
      }));
      const mesh = new THREE.Mesh(track(new THREE.PlaneGeometry(pw, ph)), mat);
      mesh.position.z = zOffset;
      return mesh;
    }

    // 1. Leg & Loafer/Shoe Texture (hip pivot at top of plane)
    function makeLegTex(isFront) {
      return makePuppetCanvasTex(192, 256, (ctx, w, h) => {
        ctx.clearRect(0, 0, w, h);
        const legW = bodyBuild === "chubby" ? 68 : (bodyBuild === "slim" ? 44 : 54);
        const lx = w * 0.48 - legW * 0.5;
        const pCol = isFront ? secondaryCss : secondaryShadow;
        const pDark = shadeCssColor(pCol, -26);

        // Pants leg
        const grad = ctx.createLinearGradient(lx, 0, lx + legW, 0);
        grad.addColorStop(0, pDark);
        grad.addColorStop(0.45, pCol);
        grad.addColorStop(1, shadeCssColor(pCol, 14));
        ctx.fillStyle = grad;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 6.5;

        ctx.beginPath();
        ctx.moveTo(lx + 4, 16);
        ctx.quadraticCurveTo(lx - 4, h * 0.42, lx + 8, h * 0.73);
        ctx.lineTo(lx + legW - 6, h * 0.73);
        ctx.quadraticCurveTo(lx + legW + 4, h * 0.42, lx + legW - 2, 16);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        // Denim cuff fold
        ctx.fillStyle = shadeCssColor(pCol, 24);
        roundedRectPath(ctx, lx + 5, h * 0.67, legW - 11, 16, 6);
        ctx.fill();
        ctx.stroke();

        // Stylized Loafer / Shoe
        ctx.fillStyle = shoeCss;
        ctx.beginPath();
        ctx.moveTo(lx + 8, h * 0.75);
        ctx.quadraticCurveTo(lx + legW + 26, h * 0.75, lx + legW + 30, h * 0.88);
        ctx.quadraticCurveTo(lx + legW + 26, h * 0.94, lx + 2, h * 0.94);
        ctx.quadraticCurveTo(lx - 4, h * 0.85, lx + 8, h * 0.75);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        // Loafer strap & sole
        ctx.fillStyle = shadeCssColor(shoeCss, -34);
        roundedRectPath(ctx, lx + 3, h * 0.89, legW + 24, 9, 4);
        ctx.fill();
        ctx.strokeStyle = shadeCssColor(shoeCss, 32);
        ctx.lineWidth = 3.5;
        ctx.beginPath();
        ctx.moveTo(lx + legW * 0.42, h * 0.78);
        ctx.lineTo(lx + legW * 0.82, h * 0.81);
        ctx.stroke();
      });
    }

    const legLen = isChibi ? 0.50 : 0.68;
    const legPlaneW = 0.56 * Math.max(1.0, wMul * 0.9);
    const hipY = legLen * 0.82;

    const backLeg = new THREE.Group();
    backLeg.position.set(-0.12 * wMul, hipY, -0.04);
    const backLegMesh = makePlane(makeLegTex(false), legPlaneW, legLen, 0);
    backLegMesh.position.set(0.02, -legLen * 0.45, 0);
    backLeg.add(backLegMesh);

    const frontLeg = new THREE.Group();
    frontLeg.position.set(0.11 * wMul, hipY, 0.04);
    const frontLegMesh = makePlane(makeLegTex(true), legPlaneW, legLen, 0);
    frontLegMesh.position.set(0.02, -legLen * 0.45, 0);
    frontLeg.add(frontLegMesh);

    // 2. Torso Canvas (blazer/suit/hoodie/kimono/dress/tee + patterns + pocket square)
    const torsoTex = makePuppetCanvasTex(320, 320, (ctx, w, h) => {
      ctx.clearRect(0, 0, w, h);
      const cx = w * 0.5;
      const halfW = bodyBuild === "chubby" ? 116 : (bodyBuild === "slim" ? 72 : 90);
      const topY = 38;
      const botY = 278;

      // Jacket / Shirt Base Silhouette
      const tGrad = ctx.createLinearGradient(cx - halfW, topY, cx + halfW, botY);
      tGrad.addColorStop(0, primaryLight);
      tGrad.addColorStop(0.55, primaryCss);
      tGrad.addColorStop(1, primaryShadow);

      ctx.fillStyle = tGrad;
      ctx.strokeStyle = outlineCss;
      ctx.lineWidth = 7.5;
      ctx.beginPath();
      ctx.moveTo(cx - halfW * 0.70, topY + 12);
      ctx.quadraticCurveTo(cx, topY - 4, cx + halfW * 0.70, topY + 12);
      ctx.quadraticCurveTo(cx + halfW * 1.08, (topY + botY) * 0.55, cx + halfW * 0.92, botY - 12);
      ctx.quadraticCurveTo(cx, botY + 18, cx - halfW * 0.92, botY - 12);
      ctx.quadraticCurveTo(cx - halfW * 1.08, (topY + botY) * 0.55, cx - halfW * 0.70, topY + 12);
      ctx.closePath();
      ctx.fill();

      // Clipped Fabric Pattern (plaid / striped / dots)
      ctx.save();
      ctx.clip();
      drawFabricPattern(ctx, cx - halfW - 10, topY, halfW * 2 + 20, botY - topY + 20, pattern, patternCss);
      ctx.restore();
      ctx.stroke();

      // Outfit-specific details
      if (outfit.includes("blazer") || outfit.includes("suit") || outfit.includes("jacket")) {
        // Inner white/contrasting tee V-panel
        ctx.fillStyle = innerCss;
        ctx.beginPath();
        ctx.moveTo(cx - halfW * 0.34, topY + 6);
        ctx.lineTo(cx + halfW * 0.34, topY + 6);
        ctx.lineTo(cx + 8, botY * 0.72);
        ctx.lineTo(cx - 12, botY * 0.72);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        // Blazer Lapels (Left + Right)
        ctx.fillStyle = primaryLight;
        ctx.beginPath();
        ctx.moveTo(cx - halfW * 0.42, topY + 8);
        ctx.lineTo(cx - halfW * 0.24, topY + 62);
        ctx.lineTo(cx - halfW * 0.44, topY + 76);
        ctx.lineTo(cx - 8, botY * 0.72);
        ctx.lineTo(cx - halfW * 0.35, topY + 12);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(cx + halfW * 0.42, topY + 8);
        ctx.lineTo(cx + halfW * 0.24, topY + 62);
        ctx.lineTo(cx + halfW * 0.44, topY + 76);
        ctx.lineTo(cx + 8, botY * 0.72);
        ctx.lineTo(cx + halfW * 0.35, topY + 12);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        // Center Button & Jacket Hem Split
        ctx.fillStyle = shadeCssColor(patternCss, -25);
        ctx.beginPath();
        ctx.arc(cx - 2, botY * 0.73, 7.5, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(cx - 2, botY * 0.76);
        ctx.lineTo(cx - 4, botY + 3);
        ctx.stroke();

        // Pocket Square + Flap Pocket
        ctx.fillStyle = accentCss;
        ctx.beginPath();
        ctx.moveTo(cx + halfW * 0.30, topY + 84);
        ctx.lineTo(cx + halfW * 0.44, topY + 60);
        ctx.lineTo(cx + halfW * 0.56, topY + 76);
        ctx.lineTo(cx + halfW * 0.66, topY + 66);
        ctx.lineTo(cx + halfW * 0.62, topY + 90);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();

        ctx.fillStyle = primaryCss;
        roundedRectPath(ctx, cx + halfW * 0.28, topY + 86, halfW * 0.38, 12, 4);
        ctx.fill();
        ctx.stroke();

        // Lower Flap Pocket
        roundedRectPath(ctx, cx + halfW * 0.26, botY - 76, halfW * 0.44, 18, 5);
        ctx.fill();
        ctx.stroke();
      } else if (outfit.includes("hoodie")) {
        ctx.fillStyle = primaryShadow;
        roundedRectPath(ctx, cx - halfW * 0.55, botY - 84, halfW * 1.1, 64, 18);
        ctx.fill();
        ctx.stroke();
        // Hood drawstring cords
        ctx.strokeStyle = innerCss;
        ctx.lineWidth = 6;
        ctx.beginPath(); ctx.moveTo(cx - 18, topY + 28); ctx.lineTo(cx - 18, topY + 94); ctx.stroke();
        ctx.beginPath(); ctx.moveTo(cx + 18, topY + 28); ctx.lineTo(cx + 18, topY + 94); ctx.stroke();
      } else if (outfit.includes("kimono")) {
        ctx.fillStyle = innerCss;
        ctx.beginPath();
        ctx.moveTo(cx - halfW * 0.35, topY + 8);
        ctx.lineTo(cx + halfW * 0.35, topY + 8);
        ctx.lineTo(cx, topY + 95);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = accentCss;
        roundedRectPath(ctx, cx - halfW * 0.88, botY - 94, halfW * 1.76, 44, 8);
        ctx.fill();
        ctx.stroke();
      } else if (outfit.includes("dress")) {
        ctx.fillStyle = accentCss;
        roundedRectPath(ctx, cx - halfW * 0.78, (topY + botY) * 0.52, halfW * 1.56, 22, 6);
        ctx.fill();
        ctx.stroke();
      } else {
        // Casual Tee crew neck
        ctx.fillStyle = skinCss;
        ctx.beginPath();
        ctx.ellipse(cx, topY + 14, halfW * 0.34, 18, 0, 0, Math.PI);
        ctx.fill();
        ctx.stroke();
      }
    });

    const actualTorsoH = (isChibi ? 0.62 : 0.80) * torsoH;
    const actualTorsoW = (isChibi ? 0.78 : 0.92) * wMul;
    const torsoY = hipY + actualTorsoH * 0.42;
    const torsoMesh = makePlane(torsoTex, actualTorsoW, actualTorsoH, 0.0);
    torsoMesh.position.set(0, torsoY, 0.0);

    // Optional Backpack behind torso
    let backpackMesh = null;
    if (prop.backpack) {
      const packTex = makePuppetCanvasTex(192, 192, (ctx, w, h) => {
        ctx.fillStyle = accentCss;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 7;
        roundedRectPath(ctx, 36, 24, 112, 140, 26);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = shadeCssColor(accentCss, -28);
        roundedRectPath(ctx, 48, 88, 88, 56, 14);
        ctx.fill();
        ctx.stroke();
      });
      backpackMesh = makePlane(packTex, 0.46, 0.46, -0.07);
      backpackMesh.position.set(-0.22 * wMul, torsoY + 0.04, -0.07);
      bodyPivot.add(backpackMesh);
    }

    // Optional Fluffy / Thin Tail
    let tailGroup = null;
    if (tailType === "fluffy" || tailType === "thin") {
      const tailTex = makePuppetCanvasTex(192, 192, (ctx, w, h) => {
        ctx.fillStyle = primaryCss;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 7;
        ctx.beginPath();
        ctx.moveTo(w * 0.78, h * 0.78);
        ctx.bezierCurveTo(w * 0.25, h * 0.72, w * 0.14, h * 0.22, w * 0.48, h * 0.18);
        ctx.bezierCurveTo(w * 0.76, h * 0.16, w * 0.82, h * 0.56, w * 0.78, h * 0.78);
        ctx.fill();
        ctx.stroke();
      });
      tailGroup = new THREE.Group();
      tailGroup.position.set(-0.26 * wMul, hipY + 0.08, -0.08);
      const tMesh = makePlane(tailTex, 0.56, 0.56, 0);
      tMesh.position.set(-0.18, 0.12, 0);
      tailGroup.add(tMesh);
      bodyPivot.add(tailGroup);
    }

    // 3. Articulated Sleeve & Hand Textures (shoulder pivot at top)
    function makeArmTex(isFront) {
      return makePuppetCanvasTex(192, 256, (ctx, w, h) => {
        ctx.clearRect(0, 0, w, h);
        const armW = bodyBuild === "chubby" ? 56 : (bodyBuild === "slim" ? 36 : 44);
        const ax = w * 0.5 - armW * 0.5;
        const sleeveCol = isFront ? primaryCss : primaryShadow;

        // Jacket/Shirt Sleeve
        ctx.fillStyle = sleeveCol;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 6.5;
        roundedRectPath(ctx, ax, 14, armW, h * 0.64, armW * 0.42);
        ctx.save();
        ctx.clip();
        drawFabricPattern(ctx, ax, 14, armW, h * 0.64, pattern, patternCss);
        ctx.restore();
        ctx.stroke();

        // Sleeve Cuff / Wrist Opening
        ctx.fillStyle = shadeCssColor(sleeveCol, 22);
        roundedRectPath(ctx, ax - 2, h * 0.62, armW + 4, 15, 6);
        ctx.fill();
        ctx.stroke();

        // Cel-shaded Hand + Fingers
        ctx.fillStyle = skinCss;
        ctx.beginPath();
        ctx.ellipse(w * 0.5, h * 0.78, armW * 0.42, 28, 0, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
        // Cute Thumb
        ctx.beginPath();
        ctx.ellipse(w * 0.5 + armW * 0.34, h * 0.74, 10, 14, 0.4, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
      });
    }

    const armLen = isChibi ? 0.50 : 0.68;
    const armW = bodyBuild === "chubby" ? 0.46 : 0.38;
    const shoulderY = hipY + actualTorsoH * 0.76;

    const backArm = new THREE.Group();
    backArm.position.set(0.24 * wMul, shoulderY, -0.05);
    const backArmMesh = makePlane(makeArmTex(false), armW, armLen, 0);
    backArmMesh.position.set(0, -armLen * 0.42, 0);
    backArm.add(backArmMesh);

    const frontArm = new THREE.Group();
    frontArm.position.set(-0.28 * wMul, shoulderY, 0.05);
    const frontArmMesh = makePlane(makeArmTex(true), armW, armLen, 0);
    frontArmMesh.position.set(0, -armLen * 0.42, 0);
    frontArm.add(frontArmMesh);

    // Optional Scarf
    let scarfTail = null;
    if (prop.scarf || tailType === "cape") {
      const scarfTex = makePuppetCanvasTex(192, 192, (ctx, w, h) => {
        ctx.fillStyle = accentCss;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 7;
        roundedRectPath(ctx, 28, 36, 136, 44, 20);
        ctx.fill();
        ctx.stroke();
      });
      const scarfMesh = makePlane(scarfTex, 0.56 * wMul, 0.40, 0.06);
      scarfMesh.position.set(0, shoulderY + 0.05, 0.06);
      bodyPivot.add(scarfMesh);

      const stTex = makePuppetCanvasTex(128, 192, (ctx, w, h) => {
        ctx.fillStyle = accentCss;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 6.5;
        ctx.beginPath();
        ctx.moveTo(46, 16);
        ctx.quadraticCurveTo(18, 96, 26, 168);
        ctx.lineTo(74, 158);
        ctx.quadraticCurveTo(72, 92, 82, 16);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
      });
      scarfTail = makePlane(stTex, 0.34, 0.52, -0.06);
      scarfTail.position.set(-0.20 * wMul, shoulderY - 0.14, -0.06);
      bodyPivot.add(scarfTail);
    }

    // 4. Head Base + Hair + Ears + Headwear
    const headBaseTex = makePuppetCanvasTex(320, 320, (ctx, w, h) => {
      ctx.clearRect(0, 0, w, h);
      const cx = w * 0.50;
      const cy = h * 0.54;
      const headRx = bodyBuild === "chubby" ? 86 : 74;
      const headRy = bodyBuild === "chubby" ? 82 : 78;

      // Back Hair (for long / bob / ponytail / curly)
      ctx.fillStyle = hairCss;
      ctx.strokeStyle = outlineCss;
      ctx.lineWidth = 7;
      if (hairStyle.includes("long")) {
        roundedRectPath(ctx, cx - headRx - 18, cy - 30, (headRx + 18) * 2, 155, 36);
        ctx.fill(); ctx.stroke();
      } else if (hairStyle.includes("bob")) {
        roundedRectPath(ctx, cx - headRx - 14, cy - 28, (headRx + 14) * 2, 112, 32);
        ctx.fill(); ctx.stroke();
      } else if (hairStyle.includes("ponytail")) {
        ctx.beginPath();
        ctx.ellipse(cx - headRx - 18, cy - 4, 24, 58, 0.35, 0, Math.PI * 2);
        ctx.fill(); ctx.stroke();
      }

      // Animal Ears (if specified)
      if (earType.includes("cat") || earType.includes("wolf") || earType.includes("bunny")) {
        const earH = earType.includes("bunny") ? 96 : 56;
        ctx.fillStyle = hairCss;
        [-1, 1].forEach(side => {
          ctx.beginPath();
          ctx.moveTo(cx + side * 26, cy - headRy + 18);
          ctx.lineTo(cx + side * 58, cy - headRy - earH);
          ctx.lineTo(cx + side * 72, cy - headRy + 32);
          ctx.closePath();
          ctx.fill(); ctx.stroke();
        });
      }

      // Neck
      ctx.fillStyle = skinShadow;
      roundedRectPath(ctx, cx - 28, cy + headRy - 26, 56, 46, 12);
      ctx.fill(); ctx.stroke();

      // Human Side Ears
      ctx.fillStyle = skinCss;
      ctx.beginPath(); ctx.ellipse(cx - headRx + 2, cy + 12, 16, 22, -0.15, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
      ctx.beginPath(); ctx.ellipse(cx + headRx - 2, cy + 12, 15, 20, 0.15, 0, Math.PI * 2); ctx.fill(); ctx.stroke();

      // Head Face Silhouette (warm anime cel gradient + double chin curve if chubby)
      const fGrad = ctx.createRadialGradient(cx + 14, cy - 18, 18, cx, cy, headRx * 1.15);
      fGrad.addColorStop(0, shadeCssColor(skinCss, 12));
      fGrad.addColorStop(0.75, skinCss);
      fGrad.addColorStop(1, skinShadow);
      ctx.fillStyle = fGrad;
      ctx.beginPath();
      ctx.ellipse(cx, cy, headRx, headRy, 0, 0, Math.PI * 2);
      ctx.fill();
      ctx.stroke();

      // Cute anime nose & warm cheek blush
      ctx.fillStyle = "rgba(244, 114, 130, 0.34)";
      ctx.beginPath(); ctx.ellipse(cx - 38, cy + 20, 18, 11, 0, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.ellipse(cx + 46, cy + 16, 17, 10, 0, 0, Math.PI * 2); ctx.fill();

      ctx.strokeStyle = shadeCssColor(skinCss, -58);
      ctx.lineWidth = 4;
      ctx.beginPath();
      ctx.arc(cx + 12, cy + 6, 8, -0.4, 1.5);
      ctx.stroke();

      // Front Hair Style
      ctx.fillStyle = hairCss;
      ctx.strokeStyle = outlineCss;
      ctx.lineWidth = 6.5;
      if (hairStyle.includes("slick")) {
        // Glossy slicked-back hair swoop
        ctx.beginPath();
        ctx.moveTo(cx - headRx + 2, cy - 12);
        ctx.quadraticCurveTo(cx - headRx - 6, cy - headRy - 32, cx - 8, cy - headRy - 28);
        ctx.quadraticCurveTo(cx + 46, cy - headRy - 28, cx + headRx - 10, cy - 34);
        ctx.quadraticCurveTo(cx + 22, cy - headRy + 26, cx - 28, cy - headRy + 32);
        ctx.quadraticCurveTo(cx - headRx + 10, cy - 36, cx - headRx + 2, cy - 12);
        ctx.closePath();
        ctx.fill(); ctx.stroke();
        // Glossy shine wave
        ctx.strokeStyle = hairHighlight;
        ctx.lineWidth = 3.5;
        ctx.beginPath();
        ctx.moveTo(cx - 32, cy - headRy + 6);
        ctx.quadraticCurveTo(cx, cy - headRy - 12, cx + 38, cy - headRy - 2);
        ctx.stroke();
      } else if (hairStyle.includes("spiky")) {
        ctx.beginPath();
        ctx.moveTo(cx - headRx + 4, cy - 14);
        ctx.lineTo(cx - headRx - 12, cy - headRy + 12);
        ctx.lineTo(cx - 34, cy - headRy - 28);
        ctx.lineTo(cx, cy - headRy - 8);
        ctx.lineTo(cx + 28, cy - headRy - 30);
        ctx.lineTo(cx + headRx + 10, cy - headRy + 14);
        ctx.lineTo(cx + headRx - 4, cy - 14);
        ctx.quadraticCurveTo(cx + 24, cy - 38, cx, cy - 18);
        ctx.quadraticCurveTo(cx - 32, cy - 38, cx - headRx + 4, cy - 14);
        ctx.fill(); ctx.stroke();
      } else if (hairStyle.includes("curly")) {
        for (let a = -0.2; a <= Math.PI + 0.2; a += 0.45) {
          const px = cx - Math.cos(a) * (headRx * 0.92);
          const py = cy - Math.sin(a) * (headRy * 0.88) - 8;
          ctx.beginPath(); ctx.arc(px, py, 24, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
        }
      } else {
        // Standard anime bangs
        ctx.beginPath();
        ctx.moveTo(cx - headRx + 2, cy - 6);
        ctx.quadraticCurveTo(cx - headRx, cy - headRy - 20, cx, cy - headRy - 16);
        ctx.quadraticCurveTo(cx + headRx, cy - headRy - 20, cx + headRx - 2, cy - 10);
        ctx.quadraticCurveTo(cx + 38, cy - 28, cx + 12, cy - 14);
        ctx.quadraticCurveTo(cx - 12, cy - 36, cx - 36, cy - 14);
        ctx.closePath();
        ctx.fill(); ctx.stroke();
      }

      // Optional Headwear
      if (headwear.includes("cap") || headwear.includes("hat")) {
        ctx.fillStyle = accentCss;
        ctx.beginPath();
        ctx.ellipse(cx, cy - headRy + 8, headRx * 0.92, 34, 0, Math.PI, 0);
        ctx.fill(); ctx.stroke();
        roundedRectPath(ctx, cx - 10, cy - headRy + 2, headRx * 1.15, 16, 8);
        ctx.fill(); ctx.stroke();
      } else if (headwear.includes("halo")) {
        ctx.strokeStyle = "#fde047";
        ctx.lineWidth = 8;
        ctx.beginPath(); ctx.ellipse(cx, cy - headRy - 28, 50, 13, 0, 0, Math.PI * 2); ctx.stroke();
      } else if (headwear.includes("horn")) {
        ctx.fillStyle = accentCss;
        [-1, 1].forEach(side => {
          ctx.beginPath();
          ctx.moveTo(cx + side * 28, cy - headRy + 12);
          ctx.lineTo(cx + side * 52, cy - headRy - 42);
          ctx.lineTo(cx + side * 62, cy - headRy + 18);
          ctx.closePath();
          ctx.fill(); ctx.stroke();
        });
      }
    });

    // 5. Swappable Expression Overlay Textures (laughing / happy / blink / scared / angry / wonder / calm)
    function makeFaceTex(emotionKey) {
      return makePuppetCanvasTex(320, 320, (ctx, w, h) => {
        ctx.clearRect(0, 0, w, h);
        const cx = w * 0.50;
        const cy = h * 0.54;
        const lEyeX = cx - 22;
        const rEyeX = cx + 38;
        const eyeY = cy - 12;

        // Eyebrows
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 7.5;
        if (emotionKey === "angry") {
          ctx.beginPath(); ctx.moveTo(lEyeX - 18, eyeY - 34); ctx.lineTo(lEyeX + 14, eyeY - 22); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(rEyeX - 14, eyeY - 22); ctx.lineTo(rEyeX + 18, eyeY - 34); ctx.stroke();
        } else if (emotionKey === "scared") {
          ctx.beginPath(); ctx.moveTo(lEyeX - 18, eyeY - 24); ctx.lineTo(lEyeX + 14, eyeY - 38); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(rEyeX - 14, eyeY - 38); ctx.lineTo(rEyeX + 18, eyeY - 24); ctx.stroke();
        } else {
          ctx.beginPath(); ctx.moveTo(lEyeX - 18, eyeY - 30); ctx.quadraticCurveTo(lEyeX, eyeY - 40, lEyeX + 16, eyeY - 28); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(rEyeX - 16, eyeY - 28); ctx.quadraticCurveTo(rEyeX, eyeY - 40, rEyeX + 18, eyeY - 30); ctx.stroke();
        }

        // Eyes
        if (emotionKey === "laughing") {
          ctx.lineWidth = 6.5;
          ctx.beginPath(); ctx.arc(lEyeX, eyeY + 4, 15, Math.PI * 1.12, Math.PI * 1.88); ctx.stroke();
          ctx.beginPath(); ctx.arc(rEyeX, eyeY + 4, 15, Math.PI * 1.12, Math.PI * 1.88); ctx.stroke();
        } else if (emotionKey === "blink") {
          ctx.lineWidth = 6;
          ctx.beginPath(); ctx.arc(lEyeX, eyeY + 2, 14, 0.2, Math.PI - 0.2); ctx.stroke();
          ctx.beginPath(); ctx.arc(rEyeX, eyeY + 2, 14, 0.2, Math.PI - 0.2); ctx.stroke();
        } else {
          const rx = 14;
          const ry = emotionKey === "scared" ? 19 : 16;
          [lEyeX, rEyeX].forEach(ex => {
            ctx.fillStyle = "#ffffff";
            ctx.strokeStyle = outlineCss;
            ctx.lineWidth = 5;
            ctx.beginPath(); ctx.ellipse(ex, eyeY, rx, ry, 0, 0, Math.PI * 2); ctx.fill(); ctx.stroke();

            ctx.fillStyle = eyeCss;
            const pr = emotionKey === "scared" ? 5.5 : 10;
            ctx.beginPath(); ctx.arc(ex + 2, eyeY + 1, pr, 0, Math.PI * 2); ctx.fill();

            ctx.fillStyle = "#ffffff";
            ctx.beginPath(); ctx.arc(ex + 5, eyeY - 5, 4.2, 0, Math.PI * 2); ctx.fill();
          });
        }

        // Mouth
        const mx = cx + 8;
        const my = cy + 34;
        ctx.strokeStyle = outlineCss;
        ctx.lineWidth = 5.5;
        if (emotionKey === "laughing" || emotionKey === "happy") {
          const mw = emotionKey === "laughing" ? 38 : 26;
          const mh = emotionKey === "laughing" ? 32 : 18;
          ctx.fillStyle = "#7f1d1d";
          ctx.beginPath();
          ctx.moveTo(mx - mw, my - 6);
          ctx.quadraticCurveTo(mx, my + 2, mx + mw, my - 6);
          ctx.quadraticCurveTo(mx + mw * 0.65, my + mh, mx, my + mh);
          ctx.quadraticCurveTo(mx - mw * 0.65, my + mh, mx - mw, my - 6);
          ctx.closePath();
          ctx.fill();
          ctx.save();
          ctx.clip();
          // Teeth
          ctx.fillStyle = "#ffffff";
          ctx.fillRect(mx - mw, my - 10, mw * 2, 14);
          // Tongue
          ctx.fillStyle = "#fb7185";
          ctx.beginPath(); ctx.ellipse(mx, my + mh - 3, mw * 0.55, mh * 0.42, 0, 0, Math.PI * 2); ctx.fill();
          ctx.restore();
          ctx.stroke();
        } else if (emotionKey === "scared") {
          ctx.fillStyle = "#7f1d1d";
          ctx.beginPath(); ctx.ellipse(mx, my + 8, 16, 18, 0, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
        } else if (emotionKey === "angry") {
          ctx.fillStyle = "#991b1b";
          roundedRectPath(ctx, mx - 24, my, 48, 18, 7);
          ctx.fill(); ctx.stroke();
        } else if (emotionKey === "wonder") {
          ctx.fillStyle = "#7f1d1d";
          ctx.beginPath(); ctx.ellipse(mx, my + 6, 11, 13, 0, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
        } else {
          ctx.beginPath();
          ctx.arc(mx, my - 4, 16, 0.25, Math.PI - 0.25);
          ctx.stroke();
        }

        // Glasses Overlay (rendered on top of eyes so frames remain crisp across blinking/laughing)
        if (glassesStyle !== "none") {
          ctx.strokeStyle = outlineCss;
          ctx.lineWidth = glassesStyle.includes("thick") || glassesStyle.includes("round") ? 7.5 : 4.5;
          if (glassesStyle.includes("square")) {
            roundedRectPath(ctx, lEyeX - 24, eyeY - 18, 48, 36, 8); ctx.stroke();
            roundedRectPath(ctx, rEyeX - 24, eyeY - 18, 48, 36, 8); ctx.stroke();
            ctx.beginPath(); ctx.moveTo(lEyeX + 24, eyeY - 4); ctx.lineTo(rEyeX - 24, eyeY - 4); ctx.stroke();
          } else {
            ctx.beginPath(); ctx.arc(lEyeX, eyeY + 1, 24, 0, Math.PI * 2); ctx.stroke();
            ctx.beginPath(); ctx.arc(rEyeX, eyeY + 1, 24, 0, Math.PI * 2); ctx.stroke();
            // Bridge + Temple
            ctx.beginPath(); ctx.moveTo(lEyeX + 23, eyeY - 4); ctx.quadraticCurveTo(cx + 8, eyeY - 10, rEyeX - 23, eyeY - 4); ctx.stroke();
            ctx.beginPath(); ctx.moveTo(lEyeX - 24, eyeY - 2); ctx.lineTo(lEyeX - 58, eyeY + 8); ctx.stroke();
          }
          // Subtle glass specular glint
          ctx.strokeStyle = "rgba(255,255,255,0.45)";
          ctx.lineWidth = 3;
          ctx.beginPath(); ctx.moveTo(lEyeX - 13, eyeY - 11); ctx.lineTo(lEyeX - 5, eyeY - 17); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(rEyeX - 13, eyeY - 11); ctx.lineTo(rEyeX - 5, eyeY - 17); ctx.stroke();
        }
      });
    }

    const expressionTextures = {
      laughing: makeFaceTex("laughing"),
      happy: makeFaceTex("happy"),
      blink: makeFaceTex("blink"),
      scared: makeFaceTex("scared"),
      angry: makeFaceTex("angry"),
      wonder: makeFaceTex("wonder"),
      calm: makeFaceTex("calm")
    };

    const headGroup = new THREE.Group();
    const headPlaneSize = isChibi ? 0.92 : 0.88;
    headGroup.position.set(0, hipY + actualTorsoH * 0.82 + headPlaneSize * headScale * 0.34, 0.06);
    headGroup.scale.setScalar(headScale);

    const headBaseMesh = makePlane(headBaseTex, headPlaneSize, headPlaneSize, 0.0);
    const defaultEmKey = expressionTextures[dna.defaultEmotion] ? dna.defaultEmotion : "happy";
    const faceMat = track(new THREE.MeshBasicMaterial({
      map: expressionTextures[defaultEmKey],
      transparent: true,
      depthWrite: false,
      side: THREE.DoubleSide
    }));
    const faceMesh = new THREE.Mesh(track(new THREE.PlaneGeometry(headPlaneSize, headPlaneSize)), faceMat);
    faceMesh.position.z = 0.025;

    // Animated blue anime sweat drop
    const sweatTex = makePuppetCanvasTex(96, 96, (ctx, w, h) => {
      ctx.fillStyle = "#38bdf8";
      ctx.strokeStyle = outlineCss;
      ctx.lineWidth = 5;
      ctx.beginPath();
      ctx.moveTo(w * 0.5, 14);
      ctx.quadraticCurveTo(w * 0.82, h * 0.62, w * 0.5, h * 0.84);
      ctx.quadraticCurveTo(w * 0.18, h * 0.62, w * 0.5, 14);
      ctx.closePath();
      ctx.fill(); ctx.stroke();
      ctx.fillStyle = "#e0f2fe";
      ctx.beginPath(); ctx.arc(w * 0.43, h * 0.56, 6, 0, Math.PI * 2); ctx.fill();
    });
    const sweatDrop = makePlane(sweatTex, 0.19, 0.19, 0.04);
    sweatDrop.position.set(-0.26, 0.14, 0.04);
    sweatDrop.visible = false;

    headGroup.add(headBaseMesh, faceMesh, sweatDrop);
    bodyPivot.add(backLeg, backArm, torsoMesh, frontLeg, headGroup, frontArm);

    const headWorld = new THREE.Vector3();
    return {
      root,
      is2DPuppet: true,
      update(t, st) {
        const s = st || {};
        const reqEm = String(s.emotion || dna.defaultEmotion || "happy").toLowerCase();
        const action = String(s.action || dna.defaultAction || "walk").toLowerCase();
        const walkSpd = s.walkSpeed != null ? s.walkSpeed : (action === "run" ? 9.2 : (action === "walk" ? 5.2 : (action === "leap" ? 6.2 : 0)));
        const isBlink = s.blink != null ? s.blink > 0.5 : ((t % 3.6) > 3.45);
        const wind = s.windStrength != null ? s.windStrength : 1.0;

        if (action === "float") {
          bodyPivot.position.y = 0.24 + Math.sin(t * 2.5) * 0.14;
          backLeg.rotation.z = 0.12 + Math.sin(t * 2.0) * 0.08;
          frontLeg.rotation.z = -0.08 - Math.sin(t * 2.0) * 0.08;
          backArm.rotation.z = -0.35 + Math.sin(t * 1.8) * 0.22;
          frontArm.rotation.z = 0.35 - Math.sin(t * 1.8) * 0.22;
        } else if (walkSpd > 0.1) {
          const swing = Math.sin(t * walkSpd) * (action === "run" ? 0.62 : 0.38);
          frontLeg.rotation.z = swing;
          backLeg.rotation.z = -swing;
          frontArm.rotation.z = -swing * 0.85;
          backArm.rotation.z = swing * 0.85 + (reqEm === "laughing" ? 0.55 : 0.0);
          bodyPivot.position.y = action === "leap"
            ? Math.max(0, Math.sin(t * walkSpd)) * 0.36
            : Math.abs(Math.sin(t * walkSpd)) * (action === "run" ? 0.10 : 0.045);
          torsoMesh.rotation.z = Math.sin(t * walkSpd) * 0.04;
        } else {
          bodyPivot.position.y = Math.sin(t * 2.6) * 0.02;
          frontLeg.rotation.z = 0.04;
          backLeg.rotation.z = -0.04;
          frontArm.rotation.z = Math.sin(t * 2.2) * 0.10;
          backArm.rotation.z = 0.48 + Math.sin(t * 3.4) * 0.24;
        }

        headGroup.rotation.z = (s.headPitch || 0) + Math.sin(t * 1.8) * 0.045;
        if (scarfTail) scarfTail.rotation.z = -0.25 + Math.sin(t * 4.5 * wind) * 0.18;
        if (tailGroup) tailGroup.rotation.z = Math.sin(t * 5.2) * 0.28;

        let targetTex = expressionTextures[reqEm] || expressionTextures.happy;
        if (isBlink && reqEm !== "laughing" && reqEm !== "scared") {
          targetTex = expressionTextures.blink;
        }
        if (faceMat.map !== targetTex) {
          faceMat.map = targetTex;
          faceMat.needsUpdate = true;
        }
        sweatDrop.visible = reqEm === "scared";
        if (sweatDrop.visible) sweatDrop.position.y = 0.15 - ((t * 0.6) % 0.08);
      },
      getHeadWorldPosition(outVec) {
        headGroup.getWorldPosition(headWorld);
        if (outVec) outVec.copy(headWorld);
        return headWorld;
      }
    };
  }

  function createCustomSet(dnaInput, opts) {
    const dna = Object.assign({}, dnaInput || {}, opts || {});
    const sky = dna.sky || {};
    const gnd = dna.ground || {};
    const el = dna.elements || {};

    const group = new THREE.Group();
    const updaters = [];

    const zenithCol = parseHexColor(sky.zenithHex, 0x2682c4);
    const horizonCol = parseHexColor(sky.horizonHex, 0x9ad6ec);
    const sunCol = parseHexColor(sky.sunHex, 0xfff5d6);
    const baseHex = parseHexColor(gnd.baseHex, 0x4f8333);
    const midHex = parseHexColor(gnd.secondaryHex, 0x6ea246);
    const pathHex = parseHexColor(gnd.pathHex, 0x9ca3af);
    const pathType = String(gnd.pathType || "stone").toLowerCase();

    const groundTex = createGouacheTerrainTex({
      topColor: colorIntToCss(baseHex),
      midColor: colorIntToCss(midHex),
      rockColor: colorIntToCss(pathHex)
    });
    const ground = new THREE.Mesh(
      track(new THREE.PlaneGeometry(42, 34)),
      createGhibliMaterial({ map: groundTex, roughness: 0.9 })
    );
    ground.rotation.x = -Math.PI / 2;
    group.add(ground);

    if (pathType === "asphalt") {
      const road = new THREE.Mesh(track(new THREE.BoxGeometry(34, 0.14, 5.4)), createGhibliMaterial({ color: pathHex }));
      road.position.y = -0.05;
      group.add(road);
      const dashMat = track(new THREE.MeshBasicMaterial({ color: 0xfef08a }));
      for (let i = -5; i <= 5; i++) {
        const dash = new THREE.Mesh(track(new THREE.BoxGeometry(1.1, 0.02, 0.16)), dashMat);
        dash.position.set(i * 2.5, 0.03, 0);
        group.add(dash);
      }
    } else if (pathType !== "none") {
      const stMat = createGhibliMaterial({ color: pathHex });
      for (let i = -8; i <= 8; i++) {
        const st = new THREE.Mesh(track(new THREE.CylinderGeometry(0.45, 0.55, 0.08, 7)), stMat);
        st.position.set(i * 1.15, 0.03, Math.sin(i * 0.45) * 0.45);
        group.add(st);
      }
    }

    const treeCount = clamp(Number(el.treeCount != null ? el.treeCount : 6), 0, 14);
    const treeHex = parseHexColor(el.treeHex, 0x3f8f3d);
    for (let i = 0; i < treeCount; i++) {
      const trunk = new THREE.Mesh(track(new THREE.CylinderGeometry(0.16, 0.24, 1.4, 8)), createGhibliMaterial({ color: 0x6b4423 }));
      const leafMat = createGhibliMaterial({ color: treeHex });
      const c1 = new THREE.Mesh(track(new THREE.SphereGeometry(0.85, 10, 8)), leafMat); c1.position.y = 1.65;
      const c2 = new THREE.Mesh(track(new THREE.SphereGeometry(0.62, 8, 8)), leafMat); c2.position.set(-0.45, 1.35, 0.12);
      const tGrp = new THREE.Group();
      trunk.position.y = 0.7;
      tGrp.add(trunk, c1, c2);
      const tx = -12 + (i / Math.max(1, treeCount - 1)) * 24;
      const tz = -3.8 - (i % 3) * 1.8;
      tGrp.position.set(tx, 0, tz);
      tGrp.scale.setScalar(0.85 + (i % 3) * 0.2);
      group.add(tGrp);
    }

    const bldgCount = clamp(Number(el.buildingCount != null ? el.buildingCount : 0), 0, 10);
    const bldgHex = parseHexColor(el.buildingHex, 0x475569);
    for (let i = 0; i < bldgCount; i++) {
      const bh = 2.8 + (i % 3) * 1.35;
      const b = new THREE.Mesh(track(new THREE.BoxGeometry(2.6, bh, 2.4)), createGhibliMaterial({ color: bldgHex }));
      const bx = -11 + (i / Math.max(1, bldgCount - 1)) * 22;
      b.position.set(bx, bh / 2, -7.2);
      addInkOutline(b, 0.015, 0x141622);
      group.add(b);
      if (sky.isNight) {
        const wm = track(new THREE.MeshBasicMaterial({ color: 0xfde68a }));
        const w = new THREE.Mesh(track(new THREE.BoxGeometry(0.9, 0.6, 0.06)), wm);
        w.position.set(bx, bh * 0.55, -5.97);
        group.add(w);
      }
    }

    const lampCount = clamp(Number(el.lampCount != null ? el.lampCount : 0), 0, 8);
    for (let i = 0; i < lampCount; i++) {
      const lamp = ToonAssets.createStaticProp("street_lamp");
      lamp.group.position.set(-8 + i * (16 / Math.max(1, lampCount - 1)), 0, -2.5);
      group.add(lamp.group);
    }

    if (el.waterPond) {
      const sea = createWaterSurface({ size: 800, baseColor: parseHexColor(el.waterHex, 0x2277b3) });
      sea.mesh.position.set(0, -0.45, -220);
      group.add(sea.mesh);
      updaters.push((t, w) => sea.update(t, (w || 1) * 0.25));
    }

    if (el.mountainBg) {
      const mHex = parseHexColor(el.mountainHex, 0x334155);
      for (let m = -2; m <= 2; m++) {
        const mt = new THREE.Mesh(track(new THREE.ConeGeometry(4.5 + Math.abs(m), 5.5 + (m % 2) * 1.4, 7)), createGhibliMaterial({ color: mHex }));
        mt.position.set(m * 6.5, 2.4, -14.5);
        group.add(mt);
      }
    }

    return {
      group,
      skyConfig: { zenithColor: zenithCol, horizonColor: horizonCol, sunColor: sunCol, isNight: !!sky.isNight },
      update(t, wind) {
        for (let i = 0; i < updaters.length; i++) updaters[i](t, wind || 1.0);
      }
    };
  }

  const ToonAssets = {
    registerCustomAssets(catalog) {
      customCatalog.clear();
      const arr = typeof catalog === "string" ? JSON.parse(catalog) : (Array.isArray(catalog) ? catalog : []);
      for (let i = 0; i < arr.length; i++) {
        const entry = arr[i];
        if (!entry || !entry.id || !entry.spec) continue;
        customCatalog.set(String(entry.id).toLowerCase(), entry);
        if (entry.name) {
          customCatalog.set(String(entry.name).toLowerCase(), entry);
        }
      }
    },

    hasCustomAsset(id) {
      return customCatalog.has(String(id || "").toLowerCase());
    },

    createCustomCharacter,
    createCustomSet,

    createCharacter(id, opts) {
      const key = String(id || "wolf_cub").toLowerCase();
      const custom = customCatalog.get(key);
      if (custom && custom.category === "CHARACTER") {
        return createCustomCharacter(custom.spec, opts);
      }
      if (key.includes("hero") || key.includes("boy")) {
        return createGhibliCharacter(opts);
      }
      if (key.includes("spirit") || key.includes("girl")) {
        return createGhibliCharacter(Object.assign({
          hairColor: 0x3b2f63,
          shirtColor: 0x22d3ee,
          scarfColor: 0xec4899,
          shortsColor: 0x312e81
        }, opts || {}));
      }
      return createWolfCubCharacter(opts);
    },

    createSet(id, opts) {
      const key = String(id || "forest_path").toLowerCase();
      const custom = customCatalog.get(key);
      if (custom && custom.category === "BACKGROUND") {
        return createCustomSet(custom.spec, opts);
      }
      const group = new THREE.Group();
      const updaters = [];

      if (key.includes("city")) {
        // City Street Set (Asphalt Road, Sidewalks, Buildings, Street Lamps)
        const road = new THREE.Mesh(
          track(new THREE.BoxGeometry(28, 0.2, 6.2)),
          createGhibliMaterial({ color: 0x2a2d3a, roughness: 0.9 })
        );
        road.position.y = -0.1;
        group.add(road);

        const sidewalk = new THREE.Mesh(
          track(new THREE.BoxGeometry(28, 0.28, 3.2)),
          createGhibliMaterial({ color: 0x7c8599 })
        );
        sidewalk.position.set(0, -0.06, -4.2);
        group.add(sidewalk);

        // Road center dashes
        const dashMat = track(new THREE.MeshBasicMaterial({ color: 0xfef08a }));
        for (let i = -5; i <= 5; i++) {
          const dash = new THREE.Mesh(track(new THREE.BoxGeometry(1.1, 0.02, 0.18)), dashMat);
          dash.position.set(i * 2.4, 0.01, 0);
          group.add(dash);
        }

        // Stylized Cozy Buildings
        const bColors = [0x475569, 0x64748b, 0x3b4252, 0x5b4b73, 0x3d5a6c];
        for (let i = -3; i <= 3; i++) {
          const bh = 3.2 + (Math.abs(i * 7) % 3) * 1.4;
          const bldg = new THREE.Mesh(
            track(new THREE.BoxGeometry(2.9, bh, 2.6)),
            createGhibliMaterial({ color: bColors[Math.abs(i) % bColors.length] })
          );
          bldg.position.set(i * 3.4, bh / 2, -6.8);
          addInkOutline(bldg, 0.015, 0x141622);
          group.add(bldg);

          const winMat = track(new THREE.MeshBasicMaterial({ color: 0xfde68a }));
          for (let wy = 0.8; wy < bh - 0.6; wy += 0.9) {
            for (let wx = -0.7; wx <= 0.7; wx += 0.7) {
              const win = new THREE.Mesh(track(new THREE.BoxGeometry(0.38, 0.45, 0.05)), winMat);
              win.position.set(i * 3.4 + wx, wy, -5.48);
              group.add(win);
            }
          }
        }
      } else if (key.includes("hill") || key.includes("sea")) {
        const sea = createWaterSurface({ size: 800 });
        sea.mesh.position.set(0, -0.6, -240);
        group.add(sea.mesh);
        updaters.push((t, w) => sea.update(t, w * 0.25));

        const hillTex = createGouacheTerrainTex({ topColor: "#6ca33c", midColor: "#8cb64e", rockColor: "#a8946c" });
        const hill = new THREE.Mesh(createOrganicMound(9.5, 3.0, 8.5), createGhibliMaterial({ map: hillTex }));
        hill.position.set(0, -2.6, 0);
        group.add(hill);

        const meadow = createLushMeadow({ count: 900, radiusX: 7, radiusZ: 6, baseY: 0.25 });
        group.add(meadow.grass, meadow.flowers);
        updaters.push((t, w) => meadow.update(t, w));
      } else {
        // Forest Path or Twilight Clearing
        const isTwilight = key.includes("twilight") || key.includes("alt");
        const groundTex = createGouacheTerrainTex({
          topColor: isTwilight ? "#1e3a4c" : "#568a36",
          midColor: isTwilight ? "#172540" : "#6ea246",
          rockColor: isTwilight ? "#283554" : "#8a8268"
        });
        const ground = new THREE.Mesh(
          track(new THREE.PlaneGeometry(36, 28)),
          createGhibliMaterial({ map: groundTex })
        );
        ground.rotation.x = -Math.PI / 2;
        group.add(ground);

        // Winding stone path
        const stoneMat = createGhibliMaterial({ color: isTwilight ? 0x475569 : 0x9ca3af });
        for (let i = -7; i <= 7; i++) {
          const stone = new THREE.Mesh(track(new THREE.CylinderGeometry(0.45, 0.52, 0.08, 7)), stoneMat);
          stone.position.set(i * 1.15, 0.03, Math.sin(i * 0.5) * 0.35);
          group.add(stone);
        }

        // Background Trees
        for (let i = -4; i <= 4; i++) {
          const tree = ToonAssets.createStaticProp("oak_tree", { twilight: isTwilight });
          tree.group.position.set(i * 2.8 + (i % 2) * 0.6, 0, -3.2 - (Math.abs(i) % 3) * 1.2);
          tree.group.scale.setScalar(0.85 + (Math.abs(i) % 3) * 0.22);
          group.add(tree.group);
        }
      }

      return {
        group,
        update(t, wind) {
          for (let i = 0; i < updaters.length; i++) updaters[i](t, wind || 1.0);
        }
      };
    },

    createMovingProp(id, opts) {
      const o = Object.assign({}, opts || {});
      const key = String(id || "scooter").toLowerCase();
      const custom = customCatalog.get(key);
      if (custom && custom.spec) {
        if (custom.spec.color) o.color = parseHexColor(custom.spec.color, 0x22d3ee);
      }
      const shapeKind = custom && custom.spec && custom.spec.kind ? String(custom.spec.kind).toLowerCase() : key;
      const group = new THREE.Group();

      if (shapeKind.includes("car") || shapeKind.includes("mobil")) {
        const bodyColor = o.color || 0xef4444;
        const chassis = new THREE.Mesh(track(new THREE.BoxGeometry(1.9, 0.52, 0.98)), createGhibliMaterial({ color: bodyColor }));
        chassis.position.y = 0.44;
        addInkOutline(chassis, 0.018, 0x11131b);

        const cabin = new THREE.Mesh(track(new THREE.BoxGeometry(1.05, 0.42, 0.86)), createGhibliMaterial({ color: 0xbae6fd }));
        cabin.position.set(-0.08, 0.86, 0);
        addInkOutline(cabin, 0.018, 0x11131b);

        const wheelGeo = track(new THREE.CylinderGeometry(0.22, 0.22, 0.16, 12));
        wheelGeo.rotateX(Math.PI / 2);
        const tireMat = createGhibliMaterial({ color: 0x1e293b });
        const wheels = [
          [-0.58, 0.22, 0.50], [0.58, 0.22, 0.50],
          [-0.58, 0.22, -0.50], [0.58, 0.22, -0.50]
        ].map(([wx, wy, wz]) => {
          const w = new THREE.Mesh(wheelGeo, tireMat);
          w.position.set(wx, wy, wz);
          group.add(w);
          return w;
        });

        const lampMat = track(new THREE.MeshBasicMaterial({ color: 0xfef08a }));
        const hlL = new THREE.Mesh(track(new THREE.SphereGeometry(0.08, 8, 8)), lampMat);
        hlL.position.set(0.95, 0.46, 0.30);
        const hlR = new THREE.Mesh(track(new THREE.SphereGeometry(0.08, 8, 8)), lampMat);
        hlR.position.set(0.95, 0.46, -0.30);

        group.add(chassis, cabin, hlL, hlR);
        return {
          group,
          update(t, speed) {
            const spd = speed != null ? speed : 6.0;
            wheels.forEach(w => { w.rotation.z = -t * spd; });
            chassis.position.y = 0.44 + Math.sin(t * 14) * 0.012;
            cabin.position.y = 0.86 + Math.sin(t * 14) * 0.012;
          }
        };
      }

      if (shapeKind.includes("boulder") || shapeKind.includes("bola")) {
        const rock = new THREE.Mesh(
          track(new THREE.DodecahedronGeometry(0.95, 1)),
          createGhibliMaterial({ color: o.color || 0x7c4a2d, roughness: 0.95 })
        );
        rock.position.y = 0.95;
        addInkOutline(rock, 0.02, 0x29180f);
        group.add(rock);
        return {
          group,
          update(t, speed) {
            rock.rotation.z = -t * (speed != null ? speed : 4.2);
            rock.position.y = 0.95 + Math.abs(Math.sin(t * 7.5)) * 0.08;
          }
        };
      }

      if (shapeKind.includes("drone") || shapeKind.includes("lantern")) {
        const core = new THREE.Mesh(
          track(new THREE.SphereGeometry(0.22, 12, 10)),
          track(new THREE.MeshBasicMaterial({ color: o.color || 0x22d3ee }))
        );
        const ring = new THREE.Mesh(
          track(new THREE.TorusGeometry(0.32, 0.03, 8, 16)),
          createGhibliMaterial({ color: 0x334155 })
        );
        ring.rotation.x = Math.PI / 2;
        group.add(core, ring);
        return {
          group,
          update(t) {
            core.position.y = 1.4 + Math.sin(t * 3.0) * 0.18;
            ring.position.y = core.position.y;
            ring.rotation.z = t * 4.5;
          }
        };
      }

      // Default: Retro Scooter / Motor
      const frame = new THREE.Mesh(
        track(new THREE.BoxGeometry(1.15, 0.34, 0.38)),
        createGhibliMaterial({ color: o.color || 0x22d3ee })
      );
      frame.position.set(0, 0.38, 0);
      addInkOutline(frame, 0.02, 0x0f172a);
      const stem = new THREE.Mesh(track(new THREE.CylinderGeometry(0.05, 0.07, 0.65, 8)), createGhibliMaterial({ color: 0xe2e8f0 }));
      stem.position.set(0.42, 0.72, 0);
      stem.rotation.z = 0.22;
      const seat = new THREE.Mesh(track(new THREE.BoxGeometry(0.46, 0.12, 0.32)), createGhibliMaterial({ color: 0x451a03 }));
      seat.position.set(-0.22, 0.58, 0);
      const lamp = new THREE.Mesh(track(new THREE.SphereGeometry(0.09, 8, 8)), track(new THREE.MeshBasicMaterial({ color: 0xfef08a })));
      lamp.position.set(0.50, 0.88, 0);

      const wGeo = track(new THREE.CylinderGeometry(0.22, 0.22, 0.14, 12));
      wGeo.rotateX(Math.PI / 2);
      const wMat = createGhibliMaterial({ color: 0x0f172a });
      const wF = new THREE.Mesh(wGeo, wMat); wF.position.set(0.46, 0.22, 0);
      const wB = new THREE.Mesh(wGeo, wMat); wB.position.set(-0.46, 0.22, 0);

      group.add(frame, stem, seat, lamp, wF, wB);
      return {
        group,
        update(t, speed) {
          const spd = speed != null ? speed : 7.5;
          wF.rotation.z = -t * spd;
          wB.rotation.z = -t * spd;
          frame.position.y = 0.38 + Math.sin(t * 16) * 0.015;
        }
      };
    },

    createStaticProp(id, opts) {
      const o = Object.assign({}, opts || {});
      const key = String(id || "oak_tree").toLowerCase();
      const custom = customCatalog.get(key);
      if (custom && custom.spec && custom.spec.color) {
        o.color = parseHexColor(custom.spec.color, 0x3f8f3d);
      }
      const shapeKind = custom && custom.spec && custom.spec.kind ? String(custom.spec.kind).toLowerCase() : key;
      const group = new THREE.Group();

      if (shapeKind.includes("lamp")) {
        const post = new THREE.Mesh(track(new THREE.CylinderGeometry(0.05, 0.07, 2.4, 8)), createGhibliMaterial({ color: 0x334155 }));
        post.position.y = 1.2;
        const bulb = new THREE.Mesh(track(new THREE.SphereGeometry(0.16, 10, 8)), track(new THREE.MeshBasicMaterial({ color: o.color || 0xfef08a })));
        bulb.position.y = 2.45;
        group.add(post, bulb);
      } else if (shapeKind.includes("bench")) {
        const seat = new THREE.Mesh(track(new THREE.BoxGeometry(1.4, 0.1, 0.48)), createGhibliMaterial({ color: o.color || 0x92400e }));
        seat.position.y = 0.42;
        const back = new THREE.Mesh(track(new THREE.BoxGeometry(1.4, 0.45, 0.08)), createGhibliMaterial({ color: 0x78350f }));
        back.position.set(0, 0.72, -0.20);
        group.add(seat, back);
      } else if (shapeKind.includes("sign")) {
        const pole = new THREE.Mesh(track(new THREE.CylinderGeometry(0.04, 0.04, 1.5, 6)), createGhibliMaterial({ color: 0x78350f }));
        pole.position.y = 0.75;
        const board = new THREE.Mesh(track(new THREE.BoxGeometry(0.75, 0.32, 0.06)), createGhibliMaterial({ color: o.color || 0xd97706 }));
        board.position.set(0, 1.25, 0);
        group.add(pole, board);
      } else if (shapeKind.includes("rock")) {
        const r1 = new THREE.Mesh(track(new THREE.DodecahedronGeometry(0.45, 0)), createGhibliMaterial({ color: o.color || 0x64748b }));
        r1.position.set(0, 0.25, 0);
        const r2 = new THREE.Mesh(track(new THREE.DodecahedronGeometry(0.28, 0)), createGhibliMaterial({ color: 0x475569 }));
        r2.position.set(0.36, 0.16, 0.14);
        group.add(r1, r2);
      } else {
        // Lush Oak Tree
        const trunk = new THREE.Mesh(track(new THREE.CylinderGeometry(0.16, 0.24, 1.4, 8)), createGhibliMaterial({ color: 0x6b4423 }));
        trunk.position.y = 0.7;
        const leafColor = o.color || (o.twilight ? 0x1e40af : 0x3f8f3d);
        const leafMat = createGhibliMaterial({ color: leafColor });
        const c1 = new THREE.Mesh(track(new THREE.SphereGeometry(0.85, 12, 10)), leafMat);
        c1.position.set(0, 1.85, 0);
        const c2 = new THREE.Mesh(track(new THREE.SphereGeometry(0.62, 10, 8)), leafMat);
        c2.position.set(-0.48, 1.55, 0.15);
        const c3 = new THREE.Mesh(track(new THREE.SphereGeometry(0.58, 10, 8)), leafMat);
        c3.position.set(0.46, 1.60, -0.1);
        group.add(trunk, c1, c2, c3);
      }

      return { group };
    }
  };

  const GhibliEngine = {
    math: { sm, smoother, mix, clamp },
    cleanup() {
      trackedDisposables.forEach(item => {
        try { if (item && typeof item.dispose === "function") item.dispose(); } catch (e) {}
      });
      trackedDisposables.clear();
    },
    addInkOutline,
    createGhibliMaterial,
    createGhibliComposer,
    createSkyDome,
    createGhibliCloud,
    createWaterSurface,
    createGouacheTerrainTex,
    createOrganicMound,
    createLushMeadow,
    createAtmosphereParticles,
    createCameraRig,
    createGhibliCharacter,
    createWolfCubCharacter,
    createCustomCharacter,
    createCustomSet
  };

  global.GhibliEngine = GhibliEngine;
  global.AnimeEngine = GhibliEngine;
  global.ToonAssets = ToonAssets;
})(window);
