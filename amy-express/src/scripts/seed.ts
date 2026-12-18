/**
 * Demo data: 4 ateliers, 5 categories, 16 pieces, 4 designers and 9 Discover looks, so the site is not empty.
 *
 *   npm run seed            add (or refresh) the demo data — safe to run many times
 *   npm run seed -- --remove  delete everything this script created
 *
 * The demo ateliers and designers have no Firebase login (nobody can sign in as them);
 * they only exist so the shop and the Designers page have something to show.
 */
import type { Types } from "mongoose";
import { connectDatabase, disconnectDatabase } from "../config/db.js";
import { env } from "../config/env.js";
import { CategoryModel, ProductModel } from "../modules/catalog/catalog.model.js";
import { DesignModel, FavoriteModel } from "../modules/inspiration/design.model.js";
import { UserModel } from "../modules/users/user.model.js";

const CATEGORIES = [
  { slug: "seating", name: "Seating" },
  { slug: "tables", name: "Tables" },
  { slug: "storage", name: "Storage" },
  { slug: "lighting", name: "Lighting" },
  { slug: "decor", name: "Decor" },
];

const ATELIERS = [
  { key: "nord", shopName: "Atelier Nord", city: "Tunis", description: "Solid oak and wool, shaped by hand in a small workshop by the sea." },
  { key: "pietra", shopName: "Casa Pietra", city: "Sousse", description: "Stone tables and objects cut from travertine and local marble." },
  { key: "ferrand", shopName: "Ferrand & Fils", city: "Sfax", description: "Cabinet makers for three generations: walnut, leather and brass." },
  { key: "lumen", shopName: "Lumen & Co.", city: "Nabeul", description: "Lamps in hand-blown glass, brass and ceramic." },
];

const DESIGNERS = [
  {
    key: "selma", name: "Selma Gharbi", studioName: "Studio Gharbi", city: "Tunis", rate: 150,
    specialties: ["Classic", "Art Deco"],
    bio: "Calm, layered apartments that pair restored period details with contemporary craft — homes that feel collected over time, never bought in one go.",
    portfolio: [
      { title: "Lafayette apartment", description: "Living · Classic · 2025" },
      { title: "A library in green", description: "Workspace · Art Deco · 2025" },
      { title: "Marsa loft kitchen", description: "Kitchen · Modern · 2024" },
      { title: "Alcove bedroom", description: "Bedroom · Classic · 2024" },
    ],
  },
  {
    key: "yassine", name: "Yassine Trabelsi", studioName: "Atelier YT", city: "Sousse", rate: 120,
    specialties: ["Scandinavian", "Modern"],
    bio: "Light, pared-back rooms in oak, wool and linen, built around daily rituals.",
    portfolio: [
      { title: "House by the sea", description: "Living · Scandinavian · 2025" },
      { title: "Oak kitchen", description: "Kitchen · Modern · 2024" },
      { title: "Children's room", description: "Bedroom · Scandinavian · 2024" },
    ],
  },
  {
    key: "ines", name: "Inès Ben Salem", studioName: "Maison Blanche Studio", city: "Hammamet", rate: 180,
    specialties: ["Mediterranean", "Modern"],
    bio: "Sun-washed stone, plaster and clay — homes that open to the outside.",
    portfolio: [
      { title: "Patio house", description: "Living · Mediterranean · 2025" },
      { title: "Stone bathroom", description: "Bathroom · Mediterranean · 2025" },
      { title: "Terrace dining", description: "Dining · Modern · 2024" },
    ],
  },
  {
    key: "karim", name: "Karim Haddad", studioName: "Haddad Interiors", city: "Tunis", rate: 160,
    specialties: ["Modern", "Art Deco"],
    bio: "Graphic, confident interiors with lacquer, brass and deep colour.",
    portfolio: [
      { title: "Brass and lacquer bar", description: "Living · Art Deco · 2025" },
      { title: "Penthouse study", description: "Workspace · Modern · 2024" },
      { title: "Velvet dining room", description: "Dining · Art Deco · 2024" },
    ],
  },
];

type Piece = {
  atelier: string; category: string; name: string; price: number; stock: number;
  style: string; material: string; color: string; size: [number, number, number]; description: string;
};

// size = [width, height, depth] in cm · price in TND
const PIECES: Piece[] = [
  { atelier: "nord", category: "seating", name: "Lune lounge chair", price: 2480, stock: 12, style: "Modern", material: "Bouclé & wool", color: "Bone", size: [78, 74, 82], description: "A generous, low-slung chair upholstered in wool bouclé on a hand-shaped base of solid oak. Made to order in twelve numbered editions each season." },
  { atelier: "ferrand", category: "seating", name: "Velours club armchair", price: 3600, stock: 4, style: "Art Deco", material: "Leather", color: "Walnut", size: [86, 78, 88], description: "A deep club armchair in cognac leather with a curved walnut back. Every seam is stitched by hand." },
  { atelier: "pietra", category: "seating", name: "Arc three-seat sofa", price: 6900, stock: 3, style: "Modern", material: "Bouclé & wool", color: "Sand", size: [240, 72, 98], description: "A long, curved sofa in sand wool, resting on a low plinth. Feather-wrapped cushions keep their shape for years." },
  { atelier: "nord", category: "seating", name: "Nord dining chair", price: 690, stock: 40, style: "Scandinavian", material: "Solid wood", color: "Clay", size: [48, 80, 52], description: "A light oak dining chair with a woven paper-cord seat. Comfortable for long dinners." },
  { atelier: "lumen", category: "seating", name: "Rotin accent chair", price: 1250, stock: 10, style: "Mediterranean", material: "Solid wood", color: "Bone", size: [66, 76, 70], description: "Hand-woven rattan on a beech frame — light enough to move from the terrace to the living room." },
  { atelier: "ferrand", category: "seating", name: "Cuir chaise longue", price: 5400, stock: 2, style: "Classic", material: "Leather", color: "Moss", size: [62, 84, 160], description: "A reading chaise in deep green leather on a polished brass frame." },
  { atelier: "pietra", category: "seating", name: "Laine ottoman", price: 940, stock: 18, style: "Modern", material: "Bouclé & wool", color: "Sand", size: [60, 42, 60], description: "A round wool ottoman, firm enough to sit on, soft enough for your feet." },
  { atelier: "pietra", category: "tables", name: "Strata coffee table", price: 3150, stock: 2, style: "Modern", material: "Stone", color: "Sand", size: [120, 34, 70], description: "Honed travertine in thick layers, each one cut and fitted by hand." },
  { atelier: "nord", category: "tables", name: "Table Nord", price: 4200, stock: 5, style: "Scandinavian", material: "Solid wood", color: "Clay", size: [200, 75, 95], description: "A solid oak dining table for eight, with rounded corners and an oiled finish." },
  { atelier: "ferrand", category: "tables", name: "Laiton side table", price: 1180, stock: 9, style: "Art Deco", material: "Brass", color: "Walnut", size: [45, 55, 45], description: "A walnut top on three brushed brass legs." },
  { atelier: "ferrand", category: "storage", name: "Ferrand sideboard", price: 4200, stock: 3, style: "Classic", material: "Solid wood", color: "Walnut", size: [180, 78, 48], description: "A long walnut sideboard with fluted doors and soft-closing drawers." },
  { atelier: "nord", category: "storage", name: "Lin daybed", price: 3980, stock: 4, style: "Scandinavian", material: "Solid wood", color: "Bone", size: [200, 40, 90], description: "An oak daybed with a linen mattress and hidden drawers underneath." },
  { atelier: "lumen", category: "lighting", name: "Alba pendant", price: 1190, stock: 20, style: "Modern", material: "Brass", color: "Ink", size: [45, 30, 45], description: "Hand-blown opal glass under a brushed brass cap. Warm, soft light." },
  { atelier: "lumen", category: "lighting", name: "Dune table lamp", price: 640, stock: 25, style: "Mediterranean", material: "Stone", color: "Sand", size: [28, 48, 28], description: "A ceramic base glazed in sand with a pleated linen shade." },
  { atelier: "pietra", category: "decor", name: "Travertine bowl", price: 290, stock: 30, style: "Modern", material: "Stone", color: "Bone", size: [36, 12, 36], description: "A wide, shallow bowl carved from one block of travertine." },
  { atelier: "lumen", category: "decor", name: "Ombre vase", price: 220, stock: 35, style: "Mediterranean", material: "Stone", color: "Clay", size: [18, 40, 18], description: "A tall ceramic vase in clay red, glazed only on the inside." },
];

// Rooms "composed" by the demo designers for the Discover page, with the pieces you can buy from them.
const LOOKS = [
  { designer: "selma", title: "The quiet reading corner", room: "living", style: "Classic", pieces: ["Lune lounge chair", "Strata coffee table", "Alba pendant", "Laine ottoman"], description: "A low chair turned toward the window, a stone table for the evening glass, and light that falls only where it is needed. The palette stays within bone, walnut and brass so that the mouldings remain the main event." },
  { designer: "yassine", title: "Oak and linen bedroom", room: "bedroom", style: "Scandinavian", pieces: ["Lin daybed", "Dune table lamp", "Nord dining chair"], description: "Pale oak, washed linen and nothing else on the walls: a bedroom made for slow mornings." },
  { designer: "selma", title: "A library in green and brass", room: "workspace", style: "Art Deco", pieces: ["Cuir chaise longue", "Laiton side table", "Alba pendant"], description: "Deep green leather, brushed brass and walnut shelves — a study that feels like a private club." },
  { designer: "ines", title: "The travertine dining room", room: "dining", style: "Modern", pieces: ["Table Nord", "Nord dining chair", "Travertine bowl"], description: "One long oak table, eight light chairs and a single stone bowl in the middle." },
  { designer: "yassine", title: "Walnut and smoke", room: "living", style: "Modern", pieces: ["Arc three-seat sofa", "Ferrand sideboard", "Laiton side table"], description: "A curved sofa in sand wool against a long walnut sideboard: warm, calm, grown-up." },
  { designer: "ines", title: "An evening kitchen", room: "kitchen", style: "Mediterranean", pieces: ["Rotin accent chair", "Ombre vase", "Dune table lamp"], description: "Clay, rattan and soft lamplight for long dinners that move from the kitchen to the terrace." },
  { designer: "karim", title: "Bath in honed stone", room: "bathroom", style: "Modern", pieces: ["Travertine bowl", "Ombre vase"], description: "Honed stone everywhere, a single clay vase, and light from one high window." },
  { designer: "ines", title: "The linen guest room", room: "bedroom", style: "Classic", pieces: ["Lin daybed", "Laine ottoman", "Dune table lamp"], description: "A guest room that feels like a small hotel: linen, wool and a lamp on each side." },
  { designer: "karim", title: "Salon with alcove", room: "living", style: "Art Deco", pieces: ["Velours club armchair", "Laiton side table", "Alba pendant"], description: "A cognac club chair tucked into an arched alcove, lit by one opal pendant." },
];

const firebaseUid = (key: string) => `demo-atelier-${key}`;
const designerUid = (key: string) => `demo-designer-${key}`;

async function seed() {
  const categoryIds = new Map<string, Types.ObjectId>();
  for (const c of CATEGORIES) {
    const doc = await CategoryModel.findOneAndUpdate({ slug: c.slug }, c, { upsert: true, returnDocument: "after" });
    categoryIds.set(c.slug, doc._id);
  }

  const atelierIds = new Map<string, Types.ObjectId>();
  for (const a of ATELIERS) {
    const doc = await UserModel.findOneAndUpdate(
      { firebaseUid: firebaseUid(a.key) },
      {
        firebaseUid: firebaseUid(a.key),
        email: `${a.key}@demo.amy.test`,
        name: a.shopName,
        role: "atelier",
        status: "active",
        atelierProfile: { shopName: a.shopName, city: a.city, description: a.description },
      },
      { upsert: true, returnDocument: "after" },
    );
    atelierIds.set(a.key, doc._id);
  }

  const productIds = new Map<string, Types.ObjectId>();
  for (const p of PIECES) {
    const atelier = atelierIds.get(p.atelier)!;
    const product = await ProductModel.findOneAndUpdate(
      { atelier, name: p.name },
      {
        atelier,
        category: categoryIds.get(p.category),
        name: p.name,
        description: p.description,
        priceCents: p.price * 100,
        currency: env.currency,
        stock: p.stock,
        style: p.style,
        material: p.material,
        color: p.color,
        dimensionsCm: { width: p.size[0], height: p.size[1], depth: p.size[2] },
        status: "active",
      },
      { upsert: true, returnDocument: "after" },
    );
    productIds.set(p.name, product._id);
  }
  const designerIds = new Map<string, Types.ObjectId>();
  for (const d of DESIGNERS) {
    const designer = await UserModel.findOneAndUpdate(
      { firebaseUid: designerUid(d.key) },
      {
        firebaseUid: designerUid(d.key),
        email: `${d.key}@demo.amy.test`,
        name: d.name,
        role: "designer",
        status: "active",
        "designerProfile.studioName": d.studioName,
        "designerProfile.city": d.city,
        "designerProfile.bio": d.bio,
        "designerProfile.specialties": d.specialties,
        "designerProfile.hourlyRateCents": d.rate * 100,
        "designerProfile.portfolio": d.portfolio.map((p) => ({ ...p, imageUrls: [] })),
      },
      { upsert: true, returnDocument: "after" },
    );
    designerIds.set(d.key, designer._id);
  }
  for (const look of LOOKS) {
    const author = designerIds.get(look.designer)!;
    await DesignModel.findOneAndUpdate(
      { author, title: look.title },
      {
        author,
        title: look.title,
        description: look.description,
        room: look.room,
        style: look.style,
        imageUrls: [],
        products: look.pieces.map((name) => productIds.get(name)!),
        status: "published",
      },
      { upsert: true, returnDocument: "after" },
    );
  }
  console.log(
    `Demo data ready: ${CATEGORIES.length} categories, ${ATELIERS.length} ateliers, ${PIECES.length} pieces, ${DESIGNERS.length} designers, ${LOOKS.length} looks.`,
  );
}

async function remove() {
  const demoDesigners = await UserModel.find({ firebaseUid: { $in: DESIGNERS.map((d) => designerUid(d.key)) } }, { _id: 1 });
  const authorIds = demoDesigners.map((d) => d._id as Types.ObjectId);
  const looks = await DesignModel.find({ author: { $in: authorIds } }, { _id: 1 });
  const lookIds = looks.map((l) => l._id as Types.ObjectId);
  await FavoriteModel.deleteMany({ targetType: "design", targetId: { $in: lookIds } });
  await DesignModel.deleteMany({ _id: { $in: lookIds } });
  const designers = await UserModel.deleteMany({ firebaseUid: { $in: DESIGNERS.map((d) => designerUid(d.key)) } });
  const ateliers = await UserModel.find({ firebaseUid: { $in: ATELIERS.map((a) => firebaseUid(a.key)) } }, { _id: 1 });
  const ids = ateliers.map((a) => a._id as Types.ObjectId);
  const products = await ProductModel.deleteMany({ atelier: { $in: ids } });
  await UserModel.deleteMany({ _id: { $in: ids } });
  // Categories are kept if real products use them.
  let categories = 0;
  for (const c of CATEGORIES) {
    const cat = await CategoryModel.findOne({ slug: c.slug });
    if (cat && !(await ProductModel.exists({ category: cat._id }))) {
      await cat.deleteOne();
      categories++;
    }
  }
  console.log(
    `Removed ${products.deletedCount} pieces, ${ateliers.length} ateliers, ${designers.deletedCount} designers, ${looks.length} looks, ${categories} categories.`,
  );
}

await connectDatabase();
try {
  await (process.argv.includes("--remove") ? remove() : seed());
} finally {
  await disconnectDatabase();
}
