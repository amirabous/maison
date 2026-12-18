# AMY — Architecture

> **Amy** is an interior-design marketplace: clients plan rooms on moodboards, buy furniture
> made by **ateliers**, and book **interior designers**. An **admin** checks every professional
> before they can work on the platform.
>
> Status: up to date on **2026-11-28**. The first plan (Spring Boot + MySQL, 2026-11-10) was
> replaced on **2026-11-19** by the stack below — see [§11 Decision history](#11-decision-history).

## 1. Decisions at a glance

| # | Topic | Decision |
|---|-------|----------|
| 1 | Stack | **MEAN**: MongoDB Atlas · Express (TypeScript) · Angular · Node.js |
| 2 | Architecture | Modular monolith: one Express API + one MongoDB database + one Angular website (an Android app comes later and uses the same API) |
| 3 | Login | **Firebase Authentication** (email + password, Google). The API never sees passwords |
| 4 | Roles | One role per account: `client`, `designer`, `atelier`, `admin`. Designers and ateliers start **pending** and need admin approval. The **API enforces everything** |
| 5 | Validation | **zod** schemas on every input |
| 6 | Frontend state | Angular **signals** in small services (stores and API classes). No NgRx |
| 7 | Files | Photos and documents stored **inside MongoDB with GridFS** (free, nothing else to host) |
| 8 | AI | **Google Gemini** (free tier) writes notification texts and drafts the admin's messages. **@imgly/background-removal** cuts furniture out of photos **in the browser** |
| 9 | Payments | **Simulated**, behind a `PaymentGateway` interface, so a real provider is one new class |
| 10 | Money | Stored in **cents** (whole numbers), currency **TND** |
| 11 | Repo | Monorepo: `amy-express/` (API), `amy-web/` (website), `docs/`, root `.env.example` |
| 12 | Platform | macOS on Apple Silicon; everything runs with Node.js 24 |

## 2. Versions

| Tool | Version | Role |
|------|---------|------|
| Node.js | 24 LTS | Runs the API and the Angular tools |
| TypeScript | 7.0 (API) · 5.9 (web) | Typed JavaScript on both sides |
| Express | 5.3 | Web framework of the API |
| Mongoose | 9.12 | MongoDB models and queries |
| MongoDB | Atlas (cloud, free tier) | Database: `amy` (dev) and `amy_test` (tests) |
| firebase-admin | 14.5 | Checks login tokens on the API |
| zod | 4.6 | Input validation |
| multer · nodemailer | 2.5 · 10.6 | File uploads · emails |
| Angular | 21.2 | Website: standalone components, signals, **zoneless** |
| Firebase JS SDK | 13.4 | Login in the website |
| @imgly/background-removal | 1.7 (AGPL-3.0) | Background removal in the browser |
| Vitest · Supertest | 5.1 · 7.3 | Automated tests |

## 3. System overview

```
                         ┌──────────────────────────┐
                         │  Firebase Authentication │  "who are you?"  (email/password, Google)
                         └────────────▲─────────────┘
                     log in, get a     │ check the token
                     token (ID card)   │ (firebase-admin)
 ┌─────────────────────────┐           │
 │ Angular website :4200   │──── HTTPS + "Authorization: Bearer <token>" ────► ┌─────────────────────┐
 │ (later: Android app)    │                                                   │ Express API :8090   │
 │                         │◄──────────────────── JSON ────────────────────────│  /api/v1/...        │
 │ background removal      │                                                   └──┬──────────┬───────┘
 │ runs HERE (WebAssembly) │                                                      │          │
 └─────────────────────────┘                                     Mongoose + GridFS│          │ fetch
                                                                                  ▼          ▼
                                                              ┌────────────────────┐  ┌──────────────────┐
                                                              │ MongoDB Atlas      │  │ Google Gemini    │
                                                              │ data + files       │  │ (texts, optional)│
                                                              └────────────────────┘  └──────────────────┘
                                                              Emails → any SMTP server (Gmail), optional
```

**Firebase** answers *"who are you?"*. **Amy's MongoDB** answers *"what may you do?"*
(role + status). The website calls the API directly; the API allows the website's address
through **CORS** (`CORS_ORIGINS`).

## 4. Backend (`amy-express/`)

```
src/
├── server.ts           connects to MongoDB, opens port 8090
├── app.ts              which URL goes to which module (+ helmet, cors, JSON)
├── config/             env.ts (all settings) · db.ts · firebase.ts
├── common/
│   ├── auth.ts         guards: requireUser, requireRole(...), requireActive
│   ├── errors.ts       one JSON shape for every error
│   ├── validation.ts   ids, paging, money in cents
│   ├── ai.ts           Gemini: notification texts, admin message drafts (+ ready-made fallbacks)
│   └── mailer.ts       emails through SMTP (printed in the terminal when SMTP is not set)
├── modules/            one folder per feature: *.model.ts (data) + *.routes.ts (URLs)
│   ├── users/          register, my profile, verification documents, portfolio, public lists
│   ├── catalog/        categories + products
│   ├── inspiration/    Discover looks ("shop the look") + favorites
│   ├── cart/  orders/  payments/
│   ├── studio/         projects: moodboard, expenses, budget
│   ├── appointments/   book a designer: requested → accepted → completed
│   ├── reviews/        verified reviews + ratings
│   ├── files/          upload and serve photos and documents (GridFS)
│   ├── notifications/  the bell (saved), emails, phone push
│   └── admin/          approvals, users, moderation, orders, stats
└── scripts/seed.ts     demo data (npm run seed)
```

**Every request goes through the same steps:**

```
1. auth.ts       is the Firebase token real?                 → 401 if not
2. auth.ts       does this person have an Amy account?       → 403 NOT_REGISTERED
3. auth.ts       right role? account active (not pending)?   → 403
4. *.routes.ts   is the data valid? (zod)                    → 400 with the wrong fields
5. *.routes.ts   read / write MongoDB
6. errors.ts     anything unexpected → clean JSON error, never a crash page
```

**Rules the code always follows**

- **Not yours = 404.** Someone else's order, project or document answers "not found", so ids cannot be guessed.
- **Admins are never created by sign-up.** Emails listed in `ADMIN_EMAILS` become admin when they register.
- **Checkout is all-or-nothing.** Stock is reserved and the order is created in **one MongoDB transaction**; if the payment fails, the stock goes back and the cart is kept.
- **Orders keep a copy** of each product's name and price, so editing a product never changes past orders.
- **A failed email, push or AI call never breaks the real action** (the order, the approval…).

## 5. Security

| Concern | How Amy handles it |
|---|---|
| Passwords | Never reach Amy: Firebase stores them. Amy only receives a signed **ID token** |
| Identity | Every request carries `Authorization: Bearer <Firebase ID token>`; the API verifies it with `firebase-admin` |
| Permissions | Checked **on the API** (role + status + ownership). Angular guards only improve the experience |
| Professionals | `pending` until an admin approves; suspended accounts are blocked at once (status is read from the database on every request) |
| Private files | Verification documents (ID, business registration) can only be opened by their owner and admins; public photos are served with a cross-origin header so the website can show them |
| Uploads | Only JPG, PNG, WebP (and PDF for documents), 8 MB maximum, checked on the server |
| Inputs | zod validation everywhere; text searches are escaped |
| HTTP | `helmet` security headers; CORS limited to the website's address |
| Secrets | Only in `.env` (ignored by Git). `.env.example` lists the names with empty values. The Firebase *web* config in `environment.ts` is public by design |
| AI | The AI only **writes text**; it never decides. Facts sent to it are treated as data, and the admin reads every message before sending it |

## 6. Main flows

### 6.1 A designer or atelier joins

```
sign up (Firebase) → /welcome: choose role → API: status = pending, admins notified
      │
      ▼
/pending page: upload proof (ID, business registration, photos of work) → "Send for review"
      │
      ▼
Admin › Applications: opens the documents, sees the checklist, chooses
      Approve │ Ask for more │ Reject   ──► Gemini drafts the message ──► admin edits ──► send
      │
      ▼
the person gets it in their bell + by email
   • Approve        → status active, their space opens (/designer or /atelier)
   • Ask for more   → stays pending, they add documents and press "Send for review" again
   • Reject         → status rejected, they can update and apply again
```

### 6.2 Buying

`shop → bag → checkout (transaction + simulated payment) → atelier ships (carrier, tracking) → delivered → client reviews`.
Each step sends a notification to the right person.

### 6.3 Planning a room (Studio)

A client creates a **project** (room, style, budget) and composes a **moodboard**: shop pieces,
Discover looks, colours, notes and their own photos. The board **autosaves**, can be
undone, and "Add board to bag" buys every piece on it. A designer with an accepted
appointment can **read** the board.

### 6.4 Background removal

```
client picks a photo  ─or─  adds a shop piece to the board
        │
        ▼  (in the browser, nothing sent yet)
shrink to 1600 px → AI model (isnet_fp16, WebAssembly) → transparent PNG → crop to the piece
        │
        ▼
upload the cut-out (POST /files) → board item shows it with no frame and a soft shadow
```

The model is downloaded once from img.ly's servers, then cached by the browser. The shop keeps
the atelier's **original** photo; only the moodboard copy is cut out.

### 6.5 Notifications

`notifyUser(user, {title, body, link, facts?, email?})` → if `facts` are given and Gemini is set,
the AI writes the text (ready-made text otherwise) → saved for the **bell** → **email** for
important things → **phone push** once the Firebase service-account key is set.

## 7. Data model (MongoDB collections)

| Collection | Main fields |
|---|---|
| `users` | firebaseUid, email, name, phone, avatarUrl, **role**, **status**, designerProfile (studio, bio, city, styles, rate, portfolio, rating), atelierProfile (shop name, city, description, shipping, rating), **verification** (documents, submittedAt, infoRequest) |
| `categories` | name, slug, parent |
| `products` | atelier, category, name, description, priceCents, stock, imageUrls, style, material, color, dimensions, status, rating |
| `designs` | the Discover looks: author, title, description, room, style, imageUrls, products, status |
| `favorites` | user, type (product · design · designer), target |
| `carts` | user, items (product, quantity) |
| `orders` | user, items (copy of name and price, atelier, status, carrier, tracking), total, status, shipping address |
| `payments` | order, provider, status, amount |
| `projects` | owner, name, room, style, budget, status, **moodboard** items (type, product / design / imageUrl / colour / text, x, y, width, height, z), expenses |
| `appointments` | client, designer, project, date, mode (video / in person), status, notes |
| `reviews` | author, target (product or designer), rating, title, comment, status |
| `notifications` | user, title, body, link, read |
| `files.files` / `files.chunks` | GridFS: the uploaded photos and documents, with owner and purpose |

Money is always `…Cents` (integers). Every collection has `createdAt` / `updatedAt`.

## 8. Frontend (`amy-web/`)

```
src/app/
├── core/
│   ├── auth/           Firebase login store, guards (auth, guest, role, onboarding, pending), token interceptor
│   ├── shop/           API classes (shop, studio, people, pro, atelier, admin, upload) + shared models
│   ├── layout/         header, footer, space shell (dark side menu), bell, avatar editor, photo list
│   ├── notifications/  the bell's store (refreshes every minute)
│   └── system/         API status
├── features/           one folder per area (all pages are lazy-loaded)
│   ├── home, auth, pending, account
│   ├── shop, cart, orders, favorites, reviews
│   ├── discover, designers, ateliers, appointments
│   ├── studio          projects, moodboard editor, background removal (cutout.ts)
│   ├── designer-space  /designer: overview, requests, client projects, portfolio, profile
│   ├── atelier-space   /atelier: overview, pieces, orders, profile
│   └── admin-space     /admin: overview, applications, users, reviews, gallery, orders, categories
├── app.routes.ts       every address → page; data.chrome = normal | overlay | none
└── styles/             design tokens (_tokens.scss) from the "AMY UI Mockups"
```

- **State:** signals (`signal`, `computed`, `effect`) inside small services; pages use `OnPush`.
- **Forms:** Reactive Forms with the same rules as the API.
- **Design:** every page follows the AMY UI mockups (Design artifact); colours, fonts and spacing come from `_tokens.scss`.

## 9. Tests

| Where | What | Command |
|---|---|---|
| API | **38** end-to-end checks on a separate `amy_test` database: login errors, registration and approval, catalog, cart, checkout and failed payment, delivery, reviews, studio, appointments, favorites, admin, **verification documents, notifications, photo uploads, profile photo** | `cd amy-express && npm test` |
| Website | app shell tests (2) + production build with strict template checks | `cd amy-web && npx ng test --watch=false` · `npx ng build` |

Firebase is replaced by a fake token checker in tests (`test:<uid>:<email>`), and the AI and emails are switched off.

## 10. Running it locally

```bash
cp .env.example .env        # then fill in MONGODB_URI and ADMIN_EMAILS (optional: GEMINI_API_KEY, SMTP_…)
cd amy-express && npm install && npm run seed && npm run dev     # API  → http://localhost:8090
cd amy-web     && npm install && npm start                       # site → http://localhost:4200
```

| Setting (`.env`) | Needed? | Purpose |
|---|---|---|
| `MONGODB_URI` | yes | MongoDB Atlas connection |
| `ADMIN_EMAILS` | yes | who becomes admin on sign-up |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | optional | AI texts (free key from Google AI Studio) |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `MAIL_FROM` | optional | real emails (e.g. a Gmail app password) |
| `APP_URL`, `CORS_ORIGINS`, `CURRENCY` | optional | website address, allowed origins, currency |
| `FIREBASE_SERVICE_ACCOUNT_FILE` | optional | phone push notifications |

## 11. Decision history

| Date | Decision | Why |
|---|---|---|
| 2026-11-10 | First plan: Spring Boot 4 + MySQL + Angular, own JWT tokens | Classic enterprise stack |
| 2026-11-19 | **Switched to MEAN + Firebase Auth**; project renamed **Maison → Amy** | The project moved to the MEAN stack. Firebase removes password handling and gives Google login for free; MongoDB documents fit moodboards and profiles well |
| 2026-11-28 | Files in **GridFS** instead of Firebase Storage | Free, no billing card, one less service |
| 2026-11-28 | **Gemini free tier** writes texts; the admin always decides | Nicer messages at no cost; a person stays in control |
| 2026-11-28 | Background removal **in the browser** (@imgly) | Free, private (the photo never leaves the computer before it is cut), no server load |
