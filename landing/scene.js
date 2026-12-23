// The hot spring at the top of CapyTube's site: a 3D capybara soaking under a sky that follows the
// time of day, and the camera going under water as the page scrolls. Everything is made here from
// simple shapes (three.js, in vendor/); nothing is loaded.
import * as THREE from './vendor/three.module.min.js'

const lerp = (a, b, k) => a + (b - a) * k
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x))
const smooth = (a, b, x) => { const k = clamp((x - a) / (b - a)); return k * k * (3 - 2 * k) }

/* The colours of the day, from dawn (0) to midnight (1). */
const DAY = [
  { at: 0, top: '#9ccfd0', mid: '#f7dcc4', low: '#ffc9a3', sun: '#fff0cf', hills: ['#d7b3a0', '#a99a86', '#62786b'], shallow: '#7dbfb4', deep: '#1f5a5c', key: '#ffe2c4', light: 2.3, fill: 1.5 },
  { at: 0.3, top: '#6fc3cf', mid: '#bfe6df', low: '#fdf0d2', sun: '#fffbe6', hills: ['#a9cfc0', '#79ad98', '#3f7c6b'], shallow: '#6fcabc', deep: '#1d6a6c', key: '#fff6e2', light: 2.7, fill: 1.9 },
  { at: 0.66, top: '#f7b98a', mid: '#ffd3a0', low: '#ffe9c4', sun: '#ff7f45', hills: ['#f0a878', '#b9695a', '#4f4a55'], shallow: '#6f8fc0', deep: '#1d3f63', key: '#ffe0b8', light: 2.5, fill: 1.5 },
  { at: 0.77, top: '#5d5478', mid: '#d9705f', low: '#ffb27a', sun: '#ff6a3a', hills: ['#a8536a', '#6d3a55', '#3a2a40'], shallow: '#455f88', deep: '#122a45', key: '#ffb98a', light: 1.9, fill: 1.1 },
  { at: 0.86, top: '#0a1a26', mid: '#123240', low: '#25565c', sun: '#fff2cc', hills: ['#1b434b', '#12313a', '#0b2129'], shallow: '#2c6a6c', deep: '#071a20', key: '#cfe6ee', light: 1.35, fill: 0.75 },
  { at: 1, top: '#050e17', mid: '#0b2230', low: '#17404a', sun: '#fdf0cf', hills: ['#13333c', '#0d262f', '#081a21'], shallow: '#1f5358', deep: '#04141a', key: '#bcd8e6', light: 1.15, fill: 0.62 },
].map((d) => ({ ...d, c: Object.fromEntries(['top', 'mid', 'low', 'sun', 'shallow', 'deep', 'key'].map((k) => [k, new THREE.Color(d[k])])), h: d.hills.map((x) => new THREE.Color(x)) }))

/* A sphere pushed toward a box: the shape everything soft is made of. */
function soft(w, h, d, e = 0.74, seg = 56) {
  const g = new THREE.SphereGeometry(1, seg, Math.round(seg * 0.7))
  const p = g.attributes.position, n = g.attributes.normal, size = [w, h, d], v = new THREE.Vector3()
  for (let i = 0; i < p.count; i++) {
    const s = [p.getX(i), p.getY(i), p.getZ(i)]
    p.setXYZ(i, ...s.map((x, k) => Math.sign(x) * Math.abs(x) ** e * size[k]))
    v.set(...s.map((x, k) => (Math.sign(x) * Math.abs(x) ** (2 - e)) / size[k])).normalize()
    n.setXYZ(i, v.x, v.y, v.z)
  }
  return g
}

const glow = (inner, outer, falloff = false) => {
  const c = document.createElement('canvas'); c.width = c.height = 128
  const x = c.getContext('2d'), g = x.createRadialGradient(64, 64, 0, 64, 64, 64)
  g.addColorStop(0, inner); g.addColorStop(1, outer)
  if (falloff) for (const k of [0.2, 0.4, 0.6, 0.8]) g.addColorStop(k, inner.replace(/[\d.]+\)$/, `${(parseFloat(inner.match(/([\d.]+)\)$/)[1]) * (1 - k) ** 2.4).toFixed(4)})`))
  x.fillStyle = g; x.fillRect(0, 0, 128, 128)
  return new THREE.CanvasTexture(c)
}

/* Short plush: the same shape drawn again and again a little further out, each time with fewer hairs. */
const SHELLS = 14
function plush(geometry, color, length = 0.045) {
  const m = new THREE.MeshStandardMaterial({ color, roughness: 0.95 })
  m.onBeforeCompile = (s) => {
    s.uniforms.uLen = { value: length }
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uLen; varying float vK; varying vec3 vP;')
      .replace('#include <begin_vertex>', `vK = float(gl_InstanceID) / ${SHELLS}.; vP = position;\nvec3 transformed = position + normal * vK * uLen + vec3(0., -vK * vK * uLen * .55, 0.);`)
    s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>
      varying float vK; varying vec3 vP;
      float hash(vec3 p) { p = fract(p * .3183099 + .1); p *= 17.; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }`)
      .replace('#include <color_fragment>', `#include <color_fragment>
      vec3 cell = vP * 74.; float hair = hash(floor(cell)); float far = length(fract(cell) - .5);
      if (vK > 0. && (hair < vK * .92 || far > .78 - vK * .5)) discard;
      diffuseColor.rgb *= mix(.72, 1.1, vK) * mix(.94, 1.05, hair);`)
  }
  const mesh = new THREE.InstancedMesh(geometry, m, SHELLS)
  const one = new THREE.Matrix4(); for (let i = 0; i < SHELLS; i++) mesh.setMatrixAt(i, one)
  mesh.frustumCulled = false
  mesh.receiveShadow = true
  // One plain copy throws the shadow.
  const shade = new THREE.Mesh(geometry, new THREE.MeshBasicMaterial({ colorWrite: false, depthWrite: false })); shade.castShadow = true
  mesh.add(shade)
  return mesh
}

function capybara() {
  const all = new THREE.Group(), head = new THREE.Group()
  const FUR = '#e8a063', PALE = '#ffd9ac', DARK = '#54301f'
  const dark = new THREE.MeshStandardMaterial({ color: DARK, roughness: 0.4 })
  const add = (to, mesh, x = 0, y = 0, z = 0) => { mesh.position.set(x, y, z); to.add(mesh); return mesh }
  const solid = (g, m) => { const s = new THREE.Mesh(g, m); s.castShadow = s.receiveShadow = true; return s }

  add(all, plush(soft(0.98, 0.78, 1.3, 0.86), FUR, 0.06), 0, -0.32, -0.95)
  add(all, plush(soft(0.66, 0.62, 0.62, 0.9), FUR, 0.05), 0, 0.1, -0.1)
  // The head and its long blunt muzzle, higher than the water.
  add(head, plush(soft(0.62, 0.53, 0.62, 0.76), FUR), 0, 0, 0)
  add(head, plush(soft(0.45, 0.33, 0.5, 0.76), PALE, 0.035), 0, -0.17, 0.44)
  for (const s of [-1, 1]) {
    const ear = add(head, plush(soft(0.15, 0.17, 0.09, 0.95, 28), '#d68745', 0.03), s * 0.43, 0.54, -0.12); ear.rotation.z = -s * 0.35; ear.name = 'ear'
    // Eyes: a content line, or open when something happens.
    const shut = add(head, solid(new THREE.TorusGeometry(0.092, 0.024, 10, 24, Math.PI), dark), s * 0.35, 0.27, 0.645); shut.rotation.set(-0.3, s * 0.3, Math.PI); shut.name = 'shut'
    const open = add(head, solid(new THREE.SphereGeometry(0.078, 24, 18), new THREE.MeshStandardMaterial({ color: '#2a1710', roughness: 0.12 })), s * 0.35, 0.24, 0.585); open.name = 'open'
    const shine = add(open, new THREE.Mesh(new THREE.SphereGeometry(0.022, 10, 8), new THREE.MeshBasicMaterial({ color: '#fff' })), s * 0.012 - 0.02, 0.035, 0.062); shine.castShadow = false
    const blush = add(head, new THREE.Sprite(new THREE.SpriteMaterial({ map: glow('rgba(255,110,80,.55)', 'rgba(255,110,80,0)'), depthWrite: false })), s * 0.49, 0.04, 0.72); blush.scale.set(0.3, 0.2, 1)
    // Headphones.
    const cup = add(head, solid(soft(0.1, 0.24, 0.24, 0.7, 36), new THREE.MeshStandardMaterial({ color: '#fff6ea', roughness: 0.35 })), s * 0.72, 0.03, -0.16)
    add(cup, solid(soft(0.05, 0.15, 0.15, 0.8, 28), new THREE.MeshStandardMaterial({ color: '#ef8133', roughness: 0.45 })), s * 0.075)
    // Feet, paddling under water.
    for (const z of [-0.25, -1.75]) { const leg = add(all, plush(soft(0.17, 0.34, 0.2, 0.9, 28), '#d68745', 0.03), s * 0.55, -1.02, z); leg.name = 'leg'; leg.userData.phase = (s > 0 ? 0 : Math.PI) + z }
  }
  const band = add(head, solid(new THREE.TorusGeometry(0.71, 0.05, 16, 60, Math.PI), new THREE.MeshStandardMaterial({ color: '#fff6ea', roughness: 0.35 })), 0, 0.05, -0.2); band.scale.y = 0.96
  // Its nose is a play button, as in the logo.
  const tri = new THREE.Shape(); const r = 0.105
  ;[0, 1, 2].forEach((i) => { const a = (i * 2 * Math.PI) / 3; tri[i ? 'lineTo' : 'moveTo'](Math.cos(a) * r, Math.sin(a) * r) })
  add(head, solid(new THREE.ExtrudeGeometry(tri, { depth: 0.03, bevelSize: 0.035, bevelThickness: 0.03, bevelSegments: 6, curveSegments: 4 }), dark), -0.015, -0.03, 0.935).rotation.x = -0.16
  const mouth = add(head, solid(new THREE.TorusGeometry(0.1, 0.014, 8, 20, Math.PI * 0.8), dark), 0, -0.24, 0.945); mouth.rotation.set(0.1, 0, Math.PI * 1.1)
  // A tangerine for a hat.
  const fruit = tangerine(0.2); fruit.position.set(0, 0.74, 0.12); fruit.name = 'hat'; head.add(fruit)
  head.position.set(0, 0.72, 0.28)
  head.name = 'head'
  all.add(head)
  return all
}

function tangerine(size) {
  const g = new THREE.Group()
  const c = document.createElement('canvas'); c.width = c.height = 128; const x = c.getContext('2d')
  x.fillStyle = '#808080'; x.fillRect(0, 0, 128, 128); for (let i = 0; i < 700; i++) { x.fillStyle = `rgba(0,0,0,${0.15 + (i % 5) / 14})`; x.beginPath(); x.arc((i * 37.7) % 128, (i * 71.3) % 128, 1.3, 0, 7); x.fill() }
  const peel = new THREE.Mesh(soft(size, size * 0.86, size, 1, 40), new THREE.MeshStandardMaterial({ color: '#ff8a2a', roughness: 0.42, bumpMap: new THREE.CanvasTexture(c), bumpScale: 1.2 }))
  const stem = new THREE.Mesh(new THREE.CylinderGeometry(size * 0.07, size * 0.1, size * 0.22, 10), new THREE.MeshStandardMaterial({ color: '#6b4a25' })); stem.position.y = size * 0.9
  const leafShape = new THREE.Shape(); leafShape.moveTo(0, 0); leafShape.quadraticCurveTo(size * 0.45, size * 0.42, size * 1.05, 0); leafShape.quadraticCurveTo(size * 0.45, -size * 0.42, 0, 0)
  const leaf = new THREE.Mesh(new THREE.ExtrudeGeometry(leafShape, { depth: size * 0.03, bevelSize: size * 0.03, bevelThickness: size * 0.03, bevelSegments: 2 }), new THREE.MeshStandardMaterial({ color: '#5d9a4c', roughness: 0.55 }))
  leaf.position.y = size * 0.92; leaf.rotation.set(-1.15, 0.2, 0.35)
  for (const m of [peel, stem, leaf]) { m.castShadow = m.receiveShadow = true; g.add(m) }
  return g
}

const WAVES = /* glsl */`
  uniform float uT; uniform vec2 uCapy; uniform vec4 uRip[8];
  float wave(vec2 p) {
    float h = .035 * sin(p.x * 1.1 + uT * .9) + .03 * sin(p.y * 1.7 - uT * 1.1 + p.x * .6) + .016 * sin(dot(p, vec2(2.3, -1.9)) + uT * 1.7);
    float d = distance(p, uCapy);
    h += .028 * sin(d * 6.5 - uT * 2.6) * exp(-d * .75);
    for (int i = 0; i < 8; i++) { float age = uT - uRip[i].z; float r = distance(p, uRip[i].xy);
      h += uRip[i].w * sin(r * 8. - age * 9.) * exp(-r * .9 - age * 1.5) * smoothstep(age * 2.4 + .3, age * 2.4 - .3, r); }
    return h;
  }`

export function start(canvas, { reduced = false, time = 0.66 } = {}) {
  const phone = matchMedia('(max-width: 760px)').matches
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' })
  let ratio = Math.min(devicePixelRatio, phone ? 1.5 : 1.75)
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  const scene = new THREE.Scene()
  scene.fog = new THREE.FogExp2('#ffffff', 0.012)
  const camera = new THREE.PerspectiveCamera(34, 1, 0.1, 120)

  /* Sky (above) or depth (below): one sheet behind everything. */
  const u = { uT: { value: 0 }, uTop: { value: new THREE.Color() }, uMid: { value: new THREE.Color() }, uLow: { value: new THREE.Color() }, uSun: { value: new THREE.Color() }, uShallow: { value: new THREE.Color() }, uDeep: { value: new THREE.Color() }, uDive: { value: 0 }, uSunDir: { value: new THREE.Vector3(0, 0.2, -1) }, uCapy: { value: new THREE.Vector2() }, uRip: { value: Array.from({ length: 8 }, () => new THREE.Vector4(0, 0, -99, 0)) } }
  const sky = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({ uniforms: u, depthTest: false, depthWrite: false,
    vertexShader: 'varying vec2 vUv; void main() { vUv = uv; gl_Position = vec4(position.xy, 1., 1.); }',
    fragmentShader: `varying vec2 vUv; uniform vec3 uTop, uMid, uLow, uShallow, uDeep; uniform float uDive;
      void main() { vec3 air = vUv.y > .62 ? mix(uMid, uTop, smoothstep(.62, 1., vUv.y)) : mix(uLow, uMid, smoothstep(.3, .62, vUv.y));
      vec3 sea = mix(uDeep, mix(uDeep, uShallow, .55), smoothstep(.1, 1.1, vUv.y));
      gl_FragColor = vec4(mix(air, sea, uDive) + (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - .5) / 160., 1.);
      #include <colorspace_fragment>
      }` }))
  sky.renderOrder = -10; sky.frustumCulled = false
  scene.add(sky)

  const sunDisc = new THREE.Mesh(new THREE.CircleGeometry(1, 72), new THREE.MeshBasicMaterial({ fog: false, transparent: true, depthWrite: false }))
  const halo = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial({ map: glow('rgba(255,255,255,.8)', 'rgba(255,255,255,0)', true), fog: false, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending }))
  sunDisc.renderOrder = -8; halo.renderOrder = -9
  scene.add(sunDisc, halo)

  const dots = (n, place, material) => { const g = new THREE.BufferGeometry(), a = new Float32Array(n * 3); for (let i = 0; i < n; i++) a.set(place(i), i * 3); g.setAttribute('position', new THREE.BufferAttribute(a, 3)); const p = new THREE.Points(g, new THREE.PointsMaterial({ transparent: true, depthWrite: false, fog: false, ...material })); p.frustumCulled = false; scene.add(p); return p }
  const rnd = (() => { let s = 7; return () => ((s = (s * 16807) % 2147483647) / 2147483647) })()
  const stars = dots(420, () => [(rnd() - 0.5) * 90, 3 + rnd() * 26, -44], { size: 0.22, color: '#fff4dc', map: glow('#fff', 'rgba(255,255,255,0)') }); stars.renderOrder = -9

  /* Hills like cut paper, each paler than the one before it. */
  const hills = [[-34, 3.1, 0.16, 1.5, 0.9], [-27, 2.0, 0.23, 1.05, 2.9], [-20, 1.15, 0.31, 0.6, 5.1]].map(([z, base, f, amp, o], i) => {
    const s = new THREE.Shape(); s.moveTo(-50, -1); for (let x = -50; x <= 50; x += 0.5) s.lineTo(x, base + amp * (Math.sin(x * f + o) + 0.5 * Math.sin(x * f * 2.3 + o * 2) + 0.12 * Math.sin(x * f * 9 + o)) - (i === 2 ? 0.5 : 0)); s.lineTo(50, -1)
    const m = new THREE.Mesh(new THREE.ShapeGeometry(s), new THREE.MeshBasicMaterial({ fog: false })); m.position.z = z; scene.add(m); return m
  })

  /* Water. */
  const water = new THREE.Mesh(new THREE.PlaneGeometry(90, 34, phone ? 120 : 200, phone ? 70 : 110).rotateX(-Math.PI / 2).translate(0, 0, -7), new THREE.ShaderMaterial({ uniforms: u, transparent: true, side: THREE.DoubleSide,
    vertexShader: `${WAVES} varying vec3 vW; void main() { vec3 p = position; p.y += wave(p.xz); vW = p; gl_Position = projectionMatrix * viewMatrix * vec4(p, 1.); }`,
    fragmentShader: `${WAVES} varying vec3 vW; uniform vec3 uTop, uMid, uLow, uSun, uShallow, uDeep, uSunDir;
      void main() {
        vec2 p = vW.xz; float e = .03, h = wave(p);
        float far = smoothstep(4., 22., distance(cameraPosition, vW));
        vec2 slope = vec2(wave(p + vec2(e, 0.)) - h, wave(p + vec2(0., e)) - h) / e;
        slope += .05 * vec2(sin(p.x * 7. + p.y * 3. + uT * 1.8), cos(p.y * 9. - p.x * 2. + uT * 1.5)) * (1. - far * .5);
        vec3 n = normalize(vec3(-slope.x, 1., -slope.y)), v = normalize(cameraPosition - vW), r = reflect(-v, n);
        if (!gl_FrontFacing) {
          float net = pow(.5 + .5 * sin(p.x * 3. + slope.x * 9. + uT) * sin(p.y * 3.4 + slope.y * 9. - uT * .8), 3.);
          float away = smoothstep(5., 19., distance(cameraPosition, vW));
          gl_FragColor = vec4(mix(mix(uShallow, uLow, .08 + net * .62), mix(uDeep, uShallow, .5), away), .97 * (1. - smoothstep(13., 23., distance(cameraPosition, vW))));
        } else {
          float f = .04 + .8 * pow(1. - max(dot(n, v), 0.), 3.6);
          vec3 body = mix(uDeep, uShallow, .28 + .9 * (slope.y + slope.x * .4));
          vec3 col = mix(body, mix(mix(uLow, uSun, .3), uMid, clamp(r.y * 1.7, 0., 1.)), clamp(f * .72, 0., 1.));
          col = mix(col, body, .18);
          float s = max(dot(r, uSunDir), 0.);
          col += uSun * (pow(s, 300.) * 1.3 + pow(s, 30.) * .22);
          col = mix(col, uLow, smoothstep(12., 24., distance(cameraPosition, vW)) * .6);
          gl_FragColor = vec4(col, mix(.8, 1., clamp(f * 1.6 + far, 0., 1.)));
        }
        #include <colorspace_fragment>
      }` }))
  water.renderOrder = 2
  scene.add(water)
  /** The same waves, for what floats on them. */
  const level = (x, z, t) => 0.035 * Math.sin(x * 1.1 + t * 0.9) + 0.03 * Math.sin(z * 1.7 - t * 1.1 + x * 0.6) + 0.016 * Math.sin(2.3 * x - 1.9 * z + t * 1.7)

  const capy = capybara(); scene.add(capy)
  const part = (name) => { const found = []; capy.traverse((o) => o.name === name && found.push(o)); return found }
  const head = part('head')[0], hat = part('hat')[0], ears = part('ear'), legs = part('leg'), shut = part('shut'), open = part('open')

  /* What else is in and around the pool. */
  const fruits = Array.from({ length: 9 }, (_, i) => { const f = tangerine(0.13 + rnd() * 0.08); f.userData = { x: [0.1, -0.7, 0.55, -0.25, 3.7, 4.5, 3.1, 2.7, -1.0][i], z: [0.3, 1.9, -2.2, -1.2, 0.5, -1.8, -3.1, 2.1, -3.6][i], turn: rnd() * 6 }; f.rotation.set(rnd(), rnd() * 6, rnd()); scene.add(f); return f })
  const rockMat = new THREE.MeshStandardMaterial({ color: '#7f8f88', roughness: 0.95 })
  for (let i = 0; i < 26; i++) {
    const a = Math.PI * (0.02 + (i / 25) * 0.96), s = 0.45 + rnd() * 0.75
    const m = new THREE.Mesh(soft(s * (1 + rnd() * 0.5), s * 0.62, s, 0.72 + rnd() * 0.2, 26), rockMat); m.position.set(Math.cos(a) * (8.6 + rnd()), -0.08, -Math.sin(a) * (6.4 + rnd()) - 0.6); m.rotation.set(rnd() * 0.3, rnd() * 6, rnd() * 0.3); m.receiveShadow = m.castShadow = true; scene.add(m)
  }
  const lantern = new THREE.Group(), stone = new THREE.MeshStandardMaterial({ color: '#8f9c94', roughness: 0.9 }), flame = new THREE.MeshBasicMaterial({ color: '#ffcf7a' })
  const stack = (g, m, y, turn = 0) => { const o = new THREE.Mesh(g, m); o.position.y = y; o.rotation.y = turn; lantern.add(o); return o }
  stack(new THREE.CylinderGeometry(0.42, 0.52, 0.3, 24), stone, 0.15); stack(new THREE.CylinderGeometry(0.16, 0.2, 1.1, 20), stone, 0.8); stack(new THREE.CylinderGeometry(0.46, 0.3, 0.2, 6), stone, 1.42)
  stack(new THREE.CylinderGeometry(0.27, 0.27, 0.42, 6), flame, 1.72); for (let i = 0; i < 6; i++) { const post = stack(new THREE.BoxGeometry(0.07, 0.44, 0.07), stone, 1.72); post.position.x = Math.cos((i * Math.PI) / 3 + Math.PI / 6) * 0.31; post.position.z = Math.sin((i * Math.PI) / 3 + Math.PI / 6) * 0.31 }
  stack(new THREE.ConeGeometry(0.72, 0.42, 6), stone, 2.14); stack(new THREE.SphereGeometry(0.11, 16, 12), stone, 2.42)
  const lampGlow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glow('rgba(255,190,100,.9)', 'rgba(255,170,80,0)', true), blending: THREE.AdditiveBlending, depthWrite: false, fog: false })); lampGlow.position.y = 1.72; lampGlow.scale.setScalar(3.4); lantern.add(lampGlow)
  const lamp = new THREE.PointLight('#ffb45e', 0, 14, 1.6); lamp.position.y = 1.75; lantern.add(lamp)
  scene.add(lantern)

  const steamMap = glow('rgba(255,255,255,.5)', 'rgba(255,255,255,0)', true)
  const steam = Array.from({ length: phone ? 9 : 16 }, () => { const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: steamMap, transparent: true, depthWrite: false, fog: false })); s.userData = { x: (rnd() - 0.5) * 11, z: -3.6 + rnd() * 5, k: rnd(), v: 0.05 + rnd() * 0.05 }; s.renderOrder = 4; scene.add(s); return s })
  const bubbles = dots(150, () => [(rnd() - 0.5) * 13, -rnd() * 7, -5 + rnd() * 9], { size: 0.13, color: '#eafff8', map: (() => { const c = document.createElement('canvas'); c.width = c.height = 64; const x = c.getContext('2d'); x.strokeStyle = '#fff'; x.lineWidth = 5; x.globalAlpha = 0.8; x.beginPath(); x.arc(32, 32, 26, 0, 7); x.stroke(); x.fillStyle = '#fff'; x.beginPath(); x.arc(22, 22, 5, 0, 7); x.fill(); return new THREE.CanvasTexture(c) })() })
  const flies = dots(26, () => [(rnd() - 0.5) * 12, 0.5 + rnd() * 2.6, -4 + rnd() * 5], { size: 0.12, color: '#ffe08a', map: glow('#fff', 'rgba(255,255,255,0)'), blending: THREE.AdditiveBlending })
  const flyHome = flies.geometry.attributes.position.array.slice()
  const drops = dots(40, () => [0, -9, 0], { size: 0.1, color: '#ffffff', map: glow('#fff', 'rgba(255,255,255,0)') }), speed = new Float32Array(120)
  const shafts = Array.from({ length: 5 }, (_, i) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(1.1 + i * 0.25, 13).translate(0, -6.5, 0), new THREE.ShaderMaterial({ uniforms: { uC: u.uLow, uA: { value: 0 } }, transparent: true, depthWrite: false, side: THREE.DoubleSide, blending: THREE.AdditiveBlending, vertexShader: 'varying vec2 vUv; void main() { vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.); }', fragmentShader: 'varying vec2 vUv; uniform vec3 uC; uniform float uA; void main() { gl_FragColor = vec4(uC, uA * vUv.y * smoothstep(0., .5, vUv.x) * smoothstep(1., .5, vUv.x)); }' })); m.position.set(-5.5 + i * 2.7, 0, -3.5 - (i % 2)); m.rotation.z = 0.32; scene.add(m); return m })

  const hemi = new THREE.HemisphereLight('#fff', '#234', 1.4), key = new THREE.DirectionalLight('#fff', 2.4), rim = new THREE.DirectionalLight('#fff', 1.6)
  key.castShadow = true; key.shadow.mapSize.set(1024, 1024); Object.assign(key.shadow.camera, { left: -3, right: 3, top: 3, bottom: -3, near: 1, far: 18 }); key.shadow.bias = -0.0008; key.shadow.normalBias = 0.05
  scene.add(hemi, key, key.target, rim, rim.target)

  /* State: where things are, and where they are going. */
  const now = { time: reduced ? time : clamp(time - 0.16), dive: 0, px: 0, py: 0, rise: reduced ? 1 : 0, hop: 0, hopV: 0, awake: 0 }
  const aim = { time, dive: 0, px: 0, py: 0 }
  const place = { x: 1.8, z: 0, cam: 8.2, eye: 1.55, look: 1.18 }
  let ripple = 0, clock = 0, last = 0, running = false, seen = true, slow = 0
  const drip = (x, z, power) => { u.uRip.value[ripple++ % 8].set(x, z, clock, power) }

  function size() {
    const w = canvas.clientWidth, h = canvas.clientHeight, narrow = w / h < 0.95
    renderer.setPixelRatio(ratio); renderer.setSize(w, h, false)
    camera.aspect = w / h
    Object.assign(place, narrow ? { x: 0.05, cam: 10.4, eye: 2.0, look: 2.15 } : { x: clamp(w / h, 1, 2.1) * 1.18, cam: 8.2, eye: 1.55, look: 1.22 })
    // On a phone the capybara takes the width: no fruit inside it.
    fruits.forEach((f) => { f.visible = !narrow || Math.hypot(f.userData.x - place.x, f.userData.z) > 1.5 })
    lantern.position.set(narrow ? 2.3 : place.x + 2.9, -0.05, -4.6)
    camera.updateProjectionMatrix()
    if (reduced) draw(0)
  }

  const colour = new THREE.Color()
  function paint(t) {
    let i = 0; while (i < DAY.length - 2 && t > DAY[i + 1].at) i++
    const a = DAY[i], b = DAY[i + 1], k = clamp((t - a.at) / (b.at - a.at)), night = smooth(0.76, 0.86, t)
    const mix = (name, to) => to.copy(a.c[name]).lerp(b.c[name], k)
    mix('top', u.uTop.value); mix('mid', u.uMid.value); mix('low', u.uLow.value); mix('sun', u.uSun.value); mix('shallow', u.uShallow.value); mix('deep', u.uDeep.value)
    hills.forEach((h, n) => h.material.color.copy(a.h[n]).lerp(b.h[n], k))
    mix('key', key.color); key.intensity = lerp(a.light, b.light, k); rim.color.copy(u.uSun.value); rim.intensity = lerp(1.9, 1.1, night)
    hemi.color.copy(u.uMid.value).lerp(colour.set('#ffffff'), 0.45); hemi.groundColor.copy(u.uShallow.value); hemi.intensity = lerp(a.fill, b.fill, k)
    // The sun crosses the sky behind the capybara; after it is down, the moon comes up.
    const depth = 38 + place.cam, side = (place.x / place.cam) * depth, moon = t > 0.79
    const x = moon ? side - 1 : lerp(-side - 6, side, t / 0.66), y = moon ? lerp(-4, 8.4, smooth(0.79, 0.95, t)) : -4.5 + 17 * Math.sin((Math.PI * (t + 0.03)) / 0.83)
    const big = moon ? 2.5 : lerp(3.2, 4.6, smooth(0.3, 0.66, t))
    sunDisc.position.set(x, y, -38); sunDisc.scale.setScalar(big); sunDisc.material.color.copy(u.uSun.value)
    halo.position.set(x, y, -38.5); halo.scale.setScalar(big * (moon ? 6 : 7.5)); halo.material.color.copy(u.uSun.value); halo.material.opacity = moon ? 0.34 : lerp(0.3, 0.7, smooth(0.35, 0.62, t))
    u.uSunDir.value.set(x - place.x * 0.4, Math.max(y, 0.5) + 1, -38).normalize()
    key.position.set(place.x - 4, 5.5, 6); key.target.position.set(place.x, 0.5, 0); rim.position.set(x * 0.4, 4, -9); rim.target.position.copy(key.target.position)
    stars.material.opacity = night; flies.material.opacity = night * 0.9
    lamp.intensity = lerp(3, 26, night); lampGlow.material.opacity = lerp(0.12, 0.85, night); flame.color.set('#ffe3ad').lerp(colour.set('#ffc266'), night)
    steam.forEach((s) => s.material.color.copy(u.uLow.value).lerp(colour.set('#ffffff'), 0.6))
  }

  function draw(dt) {
    clock += dt; const t = clock; u.uT.value = t
    const ease = (from, to, rate) => (reduced ? to : lerp(from, to, 1 - Math.exp(-dt * rate)))
    now.time = ease(now.time, aim.time, 3); now.dive = ease(now.dive, aim.dive, 9); now.px = ease(now.px, aim.px, 3.5); now.py = ease(now.py, aim.py, 3.5)
    if (now.rise < 1) { const was = now.rise; now.rise = Math.min(1, now.rise + dt / 1.7); if (was < 0.35 && now.rise >= 0.35) splash(0.09) }
    now.hopV -= 9 * dt; now.hop += now.hopV * dt; if (now.hop <= 0) { if (now.hopV < -1.2) splash(0.07); now.hop = 0; now.hopV = 0 }
    now.awake = Math.max(0, now.awake - dt)
    paint(now.time)

    const d = now.dive, up = 1 - (1 - now.rise) ** 3
    capy.position.set(place.x, level(place.x, 0, t) * 1.2 - 0.05 + now.hop + (up - 1) * 2.3 + Math.sin(t * 1.1) * 0.025, place.z)
    capy.rotation.set(Math.sin(t * 0.8) * 0.018, -0.42 + now.px * 0.1, Math.sin(t * 0.65) * 0.025)
    u.uCapy.value.set(place.x, -0.3)
    // It looks where the pointer is, breathes, and moves its ears now and then.
    head.rotation.set(-now.py * 0.16 + Math.sin(t * 1.1) * 0.02, now.px * 0.42, now.px * -0.05)
    ears.forEach((e, i) => { const s = i ? 1 : -1; e.rotation.z = -s * 0.35 + s * 0.35 * Math.max(0, Math.sin(t * 1.3 + i * 0.5) - 0.93) * 14 * Math.abs(Math.sin(t * 16)) })
    hat.rotation.z = Math.sin(t * 1.1 + 0.6) * 0.05 + now.hopV * 0.02; hat.position.y = 0.74 + Math.max(0, now.hop) * 0.3
    const eyes = now.awake > 0; shut.forEach((s) => (s.visible = !eyes)); open.forEach((o) => { o.visible = eyes })
    legs.forEach((l) => { l.rotation.x = Math.sin(t * 2.4 + l.userData.phase) * 0.55; l.position.z += 0 })
    fruits.forEach((f, i) => { const { x, z, turn } = f.userData, fx = x + Math.sin(t * 0.13 + i) * 0.35, fz = z + Math.cos(t * 0.11 + i * 2) * 0.25; f.position.set(fx, level(fx, fz, t) + 0.015, fz); f.rotation.y = turn + t * 0.08; f.rotation.x = Math.sin(t * 0.9 + i) * 0.18; f.rotation.z = Math.cos(t * 0.8 + i) * 0.16 })
    steam.forEach((s) => { const q = s.userData; const k = (q.k + t * q.v) % 1; s.position.set(q.x + Math.sin(t * 0.3 + q.k * 9) * 0.4, k * 2.6, q.z); s.scale.setScalar(1.2 + k * 2.6); s.material.opacity = Math.sin(k * Math.PI) * 0.42 * (1 - d) })
    const b = bubbles.geometry.attributes.position; for (let i = 0; i < b.count; i++) { let y = b.getY(i) + dt * (0.35 + (i % 7) * 0.09); if (y > -0.05) y = -7; b.setY(i, y); b.setX(i, b.getX(i) + Math.sin(t * 2 + i) * dt * 0.08) } b.needsUpdate = true; bubbles.material.opacity = smooth(0.35, 0.7, d) * 0.75
    const f = flies.geometry.attributes.position; for (let i = 0; i < f.count; i++) f.setXYZ(i, flyHome[i * 3] + Math.sin(t * 0.4 + i) * 0.6, flyHome[i * 3 + 1] + Math.sin(t * 0.7 + i * 2) * 0.3, flyHome[i * 3 + 2]); f.needsUpdate = true
    const p = drops.geometry.attributes.position; for (let i = 0; i < 40; i++) { speed[i * 3 + 1] -= 9 * dt; p.setXYZ(i, p.getX(i) + speed[i * 3] * dt, Math.max(-9, p.getY(i) + speed[i * 3 + 1] * dt), p.getZ(i) + speed[i * 3 + 2] * dt) } p.needsUpdate = true
    shafts.forEach((s, i) => { s.material.uniforms.uA.value = smooth(0.4, 0.9, d) * (0.13 + 0.05 * Math.sin(t * 0.7 + i * 1.7)) })

    camera.position.set(now.px * 0.55, lerp(place.eye, -1.35, d) + now.py * 0.16, place.cam - d * 0.6)
    camera.lookAt(now.px * 0.12, lerp(place.look, -1.05, d), 0)
    const under = smooth(0.12, -0.12, camera.position.y); u.uDive.value = under
    scene.fog.color.copy(under > 0.5 ? u.uDeep.value : u.uLow.value); if (under > 0.5) scene.fog.color.lerp(u.uShallow.value, 0.3); scene.fog.density = lerp(0.012, 0.085, under)
    sunDisc.visible = halo.visible = under < 0.5; hills.forEach((h) => (h.visible = under < 0.5))
    renderer.render(scene, camera)
  }

  function splash(power) {
    drip(place.x, 0.2, power); drip(place.x + 0.3, -0.5, power * 0.7)
    const p = drops.geometry.attributes.position
    for (let i = 0; i < 40; i++) { const a = rnd() * 6.3, v = 0.8 + rnd() * 1.6; p.setXYZ(i, place.x + Math.cos(a) * 0.8, 0.05, Math.sin(a) * 0.8); speed.set([Math.cos(a) * v, 2 + rnd() * 2.6, Math.sin(a) * v], i * 3) }
  }

  function loop(ms) {
    if (!running) return
    requestAnimationFrame(loop)
    const dt = Math.min(0.05, (ms - last) / 1000 || 0.016)
    // A weak graphics card gets fewer pixels rather than a stutter.
    if (ms - last > 30) { if (++slow === 45 && ratio > 1) { ratio = Math.max(1, ratio * 0.7); slow = 0; size() } } else slow = Math.max(0, slow - 1)
    last = ms
    draw(dt)
  }
  const go = () => { const want = seen && !document.hidden && !reduced; if (want && !running) { running = true; last = performance.now(); requestAnimationFrame(loop) } else if (!want) running = false }
  new IntersectionObserver(([e]) => { seen = e.isIntersecting; go() }).observe(canvas)
  document.addEventListener('visibilitychange', go)
  new ResizeObserver(size).observe(canvas)
  size()
  draw(0)
  go()

  const ray = new THREE.Raycaster(), at = new THREE.Vector2(), flat = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0), hit = new THREE.Vector3()
  let trail = 0
  const target = (e) => { const r = canvas.getBoundingClientRect(); at.set(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1); ray.setFromCamera(at, camera) }
  /** How far a ray passes from the middle of the capybara's head. */
  const near = () => { head.getWorldPosition(hit); return ray.ray.distanceToPoint(hit) < 0.95 }
  return {
    time(t) { aim.time = t; if (reduced) draw(0) },
    dive(k) { aim.dive = k; if (reduced) draw(0) },
    move(e) {
      target(e); aim.px = at.x; aim.py = at.y
      if (clock - trail > 0.16 && ray.ray.intersectPlane(flat, hit) && hit.z > -6) { trail = clock; drip(hit.x, hit.z, 0.018) }
      return near()
    },
    press(e) {
      target(e)
      if (near()) { if (now.hop === 0) { now.hopV = 3.1; now.hop = 0.001 } now.awake = 1.8; return true }
      if (ray.ray.intersectPlane(flat, hit)) drip(hit.x, hit.z, 0.07)
      return false
    },
  }
}
