# Amy API (backend)

Express + TypeScript + MongoDB Atlas + Firebase Authentication.

```bash
npm run dev     # start the API on http://localhost:8090 (restarts when you save a file)
npm test        # run the 38 automated checks (uses a separate "amy_test" database)
npm run typecheck
```

Settings live in `../.env` (secret, never committed). See `../.env.example`.

---

## How a request travels (the big picture)

```
App / website ──► Firebase  (the person logs in, Firebase gives a "token" = digital ID card)
      │
      └─ request + "Authorization: Bearer <token>" ──► Express (this API)
                                                         │
                         1. auth.ts       checks the token with Firebase      → 401 if fake
                         2. auth.ts       finds the user in MongoDB           → 403 if not registered
                         3. auth.ts       checks role + approval              → 403 if not allowed
                         4. *.routes.ts   checks the data with zod            → 400 if wrong
                         5. *.routes.ts   reads/writes MongoDB with Mongoose
                         6. errors.ts     any problem → clean JSON error
```

**Firebase** answers *"who are you?"*. **Our MongoDB** answers *"what are you allowed to do?"*
(role: client / designer / atelier / admin, and status: active / pending / rejected / suspended).

## Folder map

```
src/
├── server.ts            starts everything (connect DB, open port 8090)
├── app.ts               the "switchboard": which URL goes to which module
├── config/
│   ├── env.ts           reads .env settings in one place
│   ├── db.ts            connects to MongoDB Atlas
│   └── firebase.ts      checks Firebase login tokens
├── common/
│   ├── auth.ts          the guards: requireUser, requireRole("admin"), requireActive
│   ├── errors.ts        HttpError + the error handler (same JSON shape for every error)
│   ├── validation.ts    shared checks: ids, paging (?page=&limit=), money in cents
│   ├── ai.ts            Gemini: writes notification texts and drafts the admin's messages
│   └── mailer.ts        emails (printed in the terminal until SMTP is set in .env)
└── modules/             one folder per feature; each has a *.model.ts (data shape) and *.routes.ts (URLs)
    ├── users/           register, my profile, verification documents, portfolio, public designer/atelier lists
    ├── catalog/         categories + products (furniture sold by ateliers)
    ├── inspiration/     Discover gallery ("shop the look") + favorites
    ├── cart/            the shopping cart
    ├── orders/          checkout, my orders, atelier sales & delivery, cancel
    ├── payments/        fake payment gateway (swap for a real one later) + payment records
    ├── studio/          projects: moodboard, expenses, budget
    ├── appointments/    book a designer: request → accept → complete
    ├── reviews/         verified reviews + star ratings
    ├── files/           upload and serve photos and documents (stored in MongoDB with GridFS)
    ├── notifications/   the bell (saved in MongoDB), emails, phone push (Firebase Cloud Messaging)
    └── admin/           approvals, "ask for more", suspensions, moderation, stats
tests/
└── marketplace.test.ts  a full story: register → approve → sell → buy → deliver → review …
```

## Rules the code always follows

- **Money is in cents** (`priceCents: 150000` means 1500.00). Whole numbers only, so no rounding bugs.
- **Not yours = 404.** Asking for someone else's order/project answers "not found", so nobody can guess ids.
- **Designers and ateliers start `pending`.** They can edit their profile, but can't sell or take bookings until an admin approves.
- **Admins are never created by sign-up.** Emails listed in `ADMIN_EMAILS` become admin when they register.
- **Checkout is all-or-nothing.** Stock is reserved and the order created in one MongoDB transaction.
  If the payment fails, the stock goes back and the cart is kept.
- **Orders keep a copy** of the product name and price, so editing a product never changes old orders.

## All endpoints (`/api/v1/...`)

🌍 = anyone · 🔑 = logged in · 👤 client · 🎨 designer · 🪚 atelier · 🛡️ admin

| Method & URL | Who | What |
|---|---|---|
| GET `/health` | 🌍 | API + database status |
| POST `/users/register` | 🔑 Firebase only | create my account `{name, role, designerProfile?, atelierProfile?}` |
| GET / PATCH `/users/me` | 🔑 | my profile |
| POST / PATCH / DELETE `/users/me/portfolio[/:itemId]` | 🎨 | portfolio items `{title, description, imageUrls}` |
| POST `/users/me/verification/documents` (form: `file`, `kind`) | 🎨 🪚 pending | add a proof: `id`, `business`, `work`, `other` (PDF / photo, 8 MB) |
| DELETE `/users/me/verification/documents/:docId` | 🎨 🪚 pending | remove a proof |
| POST `/users/me/verification/submit` | 🎨 🪚 pending | "Send for review" `{message?}` — admins are told |
| POST `/files` (form: `file`) | 🔑 active | upload a photo → `{id, url}`; put the url in `imageUrls` / `avatarUrl` |
| GET `/files/:id` | 🌍 photos · owner + 🛡️ documents | show a photo or a document |
| DELETE `/files/:id` | owner | delete your photo |
| GET `/notifications` | 🔑 | my 30 latest + unread count |
| POST `/notifications/read-all`, `/notifications/:id/read` | 🔑 | mark as read |
| POST / DELETE `/users/me/fcm-tokens` | 🔑 | register phone for push notifications |
| GET `/designers`, `/designers/:id` | 🌍 | filters: `q, city, specialty, sort=rating|newest|name` |
| GET `/ateliers`, `/ateliers/:id` | 🌍 | filters: `q, city` |
| GET `/categories` | 🌍 | all categories |
| POST / PATCH / DELETE `/categories[/:id]` | 🛡️ | manage categories |
| GET `/products` | 🌍 | filters: `q, category, atelier, style, material, color, minPrice, maxPrice, inStock, sort` |
| GET `/products/:id` | 🌍 | one product |
| GET `/products/mine` | 🪚 | my products |
| POST / PATCH / DELETE `/products[/:id]` | 🪚 | sell, edit, archive |
| GET `/designs`, `/designs/:id` | 🌍 | inspiration gallery |
| POST / PATCH / DELETE `/designs[/:id]` | 🎨 🛡️ | publish inspiration |
| GET `/favorites`, PUT / DELETE `/favorites/:type/:id` | 🔑 | type = product, design, designer |
| GET `/cart`, POST `/cart/items`, PUT / DELETE `/cart/items/:productId`, DELETE `/cart` | 🔑 | cart |
| POST `/orders/checkout` | 🔑 | `{shippingAddress, simulatePayment?: "failure"}` |
| GET `/orders`, `/orders/:id` | 🔑 | my orders |
| POST `/orders/:id/cancel` | 🔑 | before shipping: refund + restock |
| GET `/orders/sales` | 🪚 | orders containing my products |
| PATCH `/orders/:id/items/:itemId` | 🪚 | `{status: "shipped"}` then `"delivered"` |
| GET / POST `/projects` | 👤 (designers see shared ones) | design studio projects |
| GET / PATCH / DELETE `/projects/:id` | owner (designer: read only) | one project |
| PUT `/projects/:id/moodboard` | owner | save the whole board |
| POST `/projects/:id/moodboard/add-to-cart` | owner | buy the furniture on the board |
| POST / PATCH / DELETE `/projects/:id/expenses[/:expenseId]` | owner | expenses |
| GET `/projects/:id/budget` | owner / designer | budget summary |
| POST `/appointments` | 👤 | book a designer |
| GET `/appointments` | 🔑 | mine |
| POST `/appointments/:id/accept|decline|complete` | 🎨 | answer a booking |
| POST `/appointments/:id/cancel` | 👤 | cancel |
| GET `/reviews?targetType=&targetId=` | 🌍 | reviews |
| POST / DELETE `/reviews[/:id]` | 🔑 | only after delivery / completed appointment |
| GET `/admin/users`, `/admin/approvals`, `/admin/orders`, `/admin/stats` | 🛡️ | admin views |
| GET `/admin/reviews`, `/admin/designs`, `/admin/catalog-usage` | 🛡️ | moderation lists, pieces per category / style |
| POST `/admin/users/:id/draft-message` | 🛡️ | Gemini drafts the message `{kind: approve|reject|request_info, notes?}` |
| POST `/admin/users/:id/approve|reject|request_info|suspend|reactivate` | 🛡️ | account decisions `{reason}` = the message sent (bell + email) |
| POST `/admin/products|designs|reviews/:id/hide|show` | 🛡️ | moderation |

## Optional services (everything works without them)

- **AI texts** — `GEMINI_API_KEY` (free key from Google AI Studio). Without it, ready-made texts are used.
  If the chosen model is busy, `gemini-flash-lite-latest` is tried automatically.
- **Emails** — `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `MAIL_FROM` (e.g. a Gmail app password).
  Without them, emails are printed in the terminal.
- **Phone push** — `FIREBASE_SERVICE_ACCOUNT_FILE`. Without it, notifications still reach the bell.

## Not done yet (on purpose)

- **Real payments**: `payments/payment.ts` has a fake gateway. A real one (Stripe, Konnect, Flouci…)
  is one new class.
