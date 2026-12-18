// The drawing of Tunisia and its crafts, for the craft map.
// Points are [longitude, latitude]; project() turns them into SVG coordinates.

const LON0 = 7.15;
const LAT0 = 37.55;
const SCALE = 100;
const COS = Math.cos((34 * Math.PI) / 180); // squeezes longitudes at Tunisia's latitude

export const MAP_W = Math.round((11.85 - LON0) * SCALE * COS);
export const MAP_H = Math.round((LAT0 - 30.05) * SCALE);

export function project([lon, lat]: readonly [number, number]): { x: number; y: number } {
  return { x: +((lon - LON0) * SCALE * COS).toFixed(1), y: +((LAT0 - lat) * SCALE).toFixed(1) };
}

function path(points: readonly (readonly [number, number])[]): string {
  return points.map((p, i) => `${i ? 'L' : 'M'}${project(p).x} ${project(p).y}`).join(' ') + ' Z';
}

// A simplified outline, clockwise from Tabarka.
const MAINLAND: [number, number][] = [
  [8.6, 36.94], [8.76, 36.96], [9.2, 37.23], [9.62, 37.25], [9.87, 37.33], [10.12, 37.24], [10.22, 37.13],
  [10.18, 36.98], [10.33, 36.88], [10.28, 36.79], [10.38, 36.71], [10.53, 36.77], [10.62, 36.87], [10.86, 37.03],
  [11.06, 37.08], [11.11, 36.87], [10.97, 36.67], [10.76, 36.46], [10.56, 36.38], [10.47, 36.12], [10.6, 35.88],
  [10.79, 35.78], [11.05, 35.62], [11.07, 35.48], [11.13, 35.24], [11.02, 35.05], [10.88, 34.86], [10.73, 34.69],
  [10.48, 34.5], [10.1, 34.3], [10.02, 34.12], [10.12, 33.88], [10.42, 33.67], [10.72, 33.6], [10.95, 33.55],
  [11.12, 33.36], [11.35, 33.2], [11.56, 33.17], [11.47, 32.62], [11.53, 32.4], [11.1, 32.18], [10.78, 31.98],
  [10.32, 31.72], [10.1, 31.4], [10.24, 30.9], [9.88, 30.36], [9.53, 30.24], [9.27, 30.75], [9.05, 32.08],
  [8.33, 32.53], [8.1, 32.85], [7.76, 33.2], [7.53, 33.6], [7.53, 34.1], [8.25, 34.64], [8.28, 35.04],
  [8.42, 35.24], [8.3, 35.72], [8.38, 36.2], [8.2, 36.5], [8.44, 36.66], [8.6, 36.94],
];
const DJERBA: [number, number][] = [
  [10.76, 33.88], [10.93, 33.9], [11.05, 33.83], [11.07, 33.7], [10.93, 33.63], [10.74, 33.7], [10.72, 33.8],
];
const KERKENNAH: [number, number][] = [[11.02, 34.62], [11.1, 34.66], [11.2, 34.74], [11.32, 34.82], [11.27, 34.86], [11.16, 34.8], [11.06, 34.72], [10.98, 34.66]];

export const LAND = [MAINLAND, DJERBA, KERKENNAH].map(path);

// The salt lakes of the south, drawn as soft shapes.
export const CHOTTS = [
  path([[7.95, 33.95], [8.4, 34.02], [8.95, 33.9], [9.2, 33.72], [8.7, 33.62], [8.15, 33.7]]),
  path([[8.9, 34.15], [9.45, 34.08], [9.7, 33.98], [9.3, 33.94], [8.95, 34.05]]),
];

export interface Craft {
  id: string;
  place: string;
  craft: string;
  at: [number, number];
  story: string;
  /** Words to look for in the shop. */
  search: string;
  /** Which side the label goes. */
  side?: 'left' | 'right';
}

export const CRAFTS: Craft[] = [
  {
    id: 'sejnane', place: 'Sejnane', craft: 'Hand-shaped pottery', at: [9.24, 37.06], side: 'left', search: 'plaster',
    story: 'In the hills above Bizerte, women shape clay by hand, without a wheel, and paint it with earth and plant dyes — a craft listed by UNESCO since 2018. Each figure and bowl is passed from mother to daughter.',
  },
  {
    id: 'tabarka', place: 'Tabarka', craft: 'Cork & red coral', at: [8.76, 36.95], side: 'left', search: 'oak',
    story: 'Between the cork-oak forests of Kroumirie and the sea, Tabarka works cork into stools, boxes and panels, and polishes the red coral that gave the coast its name.',
  },
  {
    id: 'tunis', place: 'Tunis medina', craft: 'Brass & copper', at: [10.17, 36.8], side: 'left', search: 'brass',
    story: 'In the souks around the Zitouna mosque, chiselers hammer brass and copper into trays, lanterns and mirror frames — the same street, the same tools, for centuries.',
  },
  {
    id: 'nabeul', place: 'Nabeul', craft: 'Ceramics & carved stone', at: [10.74, 36.45], search: 'stone',
    story: 'The capital of Tunisian pottery: glazed tiles, green-and-yellow plates and great jars. Next door, the stone carvers of Dar Chaabane cut fountains and columns from soft local stone.',
  },
  {
    id: 'kairouan', place: 'Kairouan', craft: 'Knotted carpets', at: [10.1, 35.68], side: 'left', search: 'wool',
    story: 'The holy city is also the city of carpets: the knotted zarbia in deep reds and naturals, counted knot by knot on vertical looms, often over months.',
  },
  {
    id: 'mahdia', place: 'Mahdia', craft: 'Silk weaving', at: [11.06, 35.5], search: 'velvet',
    story: 'Weavers here still work silk and gold thread on wooden hand looms, for wedding garments and fine fabrics with their own geometric patterns.',
  },
  {
    id: 'sfax', place: 'Sfax', craft: 'Olive wood', at: [10.76, 34.74], side: 'left', search: 'wood',
    story: 'The olive groves around Sfax are among the largest in the world. Old trees that no longer bear fruit become bowls, boards and furniture with their famous swirling grain.',
  },
  {
    id: 'gafsa', place: 'Gafsa', craft: 'Woven kilims', at: [8.78, 34.42], side: 'left', search: 'wool',
    story: 'Flat-woven blankets and kilims with bright figures — camels, birds, palms — woven by the families of the oasis on simple ground looms.',
  },
  {
    id: 'tozeur', place: 'Tozeur', craft: 'Brick patterns & palm', at: [8.13, 33.92], side: 'left', search: 'linen',
    story: 'Old Tozeur is built with sand-coloured bricks laid in raised patterns. The date palms give fibre for baskets, mats and woven seats.',
  },
  {
    id: 'djerba', place: 'Guellala, Djerba', craft: 'Island pottery', at: [10.86, 33.73], search: 'travertin',
    story: 'On the island of Djerba, the potters of Guellala dig their clay underground and fire it in half-buried kilns. Great white-washed jars, made to keep water cool.',
  },
];

/** Where the cities that ateliers and designers type are (lower case, no accents). */
const CITIES: Record<string, [number, number]> = {
  tunis: [10.18, 36.81], 'la marsa': [10.32, 36.88], carthage: [10.33, 36.85], 'sidi bou said': [10.35, 36.87],
  ariana: [10.19, 36.86], 'ben arous': [10.22, 36.75], 'la goulette': [10.3, 36.82], bizerte: [9.87, 37.27],
  nabeul: [10.74, 36.45], hammamet: [10.6, 36.4], sousse: [10.64, 35.83], monastir: [10.83, 35.77],
  mahdia: [11.06, 35.5], kairouan: [10.1, 35.68], sfax: [10.76, 34.74], gabes: [10.1, 33.88], djerba: [10.86, 33.81],
  'houmt souk': [10.86, 33.87], medenine: [10.5, 33.35], tozeur: [8.13, 33.92], gafsa: [8.78, 34.42],
  kasserine: [8.84, 35.17], beja: [9.18, 36.73], jendouba: [8.78, 36.5], tabarka: [8.76, 36.95], 'el kef': [8.71, 36.17],
  kef: [8.71, 36.17], zaghouan: [10.14, 36.4], siliana: [9.37, 36.08], 'sidi bouzid': [9.48, 35.04], tataouine: [10.45, 32.93],
  kebili: [8.97, 33.7], douz: [9.02, 33.46], 'el jem': [10.71, 35.3], sejnane: [9.24, 37.06], manouba: [10.1, 36.81],
};

export function cityPoint(city?: string): [number, number] | null {
  if (!city) return null;
  const key = city.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z ]/g, ' ').replace(/\s+/g, ' ').trim();
  return CITIES[key] ?? CITIES[key.split(' ')[0]] ?? null;
}
