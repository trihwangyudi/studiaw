// ===== Adegan Sinematik: Bukit Angin di Tepi Laut (GhibliEngine 2.5D) =====
const DUR = typeof DURATION !== "undefined" ? DURATION : 24;
const { sm, smoother, mix, clamp } = GhibliEngine.math;

const scene = new THREE.Scene();
const cam = new THREE.PerspectiveCamera(36, W / H, 0.08, 3200);

// 1. Komposer Post-Processing dengan Bokeh Depth-of-Field & Film Halation
const composer = GhibliEngine.createGhibliComposer(renderer, scene, cam, W, H, {
  ssaa: typeof SSAA !== "undefined" ? SSAA : 1.35,
  maxBlur: 13,
  bloomStrength: 0.45,
  vignette: 0.24
});

// 2. Pencahayaan Matahari Hangat & Pantulan Langit Sejuk (Color Script Ghibli)
const hemi = new THREE.HemisphereLight(0xd4f2ff, 0x568248, 0.72);
scene.add(hemi);

const sun = new THREE.DirectionalLight(0xfff3d1, 1.55);
sun.position.set(-18, 26, -22);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.camera.left = -12; sun.shadow.camera.right = 12;
sun.shadow.camera.top = 12; sun.shadow.camera.bottom = -12;
sun.shadow.bias = -0.0004;
scene.add(sun);

// 3. Kubah Langit Cat Air & Awan Cumulus Pipih Bawah
const sky = GhibliEngine.createSkyDome(scene, {
  zenithColor: 0x2682c4,
  horizonColor: 0x9ad6ec,
  sunColor: 0xfff5d6,
  sunDir: sun.position.clone().normalize()
});

const clouds = [];
for (let k = 0; k < 14; k++) {
  const c = GhibliEngine.createGhibliCloud(k * 17 + 5, { width: 220 + (k % 4) * 75 });
  const ang = -1.8 + (k / 14) * 3.6;
  const dist = 520 + (k % 3) * 180;
  c.position.set(Math.sin(ang) * dist, 48 + (k % 4) * 24, -Math.cos(ang) * dist);
  c.userData = { ang, dist, spd: 0.00045 + (k % 3) * 0.00015 };
  scene.add(c);
  clouds.push(c);
}

// 4. Lautan Biru Jernih dengan Batu Dasar Air & Riak Gelombang Horizontal
const sea = GhibliEngine.createWaterSurface({
  size: 1400,
  shallowColor: 0x3f96aa,
  midColor: 0x2d789c,
  deepColor: 0x225f88,
  showPebbles: true
});
sea.mesh.position.set(0, -0.35, -680);
scene.add(sea.mesh);

// 5. Bukit Padang Rumput & Tebing Berlumut Organik (Lukisan Gouache)
const hillTex = GhibliEngine.createGouacheTerrainTex({
  topColor: "#6ca33c",
  midColor: "#8cb64e",
  rockColor: "#a8946c"
});
const hillGeo = GhibliEngine.createOrganicMound(9.5, 3.2, 8.5, 2.1);
const hillMesh = new THREE.Mesh(
  hillGeo,
  GhibliEngine.createGhibliMaterial({ map: hillTex, rimStrength: 0.28, rimColor: 0xfff2b8 })
);
hillMesh.position.set(0.4, -2.55, 1.2);
hillMesh.receiveShadow = true;
GhibliEngine.addInkOutline(hillMesh, 0.012, 0x2e3522);
scene.add(hillMesh);

// Padang Rumput & Bunga Liar Bergoyang Ditiup Angin (GPU Instanced)
const meadow = GhibliEngine.createLushMeadow({
  count: 6500,
  radiusX: 7.5,
  radiusZ: 6.5,
  centerX: 0.4,
  centerZ: 1.0,
  baseY: 0.56,
  heightFn: (x, z) => {
    const dx = (x - 0.4) / 9.5, dz = (z - 1.2) / 8.5;
    const r2 = dx * dx + dz * dz;
    return r2 < 0.95 ? -2.55 + Math.sqrt(Math.max(0, 1 - r2)) * 3.2 - 0.04 : -10;
  }
});
scene.add(meadow.grass, meadow.flowers);

// 6. Karakter Organik 2.5D/3D Berdiri Menatap Lautan
const hero = GhibliEngine.createGhibliCharacter({
  hairColor: 0x2a211d,
  undercutColor: 0x8e959c,
  shirtColor: 0xf5c224,
  scarfColor: 0xe6563e,
  shortsColor: 0x354860,
  skinColor: 0xf6c59a,
  eyeColor: 0x261a14
});
hero.root.position.set(0.15, 0.62, 0.65);
hero.root.rotation.y = -2.45;
scene.add(hero.root);

// 7. Partikel Cahaya Emas & Angin Sepoi-Sepoi
const atmosphere = GhibliEngine.createAtmosphereParticles({
  count: 180,
  area: [10, 4, 10],
  center: [0, 1.5, 0.5],
  color: 0xfff2be
});
scene.add(atmosphere.points);

// 8. Rig Kamera Sinematik Multi-Shot + Orbit 360 Derajat
const camRig = GhibliEngine.createCameraRig([
  {
    start: 0, end: 8, fov: [38, 35], aperture: 1.4,
    eval: (e, pos, look) => {
      const ang = mix(0.65, 1.15, e);
      const rad = mix(3.6, 2.35, e);
      pos.set(0.15 + Math.sin(ang) * rad, mix(1.85, 1.55, e), 0.65 + Math.cos(ang) * rad);
      look.set(0.05, 1.42, 0.45);
    }
  },
  {
    start: 8, end: 17, fov: [35, 32], aperture: 2.2,
    eval: (e, pos, look) => {
      const ang = mix(1.15, -1.75, e);
      const rad = mix(2.35, 1.65, e);
      pos.set(0.15 + Math.sin(ang) * rad, mix(1.55, 1.58, e), 0.65 + Math.cos(ang) * rad);
      look.set(0.15, 1.48, 0.65);
    }
  },
  {
    start: 17, end: 24, fov: [32, 36], aperture: 1.8,
    eval: (e, pos, look) => {
      const ang = mix(-1.75, -2.65, e);
      const rad = mix(1.65, 2.60, e);
      pos.set(0.15 + Math.sin(ang) * rad, mix(1.58, 1.72, e), 0.65 + Math.cos(ang) * rad);
      look.set(0.10, 1.45, 0.50);
    }
  }
], { blendDuration: 1.5 });

const focusTarget = new THREE.Vector3();

return (t, i) => {
  t = clamp(t, 0, DUR);
  const fade = Math.max(1 - smoother(0, 1.4, t), smoother(DUR - 1.5, DUR, t));

  const gust = smoother(6.5, 9.5, t) * (1 - smoother(14.5, 18.5, t));
  const windStrength = 0.75 + gust * 1.85 + 0.15 * Math.sin(t * 1.4);

  const warmShift = smoother(12, DUR, t);
  sky.update(t, { warm: warmShift });
  sun.color.setRGB(1.0, mix(0.96, 0.86, warmShift), mix(0.84, 0.64, warmShift));

  clouds.forEach(c => {
    const a = c.userData.ang + t * c.userData.spd;
    c.position.x = Math.sin(a) * c.userData.dist;
    c.position.z = -Math.cos(a) * c.userData.dist;
  });

  sea.update(t, warmShift);
  meadow.update(t, windStrength);
  atmosphere.update(t, windStrength);

  const wonder = smoother(8.0, 11.0, t);
  const blinkCycle = t % 3.4;
  const blink = (blinkCycle > 3.18 && blinkCycle < 3.34)
    ? Math.sin(((blinkCycle - 3.18) / 0.16) * Math.PI) : 0;

  hero.update(t, {
    emotion: wonder > 0.35 ? "wonder" : "calm",
    wonder,
    blink,
    windStrength,
    headYaw: Math.sin(t * 0.55) * 0.14,
    headPitch: -0.05 + wonder * 0.08
  });

  const shotMeta = camRig.update(cam, t, W / H);
  hero.getHeadWorldPosition(focusTarget);

  composer.render(t, {
    focusDistance: Math.max(0.4, cam.position.distanceTo(focusTarget)),
    aperture: shotMeta.aperture,
    warmth: warmShift * 0.45,
    fade
  });
};
