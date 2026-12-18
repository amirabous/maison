import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { PhotoList } from '../../core/layout/photo-list/photo-list';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { PeopleApi } from '../../core/shop/people.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { ProApi, type LookInput } from '../../core/shop/pro.api';
import { ShopApi } from '../../core/shop/shop.api';
import type { Look, Product } from '../../core/shop/shop.models';
import { LOOK_STYLES, ROOMS, roomLabel } from '../discover/discover-data';
import { designerLinks } from './designer-links';

/** A piece linked to a look (what the list and the picker need). */
type Piece = Pick<Product, '_id' | 'name' | 'priceCents' | 'currency' | 'imageUrls'>;

/**
 * "My looks": the rooms a designer publishes on Discover, each with the shop pieces in it.
 * Clients can buy the whole look or start a project from it.
 */
@Component({
  selector: 'app-looks-page',
  imports: [ReactiveFormsModule, RouterLink, SpaceShell, PhotoList, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './looks-page.html',
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './portfolio-page.scss', './looks-page.scss'],
})
export class LooksPage {
  private readonly api = inject(ProApi);
  private readonly shop = inject(ShopApi);

  protected readonly looks = signal<Look[] | null>(null);
  private readonly openRequests = signal(0);
  protected readonly links = computed(() => designerLinks(this.openRequests()));
  protected readonly rooms = ROOMS;
  protected readonly styles = LOOK_STYLES;
  protected readonly roomLabel = roomLabel;
  protected readonly published = computed(() => (this.looks() ?? []).filter((l) => l.status !== 'hidden').length);

  /** null = editor closed, 'new' = a new look, or the id being edited. */
  protected readonly editing = signal<string | null>(null);
  protected readonly photos = signal<string[]>([]);
  protected readonly uploading = signal(false);
  protected readonly pieces = signal<Piece[]>([]);
  protected readonly total = computed(() => this.pieces().reduce((sum, p) => sum + p.priceCents, 0));
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly confirming = signal<string | null>(null);

  // The piece picker (searches the whole shop)
  protected readonly search = signal('');
  protected readonly results = signal<Product[]>([]);
  protected readonly searching = signal(false);
  private searchTimer?: ReturnType<typeof setTimeout>;
  private searchRun = 0;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(150)]],
    room: [''],
    style: [''],
    description: ['', Validators.maxLength(5000)],
    visible: [true],
  });

  constructor() {
    void this.load();
    inject(PeopleApi).appointments().then(
      (page) => this.openRequests.set(page.items.filter((a) => a.status === 'requested').length),
      () => undefined,
    );
  }

  private async load(): Promise<void> {
    try {
      this.looks.set(await this.api.myLooks());
    } catch (e) {
      this.looks.set([]);
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  /** "Bedroom · Modern" */
  protected meta(look: Look): string {
    return [roomLabel(look.room), look.style].filter(Boolean).join(' · ') || 'A room';
  }

  protected piecesOf(look: Look): Piece[] {
    return look.products.filter((p): p is Product => typeof p === 'object' && !!p);
  }

  protected add(): void {
    this.form.reset({ title: '', room: '', style: '', description: '', visible: true });
    this.photos.set([]);
    this.pieces.set([]);
    this.openEditor('new');
  }

  protected edit(look: Look): void {
    this.form.reset({
      title: look.title,
      room: look.room ?? '',
      style: look.style ?? '',
      description: look.description,
      visible: look.status !== 'hidden',
    });
    this.photos.set([...look.imageUrls]);
    this.pieces.set(this.piecesOf(look));
    this.openEditor(look._id);
  }

  private openEditor(id: string): void {
    this.editing.set(id);
    this.message.set(null);
    this.search.set('');
    void this.find('');
    setTimeout(() => document.getElementById('look-editor')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  // ── pieces ──────────────────────────────────────────────────────────────
  protected onSearch(value: string): void {
    this.search.set(value);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => void this.find(value), 300);
  }

  private async find(q: string): Promise<void> {
    const run = ++this.searchRun;
    this.searching.set(true);
    try {
      const page = await this.shop.products({ q: q.trim() || undefined, limit: 12, sort: 'newest' });
      if (run === this.searchRun) this.results.set(page.items);
    } catch {
      if (run === this.searchRun) this.results.set([]);
    } finally {
      if (run === this.searchRun) this.searching.set(false);
    }
  }

  protected isIn(p: Product): boolean {
    return this.pieces().some((x) => x._id === p._id);
  }

  protected togglePiece(p: Piece): void {
    this.pieces.update((list) => (list.some((x) => x._id === p._id) ? list.filter((x) => x._id !== p._id) : [...list, p]));
  }

  /** Moves a piece up or down (its number on the photo follows this order). */
  protected move(index: number, by: number): void {
    this.pieces.update((list) => {
      const next = [...list];
      const [p] = next.splice(index, 1);
      next.splice(Math.max(0, Math.min(next.length, index + by)), 0, p);
      return next;
    });
  }

  // ── save / hide / remove ────────────────────────────────────────────────
  protected async save(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.message.set({ ok: false, text: 'Please give the look a title.' });
      return;
    }
    if (!this.photos().length) {
      this.message.set({ ok: false, text: 'Add at least one photo of the room.' });
      return;
    }
    const v = this.form.getRawValue();
    const body: LookInput = {
      title: v.title.trim(),
      description: v.description.trim(),
      room: v.room || undefined,
      style: v.style || undefined,
      imageUrls: this.photos(),
      products: this.pieces().map((p) => p._id),
      status: v.visible ? 'published' : 'hidden',
    };
    this.busy.set(true);
    this.message.set(null);
    try {
      const id = this.editing();
      if (id === 'new') await this.api.createLook(body);
      else if (id) await this.api.updateLook(id, body);
      this.editing.set(null);
      this.message.set({ ok: true, text: v.visible ? 'Published — it is on Discover now.' : 'Saved, hidden from Discover.' });
      await this.load();
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  protected async setVisible(look: Look, visible: boolean): Promise<void> {
    try {
      const updated = await this.api.updateLook(look._id, { status: visible ? 'published' : 'hidden' });
      this.looks.update((list) => (list ?? []).map((l) => (l._id === look._id ? { ...l, status: updated.status } : l)));
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async remove(look: Look): Promise<void> {
    try {
      await this.api.removeLook(look._id);
      this.looks.update((list) => (list ?? []).filter((l) => l._id !== look._id));
      if (this.editing() === look._id) this.editing.set(null);
      this.message.set({ ok: true, text: `“${look.title}” was removed from Discover.` });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.confirming.set(null);
    }
  }
}
