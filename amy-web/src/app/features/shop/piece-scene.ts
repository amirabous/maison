import * as THREE from 'three';
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';

/**
 * A piece drawn in 3D at its real size, standing in the corner of a room.
 * There is no 3D file per piece: the shape is built from its kind (bed, sofa, lamp…) and its dimensions,
 * and the main material takes the color the client chooses.
 * This file is loaded only when a 3D view opens (three.js is big).
 */

export interface SceneInput {
  name: string;
  category: string; // slug, e.g. "beds"
  material?: string;
  /** Centimetres. Missing sizes get sensible defaults for the kind of piece. */
  width?: number;
  height?: number;
  depth?: number;
  hex: string;
}

type Kind =
  | 'bed' | 'sofa' | 'armchair' | 'chaise' | 'nightstand' | 'vanity' | 'console' | 'table'
  | 'floor-lamp' | 'sconce' | 'pendant' | 'floor-mirror' | 'wall-mirror' | 'screen' | 'box';

function kindOf(p: SceneInput): Kind {
  const n = `${p.name} ${p.category}`.toLowerCase();
  if (/vanity|dressing/.test(n)) return 'vanity';
  if (/\bbed\b|beds/.test(n)) return 'bed';
  if (/chaise/.test(n)) return 'chaise';
  if (/sofa|canap|settee/.test(n)) return 'sofa';
  if (/armchair|chair|fauteuil|tub/.test(n)) return 'armchair';
  if (/nightstand|bedside|chest|drawer|storage|cabinet/.test(n)) return 'nightstand';
  if (/console/.test(n)) return 'console';
  if (/table|desk/.test(n)) return 'table';
  if (/sconce|wall light|applique/.test(n)) return 'sconce';
  if (/pendant|suspension|chandelier/.test(n)) return 'pendant';
  if (/lamp|lighting|light/.test(n)) return 'floor-lamp';
  if (/mirror/.test(n)) return (p.height ?? 0) >= 150 ? 'floor-mirror' : 'wall-mirror';
  if (/screen|partition|paravent/.test(n)) return 'screen';
  return 'box';
}

const DEFAULTS: Record<Kind, [number, number, number]> = {
  bed: [180, 110, 215], sofa: [220, 80, 95], armchair: [85, 80, 85], chaise: [80, 75, 165],
  nightstand: [55, 55, 42], vanity: [140, 170, 45], console: [140, 80, 38], table: [80, 45, 80],
  'floor-lamp': [40, 165, 40], sconce: [15, 30, 20], pendant: [25, 55, 25], 'floor-mirror': [80, 185, 5],
  'wall-mirror': [100, 70, 4], screen: [150, 180, 4], box: [60, 60, 60],
};

// ── materials ─────────────────────────────────────────────────────────────────
/** A small grey noise picture, used as a "bump map" so fabric and stone are not perfectly smooth. */
function noiseTexture(repeat: number): THREE.CanvasTexture {
  const size = 128;
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext('2d')!;
  const img = ctx.createImageData(size, size);
  for (let i = 0; i < img.data.length; i += 4) {
    const v = 110 + Math.random() * 145;
    img.data[i] = img.data[i + 1] = img.data[i + 2] = v;
    img.data[i + 3] = 255;
  }
  ctx.putImageData(img, 0, 0);
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(repeat, repeat);
  return tex;
}

function mainMaterial(material = '', hex: string): THREE.MeshPhysicalMaterial {
  const m = material.toLowerCase();
  const mat = new THREE.MeshPhysicalMaterial({ color: hex });
  if (/velvet/.test(m)) Object.assign(mat, { roughness: 0.75, sheen: 0.5, sheenRoughness: 0.4, sheenColor: new THREE.Color(hex).offsetHSL(0, 0, 0.06) });
  else if (/bouclé|boucle|wool|linen|fabric|cotton/.test(m)) Object.assign(mat, { roughness: 1, sheen: 0.25, sheenRoughness: 0.8, sheenColor: new THREE.Color(hex), bumpMap: noiseTexture(14), bumpScale: 2.5 });
  else if (/brass|metal|steel|bronze/.test(m)) Object.assign(mat, { roughness: 0.32, metalness: 1 });
  else if (/stone|travertine|marble|plaster/.test(m)) Object.assign(mat, { roughness: 0.85, bumpMap: noiseTexture(6), bumpScale: 1.5 });
  else Object.assign(mat, { roughness: 0.5, clearcoat: 0.25, clearcoatRoughness: 0.6 }); // wood and the rest
  return mat;
}

const std = (color: string, roughness = 0.6, metalness = 0) => new THREE.MeshStandardMaterial({ color, roughness, metalness });

// ── little shape helpers (metres) ─────────────────────────────────────────────
function box(w: number, h: number, d: number, r: number, mat: THREE.Material, x = 0, y = 0, z = 0): THREE.Mesh {
  const radius = Math.max(0.002, Math.min(r, w / 2 - 0.001, h / 2 - 0.001, d / 2 - 0.001));
  const mesh = new THREE.Mesh(new RoundedBoxGeometry(w, h, d, 4, radius), mat);
  mesh.position.set(x, y, z);
  mesh.castShadow = mesh.receiveShadow = true;
  return mesh;
}

function cyl(rTop: number, rBottom: number, h: number, mat: THREE.Material, x = 0, y = 0, z = 0, open = false): THREE.Mesh {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(rTop, rBottom, h, 48, 1, open), mat);
  mesh.position.set(x, y, z);
  mesh.castShadow = mesh.receiveShadow = true;
  return mesh;
}

/** An organic "pebble" outline (for mirrors). */
function blobShape(w: number, h: number, wobble: number): THREE.Shape {
  const shape = new THREE.Shape();
  const steps = 96;
  for (let i = 0; i <= steps; i++) {
    const a = (i / steps) * Math.PI * 2;
    const r = 1 + wobble * (Math.sin(3 * a + 0.6) * 0.6 + Math.cos(5 * a) * 0.4);
    const x = Math.cos(a) * r * (w / 2);
    const y = Math.sin(a) * r * (h / 2);
    if (i === 0) shape.moveTo(x, y);
    else shape.lineTo(x, y);
  }
  return shape;
}

export interface Lamp {
  /** Glows in the evening. */
  shade: THREE.MeshStandardMaterial;
  light: THREE.PointLight;
}

interface Built {
  group: THREE.Group;
  lamps: Lamp[];
  /** Hung on the wall (the piece's back touches the wall). */
  onWall: boolean;
}

function lampShade(group: THREE.Group, lamps: Lamp[], rTop: number, rBottom: number, h: number, x: number, y: number, z: number): void {
  const shade = new THREE.MeshStandardMaterial({ color: '#efe6d6', roughness: 0.9, side: THREE.DoubleSide, emissive: '#ffcf8a', emissiveIntensity: 0 });
  group.add(cyl(rTop, rBottom, h, shade, x, y, z, true));
  const light = new THREE.PointLight('#ffc477', 0, 6, 1.6);
  light.position.set(x, y - h * 0.15, z);
  light.castShadow = true;
  light.shadow.mapSize.set(512, 512);
  group.add(light);
  lamps.push({ shade, light });
}

// ── one builder per kind of piece ─────────────────────────────────────────────
function build(p: SceneInput, main: THREE.Material): Built {
  const kind = kindOf(p);
  const [dw, dh, dd] = DEFAULTS[kind];
  const W = (p.width || dw) / 100;
  const H = (p.height || dh) / 100;
  const D = (p.depth || dd) / 100;
  const g = new THREE.Group();
  const lamps: Lamp[] = [];
  const wood = std('#4b3527', 0.55);
  const brass = std('#b89254', 0.3, 1);
  const linen = std('#f1ece3', 0.95);
  const name = p.name.toLowerCase();
  let onWall = false;

  switch (kind) {
    case 'sofa':
    case 'armchair': {
      const leg = 0.07;
      const arm = kind === 'sofa' ? Math.min(0.24, W * 0.1) : Math.min(0.2, W * 0.2);
      const back = Math.min(0.22, D * 0.25);
      const seatTop = Math.min(0.46, H * 0.58);
      g.add(box(W, seatTop - leg - 0.12, D, 0.06, main, 0, leg + (seatTop - leg - 0.12) / 2, 0));
      const n = kind === 'armchair' ? 1 : W > 1.9 ? 3 : 2;
      const cw = (W - 2 * arm) / n;
      for (let i = 0; i < n; i++) {
        const x = -W / 2 + arm + cw * (i + 0.5);
        g.add(box(cw - 0.012, 0.15, D - back - 0.02, 0.07, main, x, seatTop - 0.075, back / 2));
        g.add(box(cw - 0.03, Math.max(0.2, H - seatTop - 0.06), 0.16, 0.08, main, x, seatTop + (H - seatTop) / 2 - 0.04, -D / 2 + back + 0.05).rotateX(-0.12));
      }
      g.add(box(W, H - leg, back, 0.09, main, 0, leg + (H - leg) / 2, -D / 2 + back / 2));
      for (const s of [-1, 1]) g.add(box(arm, seatTop + 0.16 - leg, D, 0.09, main, s * (W / 2 - arm / 2), leg + (seatTop + 0.16 - leg) / 2, 0));
      for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) g.add(cyl(0.022, 0.016, leg, wood, sx * (W / 2 - 0.08), leg / 2, sz * (D / 2 - 0.08)));
      break;
    }
    case 'chaise': {
      // Built along the depth, turned if the piece is wider than deep.
      const long = Math.max(W, D), wide = Math.min(W, D);
      const inner = new THREE.Group();
      inner.add(box(wide * 0.92, 0.08, long * 0.9, 0.03, wood, 0, 0.04, 0));
      inner.add(box(wide, 0.3, long, 0.14, main, 0, 0.08 + 0.15, 0));
      const rest = box(wide, Math.max(0.3, H - 0.3), 0.24, 0.12, main, 0, 0.3 + (H - 0.3) / 2, -long / 2 + 0.16);
      rest.rotateX(-0.28);
      inner.add(rest);
      inner.add(box(wide * 0.45, 0.14, 0.3, 0.07, linen, 0, 0.45, -long / 2 + 0.42).rotateX(-0.5));
      if (W > D) inner.rotation.y = Math.PI / 2;
      g.add(inner);
      break;
    }
    case 'bed': {
      const frameH = 0.3;
      g.add(box(W, frameH, D, 0.07, main, 0, frameH / 2, 0.02));
      g.add(box(W - 0.1, 0.22, D - 0.16, 0.08, linen, 0, frameH + 0.1, 0.06));
      g.add(box(W - 0.04, 0.05, D * 0.62, 0.025, std('#d9cdb8', 0.95), 0, frameH + 0.235, D / 2 - D * 0.31 + 0.02));
      g.add(box(W + 0.06, H, 0.12, 0.06, main, 0, H / 2, -D / 2 + 0.04));
      const pillows = W > 1.3 ? 2 : 1;
      for (let i = 0; i < pillows; i++) {
        const x = pillows === 1 ? 0 : (i === 0 ? -1 : 1) * W * 0.24;
        g.add(box(Math.min(0.62, W * 0.42), 0.15, 0.4, 0.075, linen, x, frameH + 0.3, -D / 2 + 0.34).rotateX(-0.35));
      }
      // The bench at the foot of the bed
      if (/bench|banc/.test(name) || D > 2.1) g.add(box(W * 0.62, 0.42, 0.42, 0.12, main, 0, 0.21, D / 2 + 0.45));
      break;
    }
    case 'nightstand': {
      const leg = 0.05;
      g.add(box(W, H - leg, D, 0.05, main, 0, leg + (H - leg) / 2, 0));
      const drawers = H > 0.8 ? 3 : 2;
      for (let i = 1; i < drawers; i++) g.add(box(W - 0.04, 0.006, 0.004, 0.001, wood, 0, leg + ((H - leg) * i) / drawers, D / 2 + 0.001));
      for (let i = 0; i < drawers; i++) g.add(box(0.16, 0.012, 0.02, 0.005, brass, 0, leg + ((H - leg) * (i + 0.5)) / drawers, D / 2 + 0.01));
      g.add(box(W - 0.06, leg, D - 0.06, 0.01, wood, 0, leg / 2, 0));
      break;
    }
    case 'vanity': {
      const deskH = 0.76;
      const tower = Math.min(0.4, W * 0.25);
      g.add(box(W, 0.04, D, 0.01, main, 0, deskH - 0.02, 0));
      g.add(box(W * 0.3, deskH - 0.04, D, 0.02, main, W / 2 - W * 0.15, (deskH - 0.04) / 2, 0));
      g.add(box(tower, Math.min(H, 2) - 0.02, D * 0.8, 0.04, main, -W / 2 + tower / 2, (Math.min(H, 2) - 0.02) / 2, -D * 0.1));
      // round mirror with a light behind it
      const r = Math.min(0.42, (W - tower) * 0.32);
      const glass = new THREE.Mesh(new THREE.CircleGeometry(r, 64), new THREE.MeshPhysicalMaterial({ color: '#cfd6d8', metalness: 1, roughness: 0.04 }));
      glass.position.set(tower / 2, deskH + 0.12 + r, -D / 2 + 0.02);
      g.add(glass);
      const halo = new THREE.MeshStandardMaterial({ color: '#fff1d6', emissive: '#ffcf8a', emissiveIntensity: 0.2 });
      const ring = new THREE.Mesh(new THREE.TorusGeometry(r + 0.012, 0.012, 16, 96), halo);
      ring.position.copy(glass.position);
      g.add(ring);
      const light = new THREE.PointLight('#ffc477', 0, 3, 2);
      light.position.set(tower / 2, deskH + 0.12 + r, -D / 2 + 0.15);
      g.add(light);
      lamps.push({ shade: halo, light });
      // stool
      g.add(cyl(0.2, 0.2, 0.16, std('#e9e1d3', 1), tower / 2, 0.38, D / 2 + 0.25));
      for (const a of [0, 1, 2, 3]) g.add(cyl(0.015, 0.015, 0.3, wood, tower / 2 + Math.cos(a * 1.57 + 0.8) * 0.14, 0.15, D / 2 + 0.25 + Math.sin(a * 1.57 + 0.8) * 0.14));
      break;
    }
    case 'console': {
      const top = 0.05;
      g.add(box(W, top, D, 0.02, main, 0, H - top / 2, 0));
      if (/galet|sphere|stone/.test(name)) {
        g.add(cyl(0.12, 0.15, H - top, main, -W * 0.3, (H - top) / 2, 0));
        const ball = new THREE.Mesh(new THREE.SphereGeometry(Math.min(0.32, (H - top) / 2), 64, 48), main);
        ball.position.set(W * 0.22, Math.min(0.32, (H - top) / 2), 0);
        ball.castShadow = true;
        g.add(ball);
      } else {
        // a sculpted wave from the floor to the top
        const curve = new THREE.CatmullRomCurve3([
          new THREE.Vector3(-W * 0.35, 0.05, 0),
          new THREE.Vector3(-W * 0.18, H * 0.3, 0),
          new THREE.Vector3(-W * 0.38, H * 0.65, 0),
          new THREE.Vector3(-W * 0.1, H - top, 0),
        ]);
        const wave = new THREE.Mesh(new THREE.TubeGeometry(curve, 64, Math.min(0.11, D * 0.32), 32, false), main);
        wave.castShadow = true;
        g.add(wave);
        g.add(box(0.36, 0.06, D * 0.8, 0.03, main, -W * 0.35, 0.03, 0));
      }
      break;
    }
    case 'table': {
      const round = Math.abs(W - D) < 0.1;
      if (round) {
        g.add(cyl(W / 2, W / 2, 0.04, main, 0, H - 0.02, 0));
        g.add(cyl(W * 0.16, W * 0.3, H - 0.04, main, 0, (H - 0.04) / 2, 0));
      } else {
        g.add(box(W, 0.04, D, 0.015, main, 0, H - 0.02, 0));
        for (const [sx, sz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) g.add(box(0.05, H - 0.04, 0.05, 0.01, main, sx * (W / 2 - 0.06), (H - 0.04) / 2, sz * (D / 2 - 0.06)));
      }
      break;
    }
    case 'floor-lamp': {
      g.add(cyl(0.15, 0.16, 0.025, kindMetal(p) ? main : brass, 0, 0.0125, 0));
      const shadeH = 0.26;
      if (/totem|stack|sculpt/.test(name)) {
        const pieces = 4;
        const h = (H - shadeH - 0.05) / pieces;
        for (let i = 0; i < pieces; i++) {
          const seg = new THREE.Mesh(new THREE.ConeGeometry(0.09, h, 32), main);
          seg.position.set(0, 0.03 + h * (i + 0.5), 0);
          seg.rotation.set(i % 2 ? Math.PI : 0, i * 0.7, i % 2 ? 0.25 : -0.25);
          seg.castShadow = true;
          g.add(seg);
        }
        lampShade(g, lamps, 0.15, 0.2, shadeH, 0, H - shadeH / 2, 0);
      } else if (/arc/.test(name)) {
        const curve = new THREE.CatmullRomCurve3([
          new THREE.Vector3(-0.06, 0.02, 0),
          new THREE.Vector3(-0.12, H * 0.6, 0),
          new THREE.Vector3(0.02, H - 0.05, 0),
          new THREE.Vector3(0.12, H - shadeH - 0.02, 0),
        ]);
        g.add(new THREE.Mesh(new THREE.TubeGeometry(curve, 64, 0.011, 12, false), main));
        g.add(cyl(0.13, 0.13, 0.015, main, -0.1, H * 0.42, 0)); // little tray
        lampShade(g, lamps, 0.14, 0.19, shadeH, 0.12, H - shadeH / 2 - 0.1, 0);
      } else {
        g.add(cyl(0.012, 0.012, H - shadeH, main, 0, (H - shadeH) / 2, 0));
        lampShade(g, lamps, 0.15, 0.2, shadeH, 0, H - shadeH / 2, 0);
      }
      break;
    }
    case 'sconce': {
      onWall = true;
      const y = 1.6;
      g.add(box(0.08, Math.max(0.16, H * 0.7), 0.025, 0.01, main, 0, y, -D / 2 + 0.0125));
      if (/travertin|stone|dome/.test(name)) {
        const curve = new THREE.CatmullRomCurve3([new THREE.Vector3(0, y + 0.05, -D / 2 + 0.03), new THREE.Vector3(0, y + 0.16, 0), new THREE.Vector3(0, y + 0.08, D / 2 - 0.04)]);
        g.add(new THREE.Mesh(new THREE.TubeGeometry(curve, 32, 0.008, 8, false), brass));
        const stone = mainMaterial('travertine', '#e2d3bb');
        g.add(box(0.2, 0.07, 0.2, 0.035, stone, 0, y + 0.02, D / 2 - 0.04));
        const light = new THREE.PointLight('#ffc477', 0, 4, 1.8);
        light.position.set(0, y - 0.04, D / 2 - 0.04);
        g.add(light);
        lamps.push({ shade: std('#ffffff'), light });
      } else {
        g.add(cyl(0.008, 0.008, 0.12, brass, 0, y - 0.04, -D / 2 + 0.08).rotateX(Math.PI / 2));
        g.add(cyl(0.006, 0.006, 0.3, brass, 0, y - 0.04, D / 2 - 0.06));
        lampShade(g, lamps, 0.06, 0.06, 0.18, 0, y + 0.05, D / 2 - 0.06);
      }
      break;
    }
    case 'pendant': {
      const y = 1.75;
      g.add(cyl(0.003, 0.003, 2.6 - y - H / 2, std('#2b2522'), 0, (2.6 + y + H / 2) / 2, 0));
      const pts: THREE.Vector2[] = [];
      for (let i = 0; i <= 24; i++) {
        const t = i / 24;
        pts.push(new THREE.Vector2(Math.max(0.004, Math.sin(Math.PI * t) * (W / 2) * (0.55 + 0.45 * Math.sin(t * Math.PI * 1.5))), H / 2 - t * H));
      }
      const shell = new THREE.Mesh(new THREE.LatheGeometry(pts, 64), main);
      (main as THREE.MeshPhysicalMaterial).side = THREE.DoubleSide;
      shell.position.y = y;
      shell.rotation.z = 0.12;
      shell.castShadow = true;
      g.add(shell);
      const glow = new THREE.MeshStandardMaterial({ color: '#fff1d6', emissive: '#ffcf8a', emissiveIntensity: 0 });
      g.add(new THREE.Mesh(new THREE.SphereGeometry(0.035, 24, 16), glow).translateY(y - H * 0.15));
      const light = new THREE.PointLight('#ffc477', 0, 5, 1.6);
      light.position.set(0, y - H * 0.2, 0);
      light.castShadow = true;
      g.add(light);
      lamps.push({ shade: glow, light });
      break;
    }
    case 'floor-mirror':
    case 'wall-mirror': {
      const floor = kind === 'floor-mirror';
      onWall = !floor;
      const wobble = /cloud|nuée|nuee|rivi|blob|organic|pebble|galet/.test(name) ? 0.07 : 0.02;
      const outer = blobShape(W, H, wobble);
      const hole = blobShape(W * 0.86, H * 0.9, wobble);
      outer.holes.push(new THREE.Path(hole.getPoints(96)));
      const frame = new THREE.Mesh(new THREE.ExtrudeGeometry(outer, { depth: 0.04, bevelEnabled: true, bevelSize: 0.015, bevelThickness: 0.015, bevelSegments: 4, curveSegments: 96 }), main);
      const glass = new THREE.Mesh(new THREE.ShapeGeometry(hole, 96), new THREE.MeshPhysicalMaterial({ color: '#cfd6d8', metalness: 1, roughness: 0.03 }));
      glass.position.z = 0.02;
      frame.castShadow = true;
      const m = new THREE.Group();
      m.add(frame, glass);
      if (floor) {
        m.position.set(0, H / 2 + 0.01, -0.12);
        m.rotation.x = -0.08; // leaning against the wall
      } else {
        m.position.set(0, 1.45, -D / 2);
      }
      g.add(m);
      break;
    }
    case 'screen': {
      const panels = Math.max(2, Math.round(W / 0.42));
      const pw = W / panels;
      const glass = new THREE.MeshPhysicalMaterial({ color: '#f3efe6', roughness: 0.15, transmission: 0.85, thickness: 0.01 });
      for (let i = 0; i < panels; i++) {
        const panel = new THREE.Group();
        panel.add(box(pw - 0.01, H, 0.03, 0.008, main));
        panel.add(box(pw - 0.07, H - 0.07, 0.034, 0.004, glass));
        panel.position.set(-W / 2 + pw * (i + 0.5), H / 2, i % 2 ? 0.08 : 0);
        panel.rotation.y = i % 2 ? 0.35 : -0.35;
        g.add(panel);
      }
      break;
    }
    default:
      g.add(box(W, H, D, Math.min(W, H, D) * 0.1, main, 0, H / 2, 0));
  }
  return { group: g, lamps, onWall };
}

function kindMetal(p: SceneInput): boolean {
  return /brass|metal|steel|bronze/i.test(p.material ?? '');
}

// ── the scene ────────────────────────────────────────────────────────────────
export interface PieceScene {
  setColor(hex: string): void;
  setEvening(on: boolean): void;
  resetView(): void;
  /** Only draw while the viewer is on screen. */
  setRunning(on: boolean): void;
  resize(): void;
  dispose(): void;
}

export function createPieceScene(canvas: HTMLCanvasElement, input: SceneInput, onFirstFrame?: () => void): PieceScene {
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: false });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  renderer.toneMapping = THREE.NeutralToneMapping; // keeps the finish colors true (ACES washes dark colors out)
  renderer.outputColorSpace = THREE.SRGBColorSpace;

  const scene = new THREE.Scene();
  const pmrem = new THREE.PMREMGenerator(renderer);
  const envMap = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  scene.environment = envMap;

  const main = mainMaterial(input.material, input.hex);
  const target = new THREE.Color(input.hex);
  const { group, lamps, onWall } = build(input, main);
  scene.add(group);

  // Where the piece stands: its back against the wall.
  const bounds = new THREE.Box3().setFromObject(group);
  const wallZ = onWall ? bounds.min.z : bounds.min.z - 0.03;
  group.position.y -= Math.min(0, bounds.min.y);

  // The room corner: an oak floor and a plaster wall.
  const floorMat = new THREE.MeshStandardMaterial({ color: '#d6c6ae', roughness: 0.8, bumpMap: noiseTexture(40), bumpScale: 0.6 });
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(14, 14), floorMat);
  floor.rotation.x = -Math.PI / 2;
  floor.position.z = wallZ + 7;
  floor.receiveShadow = true;
  const wallMat = new THREE.MeshStandardMaterial({ color: '#ebe4d9', roughness: 0.95, bumpMap: noiseTexture(20), bumpScale: 0.8 });
  const wall = new THREE.Mesh(new THREE.PlaneGeometry(14, 6), wallMat);
  wall.position.set(0, 3, wallZ);
  wall.receiveShadow = true;
  scene.add(floor, wall);

  const hemi = new THREE.HemisphereLight('#fff8ee', '#b9a88f', 0.6);
  const sun = new THREE.DirectionalLight('#fff3e0', 2.0);
  sun.position.set(3.5, 5, 4);
  sun.castShadow = true;
  sun.shadow.mapSize.set(2048, 2048);
  sun.shadow.radius = 6;
  sun.shadow.bias = -0.0004;
  const s = 4;
  Object.assign(sun.shadow.camera, { left: -s, right: s, top: s, bottom: -s, near: 0.5, far: 20 });
  scene.add(hemi, sun);

  // Camera framing the whole piece.
  const box = new THREE.Box3().setFromObject(group);
  const size = box.getSize(new THREE.Vector3());
  const center = box.getCenter(new THREE.Vector3());
  const camera = new THREE.PerspectiveCamera(35, 1, 0.05, 60);
  const distance = Math.max(size.x, size.y, size.z * 0.8) * 1.55 + 1.1;
  const home = new THREE.Vector3(center.x + distance * 0.55, center.y + distance * 0.32, center.z + distance * 0.85);
  camera.position.copy(home);

  const controls = new OrbitControls(camera, canvas);
  controls.target.copy(center);
  controls.enableDamping = true;
  controls.dampingFactor = 0.08;
  controls.enablePan = false;
  controls.minDistance = Math.max(0.6, distance * 0.35);
  controls.maxDistance = distance * 1.8;
  controls.maxPolarAngle = Math.PI / 2 - 0.04; // never under the floor
  controls.minAzimuthAngle = -Math.PI / 2 + 0.15; // never behind the wall
  controls.maxAzimuthAngle = Math.PI / 2 - 0.15;
  controls.autoRotate = true;
  controls.autoRotateSpeed = 0.9;
  let autoTurn = 1;
  controls.addEventListener('start', () => (controls.autoRotate = false));

  let evening = false;
  let glow = 0; // 0 = day, 1 = evening (animated)
  const day = { hemi: 0.6, sun: 2.0, bg: new THREE.Color('#ebe4d9') };
  const night = { hemi: 0.12, sun: 0.15, bg: new THREE.Color('#3a2f27') };

  function resize(): void {
    const w = canvas.clientWidth, h = canvas.clientHeight;
    if (!w || !h) return;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }
  resize();

  let first = true;
  let running = false;
  function frame(): void {
    // Smoothly reach the chosen color and the day/evening light.
    main.color.lerp(target, 0.12);
    if (main.sheen > 0) main.sheenColor.copy(main.color).offsetHSL(0, 0, 0.06);
    glow += ((evening ? 1 : 0) - glow) * 0.06;
    hemi.intensity = THREE.MathUtils.lerp(day.hemi, night.hemi, glow);
    sun.intensity = THREE.MathUtils.lerp(day.sun, night.sun, glow);
    scene.environmentIntensity = THREE.MathUtils.lerp(0.55, 0.12, glow);
    wallMat.color.copy(day.bg).lerp(night.bg, glow * 0.6);
    for (const l of lamps) {
      l.light.intensity = glow * 4;
      l.shade.emissiveIntensity = 0.2 + glow * 1.6;
    }
    if (controls.autoRotate) {
      const az = controls.getAzimuthalAngle();
      if (az > 0.7) autoTurn = -1;
      if (az < -0.7) autoTurn = 1;
      controls.autoRotateSpeed = 0.9 * autoTurn;
    }
    controls.update();
    renderer.render(scene, camera);
    if (first) {
      first = false;
      onFirstFrame?.();
    }
  }

  frame(); // draw the first picture at once (the animation timer can be slow to start)

  return {
    setColor(hex) {
      target.set(hex);
      if (!running) {
        main.color.copy(target); // no animation running: jump to the color and draw once
        frame();
      }
    },
    setEvening(on) {
      evening = on;
      if (!running) {
        glow = on ? 1 : 0;
        frame();
      }
    },
    resetView() {
      camera.position.copy(home);
      controls.target.copy(center);
      controls.autoRotate = true;
    },
    setRunning(on) {
      running = on;
      renderer.setAnimationLoop(on ? frame : null);
    },
    resize,
    dispose() {
      renderer.setAnimationLoop(null);
      controls.dispose();
      scene.traverse((o) => {
        if (o instanceof THREE.Mesh) {
          o.geometry.dispose();
          const mats = Array.isArray(o.material) ? o.material : [o.material];
          mats.forEach((m) => {
            Object.values(m).forEach((v) => v instanceof THREE.Texture && v.dispose());
            m.dispose();
          });
        }
      });
      envMap.dispose();
      pmrem.dispose();
      renderer.dispose();
    },
  };
}
