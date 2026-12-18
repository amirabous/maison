# Maison · Amy, an interior-design marketplace

Full-stack marketplace where clients plan rooms on moodboards, buy furniture made by local **ateliers** (workshops) and book **interior designers**. An admin checks every professional before they can work on the platform.

It has three apps that share one API: a **website**, an **Android app** and a **REST API**.

| Part | Stack |
|------|-------|
| `amy-express/` (API) | Node.js 24 · Express · TypeScript · MongoDB Atlas (Mongoose, GridFS) · zod · Vitest |
| `amy-web/` (website) | Angular (signals, standalone components) · SCSS |
| `amy-android/` | Kotlin · Jetpack Compose |
| `amy-android-java/` | Java version of the Android app |
| Login | Firebase Authentication (email + password, Google) |
| AI | Google Gemini for notification texts and admin drafts · in-browser background removal for furniture photos |

## Features

- **4 roles** (client, designer, atelier, admin). Designers and ateliers start as *pending* until an admin approves them. The **API enforces every rule**.
- **Shop:** categories, filters, product pages with a **3D view**, cart, checkout (simulated payment behind a `PaymentGateway` interface) and order tracking.
- **Discover:** an inspiration wall where you can "shop the look", plus favorites.
- **Studio:** projects with a drag-and-drop **moodboard** (undo, autosave, your own photos), a budget and expenses.
- **Designers:** portfolio, client requests, appointments, and reviews from verified buyers.
- **Ateliers:** manage pieces and photos, sales, and delivery.
- **Admin:** approvals, moderation, users, categories, orders.
- **Notifications:** in-app bell, emails and push (Firebase Cloud Messaging).
- **Craft map** of Tunisian ateliers, and pages for delivery, returns and contact.

## Security

- Firebase checks **who you are**. The API checks **what you're allowed to do**: role and approval status are checked on every request.
- Every input is validated with **zod** schemas.
- Money is stored in **cents** (whole numbers), in TND.
- Secrets live in `.env`, which is never committed. See `.env.example`.
- **Automated API tests** (Vitest) run against a separate test database.

## Run it

```bash
cp .env.example .env            # fill in MongoDB, Firebase and optional SMTP/Gemini values

cd amy-express && npm install
npm run seed                    # demo data
npm run dev                     # API on http://localhost:8090
npm test                        # automated tests

cd ../amy-web && npm install
npm start                       # website on http://localhost:4200
```

To run the Android app, open `amy-android/` in Android Studio.

## Docs

- [Architecture and decisions](docs/ARCHITECTURE.md)
- [Roadmap](docs/ROADMAP.md)

---

*Personal project by **Amira Boussaada**, 2026.*
