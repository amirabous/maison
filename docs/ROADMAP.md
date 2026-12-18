# AMY — Roadmap

We build **one stage at a time**. A stage is done when:
1. the code builds and runs,
2. it has automated tests (API) or a clean strict build (website),
3. it was checked in the browser,
4. it is saved in Git.

Legend: ✅ done · 🟨 in progress · ⬜ not started

Status on **2026-11-28** — see [ARCHITECTURE.md](ARCHITECTURE.md) for how everything works.

---

## Done

### M0 — Foundations ✅
Monorepo, `.env` / `.env.example`, Express + TypeScript API with `/api/v1/health`,
MongoDB Atlas connection, Angular website with the design tokens from the AMY UI mockups.
*(The first Spring Boot + MySQL foundation of 2026-11-12 was replaced on 2026-11-19.)*

### M1 — Accounts, login & roles ✅
Firebase login (email + password, Google), `/welcome` to choose a role, `/users/register`,
`/users/me`. Roles `client · designer · atelier · admin`; admins come from `ADMIN_EMAILS`.
Website: auth store (signals), token interceptor, guards (auth, guest, role, onboarding, pending),
sign-in, sign-up, forgotten password, account page.

### M2 — Catalog & shop ✅
Categories, products with filters / sorting / paging, product page, public atelier page.
Atelier space: pieces (create, edit, publish / draft), **product photos** (up to 10, original files kept).

### M3 — Discover & favorites ✅
Discover wall (room and style filters), look page ("shop the look", add the look to the bag or to a project),
favorites for pieces, looks and designers. Demo data: `npm run seed` (9 looks, 16 pieces, 4 ateliers, 4 designers).

### M4 — Studio (projects & moodboard) ✅
Projects with room, style and budget; moodboard editor (drag, resize, keyboard, undo, autosave)
with shop pieces, Discover looks, colours, notes and **the client's own photos**;
expenses and budget panel; "Add board to bag"; read-only view for the linked designer.

### M5 — Cart, orders & simulated payment ✅
Bag, checkout in one MongoDB transaction, simulated payment (success / failure),
orders and confirmation page, cancel before shipping, atelier ships (carrier + tracking) and delivers.

### M6 — Designers & appointments ✅
Designers list and page (portfolio, formats, prices), booking request, designer space
(overview, requests accept / decline / complete, client projects, **portfolio with photos**, public profile).

### M7 — Reviews, dashboards & admin ✅
Verified reviews (only after delivery or a completed consultation).
Admin space: overview (sales, orders, consultations, commission, sales by week, top ateliers),
applications, users (search, suspend, reinstate), review moderation, Discover gallery, all orders, categories.

### M8 — Verification, notifications & AI ✅
- **Verification:** designers and ateliers upload proof (ID, business registration, photos of work) on `/pending`;
  documents are private (owner + admins); admin can **approve, ask for more, or reject**.
- **Notifications:** bell in the header, the spaces and `/pending`; decision emails (SMTP).
- **AI (Gemini free tier):** drafts the admin's messages and writes notification texts, with ready-made fallbacks.
- **Photos:** file storage in MongoDB (GridFS); designer portrait, atelier logo.

### M9 — Background removal ✅
Free AI model running **in the browser** (@imgly/background-removal): the client's photos and the shop pieces
placed on a moodboard are cut out automatically; buttons to cut out or restore the original.

**Tests today:** 38 API checks (`npm test` in `amy-express`) · website build + 2 unit tests.

---

## Next

### M10 — Real-account test & polish 🟨
- [ ] Full story with real accounts: client buys → atelier ships → client reviews; designer applies → admin approves → client books.
- [ ] Fix what that test finds.
- [ ] Real emails: add a Gmail app password to `.env`.
- [ ] Give the demo pieces real photos so the shop does not look empty.

### M11 — Designers publish looks ⬜
A page in the designer space to create a Discover look: photos, room, style, story, pieces from the shop.
(The API already supports it: `POST /designs`.)

### M12 — Account page ⬜
Saved delivery addresses, choosing which emails you receive, deleting your account.

### M13 — "Try it in my room" ⬜
The client photographs their room and places cut-out pieces on it (perspective, size, shadow).
Free tools: the background removal from M9 + a canvas editor (e.g. Konva.js).

### M14 — Talking to the designer ⬜
Messages between a client and their designer after a booking, and a meeting link for video consultations.

### M15 — More website tests ⬜
Component tests for the main pages (shop, bag, moodboard, approvals).

### M16 — Android app ⬜
Same API, same Firebase login; push notifications with the Firebase service-account key;
later, AR for "Try it in my room" (ARCore / SceneView).

### M17 — Online ⬜
Host the API and the website (free tiers), production settings (HTTPS, allowed origins, Atlas network list
narrowed again), and a short deployment guide.

---

### Order
`M10 → M11 → M12 → (M13, M14 in any order) → M15 → M16 → M17`

Real payments (Stripe, Konnect, Flouci…) are **not planned** for the school project:
the simulated gateway is enough, and swapping it later is one new class (`PaymentGateway`).
