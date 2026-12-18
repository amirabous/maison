import mongoose from "mongoose";
import request from "supertest";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createApp } from "../src/app.js";
import { connectDatabase, disconnectDatabase } from "../src/config/db.js";
import { setTokenVerifier } from "../src/config/firebase.js";

// Instead of real Google logins, a test token looks like "test:<uid>:<email>".
setTokenVerifier(async (token) => {
  const [prefix, uid, email] = token.split(":");
  if (prefix !== "test" || !uid) throw new Error("bad token");
  return { uid, email, emailVerified: true };
});

const app = createApp();
const as = (uid: string) => ({ Authorization: `Bearer test:${uid}:${uid}@test.amy` });
const ADMIN = { Authorization: "Bearer test:admin:admin@test.amy" };
const CLIENT = as("client1");
const CLIENT2 = as("client2");
const ATELIER = as("atelier1");
const DESIGNER = as("designer1");

const address = {
  fullName: "Test Client",
  phone: "+216 20 000 000",
  line1: "1 Rue de Test",
  city: "Tunis",
  country: "Tunisia",
};

let atelierId: string;
let designerId: string;
let categoryId: string;
let productId: string;
let orderId: string;
let projectId: string;

beforeAll(async () => {
  await connectDatabase("amy_test");
  await mongoose.connection.dropDatabase(); // start from an empty test database
  await Promise.all(Object.values(mongoose.models).map((m) => m.syncIndexes()));
});

afterAll(async () => {
  await mongoose.connection.dropDatabase();
  await disconnectDatabase();
});

describe("health & login checks", () => {
  it("health says UP with the database connected", async () => {
    const res = await request(app).get("/api/v1/health");
    expect(res.body).toMatchObject({ status: "UP", database: "UP", message: "Welcome to Amy" });
  });

  it("refuses requests without a token (401)", async () => {
    const res = await request(app).get("/api/v1/users/me");
    expect(res.status).toBe(401);
    expect(res.body.error.code).toBe("UNAUTHORIZED");
  });

  it("refuses a fake token (401)", async () => {
    const res = await request(app).get("/api/v1/users/me").set("Authorization", "Bearer nonsense");
    expect(res.status).toBe(401);
  });

  it("asks to register first (403 NOT_REGISTERED)", async () => {
    const res = await request(app).get("/api/v1/users/me").set(CLIENT);
    expect(res.status).toBe(403);
    expect(res.body.error.code).toBe("NOT_REGISTERED");
  });

  it("unknown URL gives a JSON 404", async () => {
    const res = await request(app).get("/api/v1/nothing-here");
    expect(res.status).toBe(404);
  });
});

describe("registration & admin approval", () => {
  it("nobody can register as admin directly", async () => {
    const res = await request(app).post("/api/v1/users/register").set(CLIENT).send({ name: "Hacker", role: "admin" });
    expect(res.status).toBe(400);
  });

  it("emails in ADMIN_EMAILS become admin", async () => {
    const res = await request(app).post("/api/v1/users/register").set(ADMIN).send({ name: "Boss" });
    expect(res.status).toBe(201);
    expect(res.body).toMatchObject({ role: "admin", status: "active" });
  });

  it("clients are active at once; designers and ateliers wait for approval", async () => {
    const client = await request(app).post("/api/v1/users/register").set(CLIENT).send({ name: "Client One" });
    expect(client.body).toMatchObject({ role: "client", status: "active" });
    await request(app).post("/api/v1/users/register").set(CLIENT2).send({ name: "Client Two" }).expect(201);

    const atelier = await request(app)
      .post("/api/v1/users/register")
      .set(ATELIER)
      .send({ name: "Atelier Bois", role: "atelier", atelierProfile: { shopName: "Bois & Co", city: "Sfax" } });
    expect(atelier.body).toMatchObject({ role: "atelier", status: "pending" });
    atelierId = atelier.body.id;

    const designer = await request(app)
      .post("/api/v1/users/register")
      .set(DESIGNER)
      .send({ name: "Dina Designer", role: "designer", designerProfile: { city: "Tunis", specialties: ["boho"] } });
    expect(designer.body).toMatchObject({ role: "designer", status: "pending" });
    designerId = designer.body.id;
  });

  it("registering twice is refused (409)", async () => {
    await request(app).post("/api/v1/users/register").set(CLIENT).send({ name: "Again" }).expect(409);
  });

  it("a pending atelier cannot sell yet", async () => {
    const res = await request(app).post("/api/v1/products").set(ATELIER).send({});
    expect(res.status).toBe(403);
  });

  it("a client cannot open the admin area", async () => {
    await request(app).get("/api/v1/admin/approvals").set(CLIENT).expect(403);
  });

  it("admin sees and approves the waiting accounts", async () => {
    const waiting = await request(app).get("/api/v1/admin/approvals").set(ADMIN).expect(200);
    expect(waiting.body.map((u: { id: string }) => u.id).sort()).toEqual([atelierId, designerId].sort());
    await request(app).post(`/api/v1/admin/users/${atelierId}/approve`).set(ADMIN).expect(200);
    const designer = await request(app).post(`/api/v1/admin/users/${designerId}/approve`).set(ADMIN).expect(200);
    expect(designer.body.status).toBe("active");
  });

  it("approved designers appear in the public list", async () => {
    const res = await request(app).get("/api/v1/designers?city=tunis").expect(200);
    expect(res.body.total).toBe(1);
    expect(res.body.items[0].email).toBeUndefined(); // private data is not public
  });
});

describe("shop: catalog, cart, checkout, delivery, reviews", () => {
  it("admin creates a category, the atelier adds a product", async () => {
    const category = await request(app)
      .post("/api/v1/categories")
      .set(ADMIN)
      .send({ name: "Sofas", slug: "sofas" })
      .expect(201);
    categoryId = category.body._id;

    const product = await request(app)
      .post("/api/v1/products")
      .set(ATELIER)
      .send({ category: categoryId, name: "Velvet Sofa", priceCents: 150000, stock: 2, material: "velvet" })
      .expect(201);
    productId = product.body._id;
    expect(product.body.currency).toBe("TND");
  });

  it("search finds pieces by their material too; the delivery price list is public", async () => {
    expect((await request(app).get("/api/v1/products?q=velv").expect(200)).body.total).toBe(1);
    expect((await request(app).get("/api/v1/products?q=marble").expect(200)).body.total).toBe(0);
    const rates = await request(app).get("/api/v1/orders/delivery-rates").expect(200);
    expect(rates.body.methods.find((m: { key: string }) => m.key === "standard").perAtelier.tunisia).toBe(3500);
  });

  it("the shop filters by price and material", async () => {
    const cheap = await request(app).get("/api/v1/products?maxPrice=1000").expect(200);
    expect(cheap.body.total).toBe(0);
    const velvet = await request(app).get("/api/v1/products?material=Velvet").expect(200);
    expect(velvet.body.total).toBe(1);
  });

  it("another atelier's product looks like it does not exist (404)", async () => {
    await request(app).patch(`/api/v1/products/${productId}`).set(DESIGNER).send({ stock: 99 }).expect(403);
  });

  it("cannot put more in the cart than the stock", async () => {
    await request(app).post("/api/v1/cart/items").set(CLIENT).send({ productId, quantity: 3 }).expect(400);
    const cart = await request(app).post("/api/v1/cart/items").set(CLIENT).send({ productId, quantity: 2 }).expect(200);
    expect(cart.body).toMatchObject({ totalCents: 300000, canCheckout: true });
  });

  it("an edit keeps the fields it did not send", async () => {
    const edited = await request(app).patch(`/api/v1/products/${productId}`).set(ATELIER).send({ stock: 2 }).expect(200);
    expect(edited.body).toMatchObject({ material: "velvet", name: "Velvet Sofa", stock: 2 });
  });

  it("delivery: priced by method, country, extras and promo code", async () => {
    // 3 000 TND of pieces: standard delivery in Tunisia is free from 3 000 TND.
    const options = await request(app).get("/api/v1/orders/delivery-options?country=Tunisia").set(CLIENT).expect(200);
    expect(options.body.methods.find((m: { key: string }) => m.key === "standard").priceCents).toBe(0);
    expect(options.body.methods.find((m: { key: string }) => m.key === "express").priceCents).toBe(9000);

    const q = (body: object) => request(app).post("/api/v1/orders/quote").set(CLIENT).send({ country: "Tunisia", ...body });
    expect((await q({ method: "express" }).expect(200)).body.totalCents).toBe(309000);
    // White-glove includes assembly; insurance is 1.5 % of the pieces; gift wrap 45 TND.
    const glove = (await q({ method: "white_glove", extras: ["assembly", "insurance", "gift_wrap"], giftMessage: "Happy new home" }).expect(200)).body;
    expect(glove).toMatchObject({ deliveryCents: 28000, extrasCents: 4500 + 4500, giftMessage: "Happy new home" });
    expect(glove.extras.find((e: { key: string }) => e.key === "assembly")).toMatchObject({ included: true, priceCents: 0 });
    // Promo codes
    expect((await q({ promoCode: "amy10" }).expect(200)).body).toMatchObject({ discountCents: 30000, totalCents: 270000 });
    await q({ promoCode: "NOPE" }).expect(400);
    // Not every method goes everywhere
    await q({ country: "France", method: "white_glove" }).expect(400);
    expect((await q({ country: "France", method: "standard" }).expect(200)).body.deliveryCents).toBe(22000);
    await q({ country: "Japan" }).expect(400);
  });

  it("a declined payment gives the stock back and keeps the cart", async () => {
    const res = await request(app)
      .post("/api/v1/orders/checkout")
      .set(CLIENT)
      .send({ shippingAddress: address, simulatePayment: "failure" });
    expect(res.status).toBe(402);
    expect(res.body.order.status).toBe("payment_failed");
    const product = await request(app).get(`/api/v1/products/${productId}`);
    expect(product.body.stock).toBe(2);
    const cart = await request(app).get("/api/v1/cart").set(CLIENT);
    expect(cart.body.items).toHaveLength(1);
  });

  it("a successful checkout reserves stock and empties the cart", async () => {
    const res = await request(app)
      .post("/api/v1/orders/checkout")
      .set(CLIENT)
      .send({ shippingAddress: address, delivery: { method: "express", extras: ["floor_protection"], slot: "morning" } });
    expect(res.status).toBe(201);
    expect(res.body).toMatchObject({
      status: "paid",
      subtotalCents: 300000,
      deliveryCents: 9000,
      extrasCents: 3000,
      totalCents: 312000,
      delivery: { method: "express", slotLabel: "Morning · 8–12" },
    });
    orderId = res.body._id;
    expect((await request(app).get(`/api/v1/products/${productId}`)).body.stock).toBe(0);
    expect((await request(app).get("/api/v1/cart").set(CLIENT)).body.items).toHaveLength(0);
  });

  it("another client cannot see this order (404)", async () => {
    await request(app).get(`/api/v1/orders/${orderId}`).set(CLIENT2).expect(404);
  });

  it("no review before delivery", async () => {
    await request(app)
      .post("/api/v1/reviews")
      .set(CLIENT)
      .send({ targetType: "product", targetId: productId, rating: 5 })
      .expect(403);
  });

  it("the atelier writes the workshop diary; the client sees it", async () => {
    const sales = await request(app).get("/api/v1/orders/sales").set(ATELIER).expect(200);
    const itemId = sales.body.items[0].items[0]._id;
    const diary = `/api/v1/orders/${orderId}/items/${itemId}/diary`;
    await request(app).post(diary).set(ATELIER).send({ step: "started" }).expect(400); // no photo, no words
    await request(app).post(diary).set(CLIENT).send({ step: "note", note: "Hi" }).expect(403);
    await request(app).post(diary).set(ATELIER).send({ step: "started", note: "The walnut is cut." }).expect(201);
    const mine = await request(app).get(`/api/v1/orders/${orderId}`).set(CLIENT).expect(200);
    expect(mine.body.items[0].diary).toMatchObject([{ step: "started", note: "The walnut is cut." }]);
  });

  it("the atelier ships then delivers; the order completes", async () => {
    const sales = await request(app).get("/api/v1/orders/sales").set(ATELIER).expect(200);
    const itemId = sales.body.items[0].items[0]._id;
    await request(app)
      .patch(`/api/v1/orders/${orderId}/items/${itemId}`)
      .set(ATELIER)
      .send({ status: "delivered" })
      .expect(400); // must ship first
    await request(app).patch(`/api/v1/orders/${orderId}/items/${itemId}`).set(ATELIER).send({ status: "shipped" }).expect(200);
    const done = await request(app)
      .patch(`/api/v1/orders/${orderId}/items/${itemId}`)
      .set(ATELIER)
      .send({ status: "delivered" })
      .expect(200);
    expect(done.body.status).toBe("completed");
  });

  it("after delivery the client can review; the product rating updates", async () => {
    await request(app)
      .post("/api/v1/reviews")
      .set(CLIENT)
      .send({ targetType: "product", targetId: productId, rating: 4, comment: "Lovely" })
      .expect(201);
    await request(app).patch(`/api/v1/products/${productId}`).set(ATELIER).send({ stock: 5 }).expect(200);
    const product = await request(app).get(`/api/v1/products/${productId}`);
    expect(product.body).toMatchObject({ ratingAvg: 4, ratingCount: 1 });
  });

  it("a paid order can be cancelled: refund + stock back", async () => {
    await request(app).post("/api/v1/cart/items").set(CLIENT2).send({ productId, quantity: 1 }).expect(200);
    const order = await request(app).post("/api/v1/orders/checkout").set(CLIENT2).send({ shippingAddress: address });
    expect((await request(app).get(`/api/v1/products/${productId}`)).body.stock).toBe(4);
    const cancelled = await request(app).post(`/api/v1/orders/${order.body._id}/cancel`).set(CLIENT2).expect(200);
    expect(cancelled.body.status).toBe("cancelled");
    expect((await request(app).get(`/api/v1/products/${productId}`)).body.stock).toBe(5);
  });
});

describe("design studio, appointments, favorites", () => {
  it("a client creates a project with a moodboard, expenses and a budget", async () => {
    const project = await request(app)
      .post("/api/v1/projects")
      .set(CLIENT)
      .send({ name: "Living room", room: "living-room", budgetCents: 500000 })
      .expect(201);
    projectId = project.body._id;

    await request(app)
      .put(`/api/v1/projects/${projectId}/moodboard`)
      .set(CLIENT)
      .send({
        items: [
          { type: "furniture", product: productId, x: 10, y: 20 },
          { type: "color", colorHex: "#C8A27A", label: "Sand" },
          { type: "note", text: "Warm and cosy" },
        ],
      })
      .expect(200);
    await request(app)
      .put(`/api/v1/projects/${projectId}/moodboard`)
      .set(CLIENT)
      .send({ items: [{ type: "color" }] })
      .expect(400); // a color needs colorHex

    await request(app)
      .post(`/api/v1/projects/${projectId}/expenses`)
      .set(CLIENT)
      .send({ label: "Paint", category: "paint", amountCents: 40000, paid: true })
      .expect(201);

    const budget = await request(app).get(`/api/v1/projects/${projectId}/budget`).set(CLIENT).expect(200);
    expect(budget.body).toMatchObject({
      budgetCents: 500000,
      spentCents: 40000,
      remainingCents: 460000,
      moodboardFurnitureCents: 150000,
    });
  });

  it("other people cannot open the project (404)", async () => {
    await request(app).get(`/api/v1/projects/${projectId}`).set(CLIENT2).expect(404);
    await request(app).get(`/api/v1/projects/${projectId}`).set(DESIGNER).expect(404);
  });

  it("booking: request → accept (designer can now read the project) → complete → review", async () => {
    const booking = await request(app)
      .post("/api/v1/appointments")
      .set(CLIENT)
      .send({ designer: designerId, project: projectId, startsAt: new Date(Date.now() + 86_400_000).toISOString() })
      .expect(201);
    const id = booking.body._id;

    await request(app).post(`/api/v1/appointments/${id}/accept`).set(CLIENT).expect(404); // clients can't accept
    await request(app).post(`/api/v1/appointments/${id}/accept`).set(DESIGNER).expect(200);
    const shared = await request(app).get(`/api/v1/projects/${projectId}`).set(DESIGNER).expect(200);
    expect(shared.body.moodboard).toHaveLength(3);
    await request(app).patch(`/api/v1/projects/${projectId}`).set(DESIGNER).send({ name: "Mine now" }).expect(404); // read only

    await request(app).post(`/api/v1/appointments/${id}/complete`).set(DESIGNER).expect(200);
    await request(app)
      .post("/api/v1/reviews")
      .set(CLIENT)
      .send({ targetType: "designer", targetId: designerId, rating: 5 })
      .expect(201);
    const designer = await request(app).get(`/api/v1/designers/${designerId}`).expect(200);
    expect(designer.body.designerProfile).toMatchObject({ ratingAvg: 5, ratingCount: 1 });
  });

  it("favorites: add twice, list once, remove", async () => {
    await request(app).put(`/api/v1/favorites/product/${productId}`).set(CLIENT).expect(204);
    await request(app).put(`/api/v1/favorites/product/${productId}`).set(CLIENT).expect(204);
    await request(app).put(`/api/v1/favorites/designer/${designerId}`).set(CLIENT).expect(204);
    const list = await request(app).get("/api/v1/favorites").set(CLIENT).expect(200);
    expect(list.body).toHaveLength(2);
    expect(list.body.every((f: { item: unknown }) => f.item)).toBe(true);
    await request(app).delete(`/api/v1/favorites/product/${productId}`).set(CLIENT).expect(204);
    expect((await request(app).get("/api/v1/favorites").set(CLIENT)).body).toHaveLength(1);
  });

  it("only the owner can remove a project", async () => {
    const extra = await request(app).post("/api/v1/projects").set(CLIENT).send({ name: "To remove" }).expect(201);
    const id = extra.body._id;
    await request(app).delete(`/api/v1/projects/${id}`).set(CLIENT2).expect(404);
    await request(app).delete(`/api/v1/projects/${id}`).set(DESIGNER).expect(404);
    await request(app).delete(`/api/v1/projects/${id}`).set(CLIENT).expect(204);
    await request(app).get(`/api/v1/projects/${id}`).set(CLIENT).expect(404);
    const list = await request(app).get("/api/v1/projects").set(CLIENT).expect(200);
    expect(list.body.some((p: { _id: string }) => p._id === id)).toBe(false);
  });

  it("shopping is for clients: designers, ateliers and admins are refused (403)", async () => {
    for (const pro of [DESIGNER, ATELIER, ADMIN]) {
      await request(app).get("/api/v1/cart").set(pro).expect(403);
      await request(app).post("/api/v1/cart/items").set(pro).send({ productId, quantity: 1 }).expect(403);
      await request(app).post("/api/v1/orders/checkout").set(pro).send({ shippingAddress: address }).expect(403);
      await request(app).get("/api/v1/orders").set(pro).expect(403);
      await request(app).get(`/api/v1/orders/${orderId}`).set(pro).expect(403);
      await request(app).get("/api/v1/favorites").set(pro).expect(403);
      await request(app).put(`/api/v1/favorites/product/${productId}`).set(pro).expect(403);
      await request(app).post("/api/v1/projects").set(pro).send({ name: "Not mine" }).expect(403);
    }
    // Ateliers and admins have no Studio list; designers see the projects shared with them.
    await request(app).get("/api/v1/projects").set(ATELIER).expect(403);
    await request(app).get("/api/v1/projects").set(ADMIN).expect(403);
    await request(app).get("/api/v1/projects").set(DESIGNER).expect(200);
    // Clients still shop as before.
    await request(app).get("/api/v1/cart").set(CLIENT).expect(200);
    await request(app).get("/api/v1/favorites").set(CLIENT).expect(200);
  });

  it("designers publish inspiration with 'shop the look' products", async () => {
    const design = await request(app)
      .post("/api/v1/designs")
      .set(DESIGNER)
      .send({ title: "Boho lounge", imageUrls: ["https://example.com/a.jpg"], products: [productId] })
      .expect(201);
    const view = await request(app).get(`/api/v1/designs/${design.body._id}`).expect(200);
    expect(view.body.products[0].name).toBe("Velvet Sofa");

    // Hiding it keeps everything else; it leaves Discover but stays in "My looks".
    const hidden = await request(app).patch(`/api/v1/designs/${design.body._id}`).set(DESIGNER).send({ status: "hidden" }).expect(200);
    expect(hidden.body).toMatchObject({ title: "Boho lounge", imageUrls: ["https://example.com/a.jpg"], products: [productId] });
    await request(app).get(`/api/v1/designs/${design.body._id}`).expect(404);
    const mine = await request(app).get("/api/v1/designs/mine").set(DESIGNER).expect(200);
    expect(mine.body[0]).toMatchObject({ title: "Boho lounge", status: "hidden" });
    await request(app).get("/api/v1/designs/mine").set(CLIENT).expect(403);
  });
});

describe("admin", () => {
  it("suspending a user blocks them immediately", async () => {
    const me = await request(app).get("/api/v1/users/me").set(CLIENT2);
    await request(app).post(`/api/v1/admin/users/${me.body.id}/suspend`).set(ADMIN).expect(200);
    await request(app).get("/api/v1/users/me").set(CLIENT2).expect(403);
    await request(app).post(`/api/v1/admin/users/${me.body.id}/reactivate`).set(ADMIN).expect(200);
  });

  it("hiding a product removes it from the shop", async () => {
    await request(app).post(`/api/v1/admin/products/${productId}/hide`).set(ADMIN).expect(200);
    await request(app).get(`/api/v1/products/${productId}`).expect(404);
    await request(app).patch(`/api/v1/products/${productId}`).set(ATELIER).send({ status: "active" }).expect(404);
  });

  it("stats count everything", async () => {
    const stats = await request(app).get("/api/v1/admin/stats").set(ADMIN).expect(200);
    expect(stats.body.usersByRole).toEqual({ admin: 1, client: 2, atelier: 1, designer: 1 }); // before the verification tests
    expect(stats.body.revenueCents).toBe(312000); // pieces + express delivery + floor protection
  });
});

describe("verification documents & notifications", () => {
  const DESIGNER2 = as("designer2");
  let applicantId: string;
  let documentId: string;
  const pdf = Buffer.from("%PDF-1.4\n% a tiny test document\n");

  // Notifications are sent in the background, so wait a moment for them.
  async function bell(who: Record<string, string>, minimum = 1) {
    for (let i = 0; i < 20; i++) {
      const res = await request(app).get("/api/v1/notifications").set(who).expect(200);
      if (res.body.items.length >= minimum) return res.body;
      await new Promise((r) => setTimeout(r, 100));
    }
    throw new Error("no notification arrived");
  }

  it("a new applicant uploads a document (refuses wrong file types)", async () => {
    const reg = await request(app).post("/api/v1/users/register").set(DESIGNER2).send({ name: "Nour Designer", role: "designer" }).expect(201);
    applicantId = reg.body.id;
    await request(app)
      .post("/api/v1/users/me/verification/documents")
      .set(DESIGNER2)
      .attach("file", Buffer.from("hello"), { filename: "notes.txt", contentType: "text/plain" })
      .expect(400);
    const res = await request(app)
      .post("/api/v1/users/me/verification/documents")
      .set(DESIGNER2)
      .field("kind", "id")
      .attach("file", pdf, { filename: "id-card.pdf", contentType: "application/pdf" })
      .expect(201);
    expect(res.body.verification.documents).toHaveLength(1);
    documentId = res.body.verification.documents[0].file;
  });

  it("only the owner and admins can open the document", async () => {
    await request(app).get(`/api/v1/files/${documentId}`).expect(401);
    await request(app).get(`/api/v1/files/${documentId}`).set(CLIENT).expect(404);
    const own = await request(app).get(`/api/v1/files/${documentId}`).set(DESIGNER2).expect(200);
    expect(own.headers["content-type"]).toBe("application/pdf");
    await request(app).get(`/api/v1/files/${documentId}`).set(ADMIN).expect(200);
  });

  it("the admin gets a draft message (ready-made text without AI) and asks for more", async () => {
    const draft = await request(app).post(`/api/v1/admin/users/${applicantId}/draft-message`).set(ADMIN).send({ kind: "request_info" }).expect(200);
    expect(draft.body.text).toContain("Dear Nour Designer");
    await request(app).post(`/api/v1/admin/users/${applicantId}/request_info`).set(ADMIN).send({}).expect(400);
    const res = await request(app)
      .post(`/api/v1/admin/users/${applicantId}/request_info`)
      .set(ADMIN)
      .send({ reason: "Please add photos of a finished project." })
      .expect(200);
    expect(res.body.status).toBe("pending");
    expect(res.body.verification.infoRequest).toContain("photos");
  });

  it("the applicant sees the request in their bell, answers, and admins are told", async () => {
    const mine = await bell(DESIGNER2);
    expect(mine.items[0]).toMatchObject({ title: "We need a little more", link: "/pending", read: false });
    const sent = await request(app).post("/api/v1/users/me/verification/submit").set(DESIGNER2).send({ message: "Done" }).expect(200);
    expect(sent.body.verification.infoRequest).toBeUndefined();
    const admin = await bell(ADMIN);
    expect(admin.items.some((n: { link: string }) => n.link === "/admin/approvals")).toBe(true);
    await request(app).post("/api/v1/notifications/read-all").set(DESIGNER2).expect(204);
    const after = await request(app).get("/api/v1/notifications").set(DESIGNER2).expect(200);
    expect(after.body.unread).toBe(0);
  });

  it("an active designer uploads a portfolio photo; anyone can see it", async () => {
    // a tiny real PNG (1×1 pixel)
    const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=", "base64");
    const up = await request(app).post("/api/v1/files").set(DESIGNER).attach("file", png, { filename: "room.png", contentType: "image/png" }).expect(201);
    expect(up.body.url).toContain(`/api/v1/files/${up.body.id}`);
    const pub = await request(app).get(`/api/v1/files/${up.body.id}`).expect(200);
    expect(pub.headers["content-type"]).toBe("image/png");
    expect(pub.headers["cross-origin-resource-policy"]).toBe("cross-origin");
    const item = await request(app)
      .post("/api/v1/users/me/portfolio")
      .set(DESIGNER)
      .send({ title: "Lafayette apartment", imageUrls: [up.body.url] })
      .expect(201);
    expect(item.body.imageUrls).toEqual([up.body.url]);
    // the same photo as a profile picture, then removed
    const me = await request(app).patch("/api/v1/users/me").set(DESIGNER).send({ avatarUrl: up.body.url }).expect(200);
    expect(me.body.avatarUrl).toBe(up.body.url);
    const pub2 = await request(app).get(`/api/v1/designers/${me.body.id}`).expect(200);
    expect(pub2.body.avatarUrl).toBe(up.body.url);
    const cleared = await request(app).patch("/api/v1/users/me").set(DESIGNER).send({ avatarUrl: null }).expect(200);
    expect(cleared.body.avatarUrl).toBeUndefined();
    // a pending account cannot upload shop photos yet
    await request(app).post("/api/v1/files").set(DESIGNER2).attach("file", png, { filename: "x.png", contentType: "image/png" }).expect(403);
  });

  it("after approval, documents are locked", async () => {
    await request(app).post(`/api/v1/admin/users/${applicantId}/approve`).set(ADMIN).send({ reason: "Welcome." }).expect(200);
    await request(app)
      .post("/api/v1/users/me/verification/documents")
      .set(DESIGNER2)
      .attach("file", pdf, { filename: "more.pdf", contentType: "application/pdf" })
      .expect(400);
  });
});

describe("deleting an account", () => {
  const LEAVER = as("leaver1");
  const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=", "base64");

  it("admins cannot delete their account from the website", async () => {
    const res = await request(app).delete("/api/v1/users/me").set(ADMIN);
    expect(res.status).toBe(403);
  });

  it("an upcoming consultation must be cancelled first; then everything personal is erased", async () => {
    const me = await request(app).post("/api/v1/users/register").set(LEAVER).send({ name: "Lea Leaving", phone: "123" }).expect(201);
    const photo = await request(app).post("/api/v1/files").set(LEAVER).attach("file", png, { filename: "room.png", contentType: "image/png" }).expect(201);
    await request(app).post("/api/v1/projects").set(LEAVER).send({ name: "My room" }).expect(201);
    await request(app).put(`/api/v1/favorites/designer/${designerId}`).set(LEAVER).expect(204);
    const booking = await request(app)
      .post("/api/v1/appointments")
      .set(LEAVER)
      .send({ designer: designerId, startsAt: new Date(Date.now() + 86_400_000).toISOString() })
      .expect(201);

    const refused = await request(app).delete("/api/v1/users/me").set(LEAVER);
    expect(refused.status).toBe(409);
    expect(refused.body.error.message).toContain("consultation");

    await request(app).post(`/api/v1/appointments/${booking.body._id}/cancel`).set(LEAVER).expect(200);
    await request(app).delete("/api/v1/users/me").set(LEAVER).expect(204);

    // The login no longer leads to an account, the photo and projects are gone, the name is removed.
    const after = await request(app).get("/api/v1/users/me").set(LEAVER);
    expect(after.body.error.code).toBe("NOT_REGISTERED");
    await request(app).get(`/api/v1/files/${photo.body.id}`).expect(404);
    expect(await mongoose.model("Project").countDocuments({ owner: me.body.id })).toBe(0);
    expect(await mongoose.model("Favorite").countDocuments({ user: me.body.id })).toBe(0);
    const record = await mongoose.model("User").findById(me.body.id).lean<{ name: string; email: string; phone?: string; status: string }>();
    expect(record).toMatchObject({ name: "Deleted member", status: "closed" });
    expect(record?.email).not.toContain("leaver1");
    expect(record?.phone).toBeUndefined();

    // Admins no longer see the person in the users list.
    const list = await request(app).get("/api/v1/admin/users?q=Lea").set(ADMIN).expect(200);
    expect(list.body.items).toHaveLength(0);

    // The same person can come back later with a fresh account.
    await request(app).post("/api/v1/users/register").set(LEAVER).send({ name: "Lea Again" }).expect(201);
  });
});

describe("contact page", () => {
  it("anyone can send a message; a bad one is refused", async () => {
    await request(app).post("/api/v1/contact").send({ name: "A", email: "nope", message: "hi" }).expect(400);
    const sent = await request(app)
      .post("/api/v1/contact")
      .send({ name: "Leila", email: "leila@example.com", topic: "delivery", message: "When will my sofa arrive in Sfax?" })
      .expect(201);
    expect(sent.body.received).toBe(true);
  });

  it("the public delivery price list includes the extras", async () => {
    const rates = await request(app).get("/api/v1/orders/delivery-rates").expect(200);
    expect(rates.body.extras.map((e: { key: string }) => e.key)).toContain("assembly");
  });
});
