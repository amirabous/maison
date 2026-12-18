import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi } from '../../core/shop/atelier.api';
import { moodFor } from '../../core/shop/mood';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Category, MyPiece, Sale } from '../../core/shop/shop.models';
import { atelierLinks, countToPrepare } from './atelier-links';

type Filter = 'all' | 'active' | 'archived';

/** All the atelier's pieces, published or not. */
@Component({
  selector: 'app-pieces-page',
  imports: [RouterLink, PricePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Atelier" [links]="links()">
      <div class="head">
        <h1 class="display title">Your <span class="italic">pieces</span></h1>
        <a class="b" routerLink="/atelier/pieces/new">Add a piece</a>
      </div>
      <div class="tabs" role="tablist">
        @for (t of tabs(); track t.id) {
          <button type="button" class="tab" role="tab" [class.is-on]="filter() === t.id" [attr.aria-selected]="filter() === t.id"
                  (click)="filter.set(t.id)">{{ t.label }} {{ t.count }}</button>
        }
      </div>
      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }
      @if (pieces(); as all) {
        @if (shown().length) {
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Piece</th><th>Category</th><th>Style</th><th>Price</th><th>Stock</th><th>Status</th><th></th></tr></thead>
              <tbody>
                @for (p of shown(); track p._id) {
                  <tr>
                    <td>
                      @if (p.imageUrls[0]) { <img class="thumb" [src]="p.imageUrls[0]" alt="" /> }
                      @else { <span class="thumb mood mood--{{ mood(p) }}"></span> }
                      <span class="display">{{ p.name }}</span>
                    </td>
                    <td>{{ categoryName(p.category) }}</td>
                    <td>{{ p.style }}</td>
                    <td>{{ p.priceCents | price: p.currency }}</td>
                    <td [class.danger]="p.stock <= 2">{{ p.stock }}{{ p.stock === 0 ? ' — sold out' : p.stock <= 2 ? ' — low' : '' }}</td>
                    <td><span class="badge" [attr.data-tone]="p.status === 'active' ? 'ok' : p.status === 'hidden' ? 'bad' : 'off'">{{ statusLabel(p) }}</span></td>
                    <td>
                      <a class="link" [routerLink]="['/atelier/pieces', p._id]">Edit</a>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else {
          <p class="empty">{{ all.length ? 'Nothing in this list.' : 'Your collection is empty. Add your first piece — it appears in the shop as soon as you publish it.' }}</p>
        }
      } @else {
        <p class="empty">Loading…</p>
      }
    </app-space-shell>
  `,
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class PiecesPage {
  private readonly api = inject(AtelierApi);
  protected readonly pieces = signal<MyPiece[] | null>(null);
  private readonly categories = signal<Category[]>([]);
  private readonly sales = signal<Sale[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly filter = signal<Filter>('all');
  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales())));

  protected readonly tabs = computed(() => {
    const all = this.pieces() ?? [];
    return [
      { id: 'all' as Filter, label: 'All', count: all.length },
      { id: 'active' as Filter, label: 'Published', count: all.filter((p) => p.status === 'active').length },
      { id: 'archived' as Filter, label: 'Drafts & hidden', count: all.filter((p) => p.status !== 'active').length },
    ];
  });
  protected readonly shown = computed(() => {
    const all = this.pieces() ?? [];
    const f = this.filter();
    return f === 'all' ? all : f === 'active' ? all.filter((p) => p.status === 'active') : all.filter((p) => p.status !== 'active');
  });

  constructor() {
    this.api.myPieces().then(
      (page) => this.pieces.set(page.items),
      (e) => {
        this.pieces.set([]);
        this.error.set(friendlyError(e));
      },
    );
    this.api.sales().then((page) => this.sales.set(page.items), () => undefined);
    inject(ShopApi).categories().then((list) => this.categories.set(list), () => undefined);
  }

  protected categoryName(id: string): string {
    return this.categories().find((c) => c._id === id)?.name ?? '';
  }

  protected mood(p: MyPiece): string {
    return moodFor(p);
  }

  protected statusLabel(p: MyPiece): string {
    return p.status === 'active' ? 'Published' : p.status === 'hidden' ? 'Hidden by Amy' : 'Draft';
  }
}
