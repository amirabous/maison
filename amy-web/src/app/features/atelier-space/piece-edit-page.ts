import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { friendlyError } from '../../core/auth/auth-errors';
import { PhotoList } from '../../core/layout/photo-list/photo-list';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi, type PieceInput } from '../../core/shop/atelier.api';
import { moodFor } from '../../core/shop/mood';
import { ShopApi } from '../../core/shop/shop.api';
import type { Category, MyPiece, Sale } from '../../core/shop/shop.models';
import { MATERIALS, STYLES, TONES } from '../shop/shop-filters';
import { atelierLinks, countToPrepare } from './atelier-links';


const NUMBER = Validators.pattern(/^\d+([.,]\d+)?$/);

/** Add or edit a piece (PieceEdit mockup). /atelier/pieces/new or /atelier/pieces/<id>. */
@Component({
  selector: 'app-piece-edit-page',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, SpaceShell, PhotoList],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './piece-edit-page.html',
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class PieceEditPage {
  private readonly api = inject(AtelierApi);
  private readonly router = inject(Router);

  /** "new" or the id of the piece (from the address). */
  readonly id = input.required<string>();
  protected readonly isNew = computed(() => this.id() === 'new');

  protected readonly piece = signal<MyPiece | null>(null);
  protected readonly notFound = signal(false);
  protected readonly categories = signal<Category[]>([]);
  private readonly sales = signal<Sale[]>([]);
  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales())));
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly styles = STYLES;
  protected readonly materials = MATERIALS;
  protected readonly tones = TONES;

  /** The piece's photos (addresses); the first one is the cover. */
  protected readonly photos = signal<string[]>([]);
  protected readonly uploading = signal(false);


  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(150)]],
    category: ['', Validators.required],
    style: [''],
    material: [''],
    color: [''],
    description: ['', Validators.maxLength(5000)],
    price: ['', [Validators.required, NUMBER]],
    stock: ['1', [Validators.required, Validators.pattern(/^\d+$/)]],
    width: ['', NUMBER],
    depth: ['', NUMBER],
    height: ['', NUMBER],
    status: ['active' as 'active' | 'archived'],
  });

  protected readonly nameParts = computed(() => {
    const [first, ...rest] = (this.piece()?.name ?? 'A new piece').split(' ');
    return { first, rest: rest.join(' ') };
  });

  constructor() {
    inject(ShopApi).categories().then((list) => this.categories.set(list), () => undefined);
    this.api.sales().then((page) => this.sales.set(page.items), () => undefined);
    effect(() => void this.load(this.id()));
  }

  private async load(id: string): Promise<void> {
    if (id === 'new') return;
    try {
      const p = await this.api.myPiece(id);
      if (!p) {
        this.notFound.set(true);
        return;
      }
      this.piece.set(p);
      this.photos.set([...p.imageUrls]);

      const n = (v?: number) => (v == null ? '' : String(v));
      this.form.setValue({
        name: p.name,
        category: p.category,
        style: p.style ?? '',
        material: p.material ?? '',
        color: p.color ?? '',
        description: p.description,
        price: String(p.priceCents / 100),
        stock: String(p.stock),
        width: n(p.dimensionsCm?.width),
        depth: n(p.dimensionsCm?.depth),
        height: n(p.dimensionsCm?.height),
        status: p.status === 'active' ? 'active' : 'archived',
      });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected mood(): string {
    return this.piece() ? moodFor(this.piece()!) : 'linen';
  }

  private build(): PieceInput {
    const v = this.form.getRawValue();
    const num = (s: string) => (s ? Number(s.replace(',', '.')) : undefined);
    const dims = { width: num(v.width), depth: num(v.depth), height: num(v.height) };
    return {
      name: v.name.trim(),
      category: v.category,
      style: v.style || undefined,
      material: v.material || undefined,
      color: v.color || undefined,
      description: v.description.trim(),
      priceCents: Math.round(num(v.price)! * 100),
      stock: Number(v.stock),
      dimensionsCm: Object.fromEntries(Object.entries(dims).filter(([, d]) => d)),
      status: v.status,
      imageUrls: this.photos(),
    };
  }

  protected async save(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.message.set({ ok: false, text: 'Please fill in the name, the category, the price and the stock.' });
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    try {
      if (this.isNew()) {
        const { status, ...input } = this.build();
        let created = await this.api.createPiece(input);
        if (status === 'archived') created = await this.api.updatePiece(created._id, { status });
        await this.router.navigate(['/atelier/pieces', created._id], { replaceUrl: true });
        this.message.set({ ok: true, text: status === 'active' ? 'Published — the piece is in the shop.' : 'Saved as a draft.' });
      } else {
        this.piece.set(await this.api.updatePiece(this.id(), this.build()));
        this.message.set({ ok: true, text: 'Saved.' });
      }
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
