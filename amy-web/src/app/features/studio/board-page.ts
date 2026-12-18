import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import { PricePipe, formatPrice } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { BoardItem, Category, Expense, ExpenseCategory, Look, Product, Project, ProjectStatus } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { IMAGE_ACCEPT, UploadApi } from '../../core/shop/upload.api';
import { type CutoutStep, cutOut, download, shrink, sizeOf } from './cutout';
import { TONES } from '../shop/shop-filters';
import { lookMood } from '../discover/discover-data';
import { STATUS_LABELS, projectRoomLabel } from './studio-data';

type Tool = 'pieces' | 'photos' | 'images' | 'colors' | 'notes';
type SaveState = 'saved' | 'saving' | 'error';
type BoardPiece = Pick<Product, '_id' | 'name' | 'priceCents' | 'currency' | 'imageUrls' | 'stock'>;

const BOARD_WIDTH = 1000;
const MIN_SIZE = 80;

/**
 * The moodboard of one project (Studio mockup). Address: /studio/<id>
 * Left: things to add. Middle: the board (drag to move, corner to resize). Right: budget and expenses.
 * The board saves itself a moment after each change.
 */
@Component({
  selector: 'app-board-page',
  imports: [RouterLink, ReactiveFormsModule, PricePipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './board-page.html',
  styleUrls: ['./board-page.scss', './cutout.scss'],
})
export class BoardPage {
  private readonly api = inject(StudioApi);
  private readonly shop = inject(ShopApi);
  private readonly people = inject(PeopleApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  readonly id = input.required<string>();

  protected readonly project = signal<Project | null>(null);
  protected readonly notFound = signal(false);
  protected readonly items = signal<BoardItem[]>([]);
  protected readonly selected = signal<number | null>(null);
  protected readonly saveState = signal<SaveState>('saved');
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  private history: BoardItem[][] = [];
  protected readonly canUndo = signal(false);
  private saveTimer?: ReturnType<typeof setTimeout>;

  /** Only the owner edits; a designer it is shared with sees it read-only. */
  protected readonly readOnly = computed(() => {
    const p = this.project();
    return !!p && p.owner !== this.auth.user()?.id;
  });
  protected readonly statusLabels = STATUS_LABELS;
  protected readonly statuses = Object.keys(STATUS_LABELS) as ProjectStatus[];
  protected readonly boardWidth = BOARD_WIDTH;
  protected readonly boardHeight = computed(() =>
    Math.max(800, ...this.items().map((i) => i.y + i.height + 80)),
  );

  // ── Library (left) ─────────────────────────────────────────────────────────
  protected readonly tools: { id: Tool; label: string }[] = [
    { id: 'pieces', label: 'Pieces' },
    { id: 'photos', label: 'My photos' },
    { id: 'images', label: 'Images' },
    { id: 'colors', label: 'Colors' },
    { id: 'notes', label: 'Notes' },
  ];
  protected readonly tool = signal<Tool>('pieces');
  protected readonly search = signal('');
  protected readonly shelf = signal<string>('all'); // 'all', 'favorites' or a category id
  protected readonly categories = signal<Category[]>([]);
  protected readonly library = signal<Product[]>([]);
  protected readonly favoriteIds = signal<ReadonlySet<string>>(new Set());
  protected readonly looks = signal<Look[]>([]);
  protected readonly tones = TONES;
  protected readonly noteText = signal('');

  // ── "My photos": the client's own photo, with the background removed ──
  private readonly upload = inject(UploadApi);
  protected readonly photoAccept = IMAGE_ACCEPT;
  protected readonly cutBackground = signal(true);
  protected readonly photoStep = signal<CutoutStep | null>(null);
  protected readonly photoProgress = signal(0);
  protected readonly photoError = signal<string | null>(null);
  protected readonly stepLabels: Record<CutoutStep, string> = {
    preparing: 'Preparing the photo…',
    downloading: 'First time only: downloading the cutting tool…',
    cutting: 'Removing the background…',
    sending: 'Adding it to your board…',
  };
  protected readonly customColor = signal('#9c6a4f');
  private libraryRequest = 0;

  // ── Budget (right) ─────────────────────────────────────────────────────────
  protected readonly expenses = signal<Expense[]>([]);
  protected readonly editingBudget = signal(false);
  protected readonly addingExpense = signal(false);
  protected readonly expenseCategories: ExpenseCategory[] = ['furniture', 'paint', 'labor', 'decor', 'other'];
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly budgetForm = this.fb.group({ amount: ['', Validators.pattern(/^\d[\d\s]*$/)] });
  protected readonly expenseForm = this.fb.group({
    label: ['', [Validators.required, Validators.maxLength(150)]],
    category: ['other' as ExpenseCategory],
    amount: ['', [Validators.required, Validators.pattern(/^\d[\d\s]*([.,]\d{1,2})?$/)]],
    paid: [true],
  });

  protected readonly currency = computed(() => this.project()?.currency ?? 'TND');
  protected readonly spent = computed(() => this.expenses().reduce((sum, e) => sum + e.amountCents, 0));
  /** What the pieces on the board would cost. */
  protected readonly onBoard = computed(() =>
    this.items().reduce((sum, i) => sum + (this.piece(i)?.priceCents ?? 0), 0),
  );
  protected readonly budget = computed(() => this.project()?.budgetCents ?? 0);
  protected readonly remaining = computed(() => this.budget() - this.spent() - this.onBoard());
  protected readonly bar = computed(() => {
    const total = Math.max(this.budget(), this.spent() + this.onBoard(), 1);
    return { spent: (this.spent() / total) * 100, board: (this.onBoard() / total) * 100 };
  });
  protected readonly meta = computed(() => {
    const p = this.project();
    return p ? [projectRoomLabel(p.room), p.style].filter(Boolean).join(' · ') : '';
  });

  constructor() {
    effect(() => void this.load(this.id()));
    effect(() => void this.loadLibrary(this.search(), this.shelf()));
    this.shop.categories().then((list) => this.categories.set(list), () => undefined);
    this.api.looks({ limit: 30 }).then((page) => this.looks.set(page.items), () => undefined);
    this.people.favorites().then(
      (list) => this.favoriteIds.set(new Set(list.filter((f) => f.targetType === 'product').map((f) => f.targetId))),
      () => undefined,
    );
    // Leaving the page: save what is waiting.
    inject(DestroyRef).onDestroy(() => {
      if (this.saveTimer) {
        clearTimeout(this.saveTimer);
        void this.save();
      }
    });
  }

  private async load(id: string): Promise<void> {
    this.notFound.set(false);
    try {
      const project = await this.api.project(id);
      this.project.set(project);
      this.items.set(project.moodboard ?? []);
      this.expenses.set(project.expenses ?? []);
      this.budgetForm.setValue({ amount: project.budgetCents ? String(project.budgetCents / 100) : '' });
    } catch {
      this.notFound.set(true);
    }
  }

  private async loadLibrary(q: string, shelf: string): Promise<void> {
    const id = ++this.libraryRequest;
    const page = await this.shop
      .products({ q: q.trim() || undefined, category: shelf !== 'all' && shelf !== 'favorites' ? shelf : undefined, limit: 40 })
      .catch(() => ({ items: [] as Product[] }));
    if (id !== this.libraryRequest) return;
    this.library.set(shelf === 'favorites' ? page.items.filter((p) => this.favoriteIds().has(p._id)) : page.items);
  }

  // ── Reading items ──────────────────────────────────────────────────────────
  protected piece(item: BoardItem): BoardPiece | null {
    return item.type === 'furniture' && item.product && typeof item.product !== 'string' ? item.product : null;
  }

  protected lookOf(item: BoardItem): { _id: string; title: string; imageUrls: string[] } | null {
    return item.design && typeof item.design !== 'string' ? item.design : null;
  }

  protected pieceMood(id: string): string {
    return moodFor({ _id: id });
  }

  protected lookMood(id: string): string {
    return lookMood(id);
  }

  protected price(cents: number): string {
    return formatPrice(cents, this.currency());
  }

  // ── Changing the board ─────────────────────────────────────────────────────
  /** Every change goes through here: remember the old board (for Undo) and save soon. */
  private change(next: BoardItem[], remember = true): void {
    if (remember) this.remember();
    this.items.set(next);
    this.scheduleSave();
  }

  private remember(): void {
    this.history.push(this.items().map((i) => ({ ...i })));
    if (this.history.length > 50) this.history.shift();
    this.canUndo.set(true);
  }

  protected undo(): void {
    const previous = this.history.pop();
    if (!previous) return;
    this.canUndo.set(this.history.length > 0);
    this.selected.set(null);
    this.change(previous, false);
  }

  private scheduleSave(): void {
    this.saveState.set('saving');
    clearTimeout(this.saveTimer);
    this.saveTimer = setTimeout(() => void this.save(), 1200);
  }

  private async save(): Promise<void> {
    this.saveTimer = undefined;
    try {
      await this.api.saveBoard(this.id(), this.items());
      if (!this.saveTimer) this.saveState.set('saved');
    } catch {
      this.saveState.set('error');
    }
  }

  /** New things land near the top left, a little lower each time so they do not hide each other. */
  private place(width: number, height: number) {
    const n = this.items().length;
    return { x: 40 + (n % 4) * 60, y: 40 + (n % 6) * 50, width, height, z: this.topZ() + 1 };
  }

  private topZ(): number {
    return this.items().reduce((max, i) => Math.max(max, i.z), 0);
  }

  private add(item: BoardItem): void {
    this.change([...this.items(), item]);
    this.selected.set(this.items().length - 1);
  }

  protected addPiece(p: Product): void {
    const product: BoardPiece = { _id: p._id, name: p.name, priceCents: p.priceCents, currency: p.currency, imageUrls: p.imageUrls, stock: p.stock };
    this.add({ type: 'furniture', product, ...this.place(220, 270) });
    // The shop keeps the original photo; on the board the piece is shown cut out.
    if (p.imageUrls[0]) void this.cutPiece(p._id, p.imageUrls[0]);
  }

  // ── Pieces from the shop, cut out on the board ─────────────────────────────
  /** Pieces (or photos) being cut out right now, to show "Removing the background…" on them. */
  protected readonly cutting = signal<ReadonlySet<string>>(new Set());
  /** Cut-outs already made in this visit: adding the same piece again is instant. */
  private readonly cutouts = new Map<string, string>();
  protected readonly cutError = signal<string | null>(null);

  private setCutting(key: string, on: boolean): void {
    this.cutting.update((set) => {
      const next = new Set(set);
      if (on) next.add(key);
      else next.delete(key);
      return next;
    });
  }

  /** Removes the background of a shop piece's photo and uses the result for that piece on the board. */
  protected async cutPiece(productId: string, photoUrl: string): Promise<void> {
    if (this.cutting().has(productId)) return;
    this.cutError.set(null);
    let url = this.cutouts.get(productId);
    if (!url) {
      this.setCutting(productId, true);
      try {
        const result = await cutOut(await download(photoUrl));
        if (!result) throw new Error('The AI could not find the piece in its photo, so the original photo stays.');
        url = (await this.upload.image(new File([result.blob], `piece-${productId}-cutout.png`, { type: 'image/png' }))).url;
        this.cutouts.set(productId, url);
      } catch (e) {
        this.cutError.set(e instanceof Error ? e.message : friendlyError(e));
        return;
      } finally {
        this.setCutting(productId, false);
      }
    }
    // Every copy of this piece on the board that still shows the original photo gets the cut-out.
    const cut = url;
    this.change(
      this.items().map((item) => (this.piece(item)?._id === productId && !item.imageUrl ? { ...item, imageUrl: cut } : item)),
      false,
    );
  }

  /** "Show the original photo" again for a piece. */
  protected uncutPiece(index: number): void {
    this.change(this.items().map((item, i) => (i === index ? { ...item, imageUrl: undefined } : item)));
  }

  /** Your own photo already on the board, cut out afterwards. */
  protected async cutPhoto(index: number): Promise<void> {
    const item = this.items()[index];
    if (!item?.imageUrl || this.cutting().has(item.imageUrl)) return;
    const original = item.imageUrl;
    this.setCutting(original, true);
    this.cutError.set(null);
    try {
      const result = await cutOut(await download(original));
      if (!result) throw new Error('The AI could not find a piece in this photo, so it stays as it is.');
      const url = (await this.upload.image(new File([result.blob], 'photo-cutout.png', { type: 'image/png' }))).url;
      const scale = Math.max(item.width, item.height) / Math.max(result.width, result.height);
      this.change(
        this.items().map((it) =>
          it.imageUrl === original && !it.design
            ? { ...it, imageUrl: url, label: `cutout:${(it.label ?? 'photo').replace(/^cutout:/, '')}`, width: Math.round(result.width * scale), height: Math.round(result.height * scale) }
            : it,
        ),
      );
    } catch (e) {
      this.cutError.set(e instanceof Error ? e.message : friendlyError(e));
    } finally {
      this.setCutting(original, false);
    }
  }

  /** A shop piece shown cut out on the board. */
  protected isCutPiece(item: BoardItem): boolean {
    return item.type === 'furniture' && !!item.imageUrl;
  }

  /** Is the AI working on this item? */
  protected isCutting(item: BoardItem): boolean {
    const key = this.piece(item)?._id ?? item.imageUrl ?? '';
    return this.cutting().has(key);
  }

  protected addLook(l: Look): void {
    this.add({ type: 'image', design: { _id: l._id, title: l.title, imageUrls: l.imageUrls }, label: l.title, ...this.place(400, 300) });
  }

  /** The client's own photo: (optionally) cut out by the AI in the browser, then saved and put on the board. */
  protected async addPhoto(picker: HTMLInputElement): Promise<void> {
    const file = picker.files?.[0];
    picker.value = '';
    if (!file) return;
    this.photoError.set(null);
    if (!IMAGE_ACCEPT.split(',').includes(file.type)) {
      this.photoError.set('Please choose a JPG, PNG or WebP photo.');
      return;
    }
    const step = (s: CutoutStep, part = 0) => {
      this.photoStep.set(s);
      this.photoProgress.set(Math.round(part * 100));
    };
    try {
      step('preparing');
      let image: Blob = await shrink(file);
      let size = await sizeOf(image);
      let cut = false;
      if (this.cutBackground()) {
        const result = await cutOut(file, step);
        if (!result) {
          this.photoError.set('The AI could not find a piece in this photo, so we kept the whole photo. Try a photo with the piece in the middle.');
        } else {
          image = result.blob;
          size = result;
          cut = true;
        }
      }
      step('sending');
      const name = (file.name.replace(/\.[^.]+$/, '') || 'photo').slice(0, 80);
      const saved = await this.upload.image(new File([image], `${name}${cut ? '-cutout' : ''}.png`, { type: 'image/png' }));
      // Fit it in a 280 px box, keeping its shape.
      const scale = 280 / Math.max(size.width, size.height);
      this.add({
        type: 'image',
        imageUrl: saved.url,
        label: cut ? `cutout:${name}` : name,
        ...this.place(Math.max(60, Math.round(size.width * scale)), Math.max(60, Math.round(size.height * scale))),
      });
    } catch (e) {
      this.photoError.set(e instanceof Error ? e.message : friendlyError(e));
    } finally {
      this.photoStep.set(null);
    }
  }

  /** A cut-out photo: no frame and no shadow box, only the piece. */
  protected isCutout(item: BoardItem): boolean {
    return item.type === 'image' && !!item.imageUrl && !item.design && (item.label ?? '').startsWith('cutout:');
  }

  protected photoName(item: BoardItem): string {
    return (item.label ?? '').replace(/^cutout:/, '');
  }

  protected addColor(hex: string, label: string): void {
    this.add({ type: 'color', colorHex: hex, label, ...this.place(160, 160) });
  }

  protected addNote(): void {
    const text = this.noteText().trim();
    if (!text) return;
    this.add({ type: 'note', text, ...this.place(220, 160) });
    this.noteText.set('');
  }

  protected remove(index: number): void {
    this.selected.set(null);
    this.change(this.items().filter((_, i) => i !== index));
  }

  protected toFront(index: number): void {
    const top = this.topZ();
    this.change(this.items().map((item, i) => (i === index ? { ...item, z: top + 1 } : item)));
  }

  // ── Dragging and resizing with the mouse or a finger ───────────────────────
  private drag?: {
    index: number;
    mode: 'move' | 'resize' | 'rotate';
    startX: number;
    startY: number;
    item: BoardItem;
    moved: boolean;
    /** For turning: the middle of the item on screen, and the pointer's starting angle around it. */
    centerX: number;
    centerY: number;
    startAngle: number;
  };

  protected pointerDown(event: PointerEvent, index: number, mode: 'move' | 'resize' | 'rotate'): void {
    event.stopPropagation(); // the board behind would unselect it
    this.selected.set(index);
    if (this.readOnly() || event.button !== 0) return;
    event.preventDefault();
    (event.target as Element).setPointerCapture(event.pointerId);
    // The item's box on screen (turning keeps its middle in place).
    const box = (event.target as Element).closest('.item')!.getBoundingClientRect();
    const centerX = box.left + box.width / 2;
    const centerY = box.top + box.height / 2;
    this.drag = {
      index, mode, startX: event.clientX, startY: event.clientY, item: { ...this.items()[index] }, moved: false,
      centerX, centerY, startAngle: angleOf(event.clientX - centerX, event.clientY - centerY),
    };
  }

  /** The toolbar buttons ↺ ↻: turn by a few degrees. */
  protected turn(index: number, degrees: number): void {
    this.change(this.items().map((item, i) => (i === index ? { ...item, rotation: tidyAngle((item.rotation ?? 0) + degrees) } : item)));
  }

  /** The toolbar button ⇋: mirror left-right (a chair facing left now faces right). */
  protected flip(index: number): void {
    this.change(this.items().map((item, i) => (i === index ? { ...item, flipped: !item.flipped } : item)));
  }

  protected pointerMove(event: PointerEvent): void {
    const d = this.drag;
    if (!d) return;
    const dx = event.clientX - d.startX;
    const dy = event.clientY - d.startY;
    if (!d.moved && Math.abs(dx) + Math.abs(dy) < 3) return;
    if (!d.moved) {
      d.moved = true;
      this.remember();
    }
    if (d.mode === 'rotate') {
      let angle = (d.item.rotation ?? 0) + angleOf(event.clientX - d.centerX, event.clientY - d.centerY) - d.startAngle;
      // Shift = steps of 15°. Otherwise it gently clicks into place near straight angles.
      if (event.shiftKey) angle = Math.round(angle / 15) * 15;
      else if (Math.abs(angle - Math.round(angle / 90) * 90) < 4) angle = Math.round(angle / 90) * 90;
      this.items.update((list) => list.map((item, i) => (i === d.index ? { ...item, rotation: tidyAngle(angle) } : item)));
      return;
    }
    const next =
      d.mode === 'move'
        ? { x: Math.max(0, Math.min(BOARD_WIDTH - d.item.width, d.item.x + dx)), y: Math.max(0, d.item.y + dy) }
        : {
            width: Math.max(MIN_SIZE, Math.min(BOARD_WIDTH - d.item.x, d.item.width + dx)),
            height: Math.max(MIN_SIZE, d.item.height + dy),
          };
    this.items.update((list) => list.map((item, i) => (i === d.index ? { ...item, ...next } : item)));
  }

  protected pointerUp(): void {
    if (this.drag?.moved) this.scheduleSave();
    this.drag = undefined;
  }

  /** Keyboard: arrows move the selected item, [ ] turn it, Delete removes it, Escape unselects. */
  protected key(event: KeyboardEvent, index: number): void {
    if (this.readOnly()) return;
    const step = event.shiftKey ? 50 : 10;
    const moves: Record<string, [number, number]> = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] };
    if (moves[event.key]) {
      event.preventDefault();
      const [dx, dy] = moves[event.key];
      this.change(
        this.items().map((item, i) =>
          i === index ? { ...item, x: Math.max(0, Math.min(BOARD_WIDTH - item.width, item.x + dx)), y: Math.max(0, item.y + dy) } : item,
        ),
      );
    } else if (event.key === '[' || event.key === ']') {
      // [ and ] turn the selected item
      event.preventDefault();
      this.turn(index, (event.key === '[' ? -1 : 1) * (event.shiftKey ? 45 : 15));
    } else if (event.key === 'Delete' || event.key === 'Backspace') {
      event.preventDefault();
      this.remove(index);
    } else if (event.key === 'Escape') {
      this.selected.set(null);
    }
  }

  protected label(item: BoardItem): string {
    const p = this.piece(item);
    if (p) return p.name;
    if (item.type === 'note') return 'Note: ' + (item.text ?? '');
    if (item.type === 'color') return 'Color ' + (item.label || item.colorHex);
    return 'Inspiration: ' + (item.label || this.lookOf(item)?.title || 'image');
  }

  // ── Header buttons ─────────────────────────────────────────────────────────
  protected async boardToBag(): Promise<void> {
    this.message.set(null);
    try {
      if (this.saveTimer) {
        clearTimeout(this.saveTimer);
        await this.save();
      }
      const { added, skipped } = await this.api.boardToBag(this.id());
      if (!added) {
        this.message.set({ ok: false, text: 'There is no piece in stock on this board yet.' });
        return;
      }
      if (skipped) this.message.set({ ok: true, text: `${added} added to your bag, ${skipped} sold out.` });
      else await this.router.navigateByUrl('/cart');
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async setStatus(status: ProjectStatus): Promise<void> {
    try {
      this.project.set(await this.api.updateProject(this.id(), { status }));
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  // ── Budget and expenses ────────────────────────────────────────────────────
  protected async saveBudget(): Promise<void> {
    if (this.budgetForm.invalid) return;
    const cents = Number(this.budgetForm.getRawValue().amount.replace(/\s/g, '') || 0) * 100;
    try {
      const updated = await this.api.updateProject(this.id(), { budgetCents: cents });
      this.project.update((p) => (p ? { ...p, budgetCents: updated.budgetCents } : p));
      this.editingBudget.set(false);
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async addExpense(): Promise<void> {
    if (this.expenseForm.invalid) {
      this.expenseForm.markAllAsTouched();
      return;
    }
    const v = this.expenseForm.getRawValue();
    const amountCents = Math.round(Number(v.amount.replace(/\s/g, '').replace(',', '.')) * 100);
    try {
      const expense = await this.api.addExpense(this.id(), { label: v.label.trim(), category: v.category, amountCents, paid: v.paid });
      this.expenses.update((list) => [...list, expense]);
      this.expenseForm.reset({ label: '', category: 'other', amount: '', paid: true });
      this.addingExpense.set(false);
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async removeExpense(e: Expense): Promise<void> {
    if (!confirm(`Remove “${e.label}”?`)) return;
    try {
      await this.api.deleteExpense(this.id(), e._id);
      this.expenses.update((list) => list.filter((x) => x._id !== e._id));
    } catch (err) {
      this.message.set({ ok: false, text: friendlyError(err) });
    }
  }

  protected categoryLabel(c: string): string {
    return c[0].toUpperCase() + c.slice(1);
  }
}

/** The direction from the middle to a point, in degrees (0 = right, 90 = down). */
function angleOf(dx: number, dy: number): number {
  return (Math.atan2(dy, dx) * 180) / Math.PI;
}

/** Keeps an angle between -180 and 180 degrees, rounded to a whole degree. */
function tidyAngle(degrees: number): number {
  const a = Math.round(((((degrees + 180) % 360) + 360) % 360) - 180);
  return a === -180 ? 180 : a;
}
