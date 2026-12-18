import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Params, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { ShopApi, type ProductFilters } from '../../core/shop/shop.api';
import type { Category, Product } from '../../core/shop/shop.models';
import { ProductCard } from './product-card';
import { QuickView } from './quick-view';
import { INTROS, MATERIALS, PRICES, SORTS, STYLES, TONES } from './shop-filters';

const PAGE_SIZE = 9;
type Density = 2 | 3 | 4;
const DENSITY_KEY = 'amy.shop.density';
/** Photo height for each grid size. */
const CARD_HEIGHT: Record<Density, number> = { 2: 620, 3: 480, 4: 380 };

function savedDensity(): Density {
  try {
    const v = Number(localStorage.getItem(DENSITY_KEY));
    return v === 2 || v === 4 ? v : 3;
  } catch {
    return 3;
  }
}
type FilterKey = 'category' | 'atelier' | 'style' | 'material' | 'color' | 'price' | 'q';

/**
 * Collections (Shop mockup). All filters live in the address, e.g.
 *   /shop?category=seating&style=Modern&price=1000-3000&sort=price_asc
 * so a filtered page can be shared or bookmarked, and the Back button works.
 */
@Component({
  selector: 'app-shop-page',
  imports: [RouterLink, ProductCard, QuickView],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shop-page.html',
  styleUrl: './shop-page.scss',
})
export class ShopPage {
  private readonly api = inject(ShopApi);
  private readonly router = inject(Router);
  private readonly params = toSignal(inject(ActivatedRoute).queryParams, { initialValue: {} as Params });

  protected readonly styles = STYLES;
  protected readonly materials = MATERIALS;
  protected readonly tones = TONES;
  protected readonly prices = PRICES;
  protected readonly sorts = SORTS;

  protected readonly categories = signal<Category[]>([]);
  protected readonly products = signal<Product[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(1);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly panelOpen = signal(false);

  /** Pieces per row on large screens (remembered in this browser). */
  protected readonly density = signal<Density>(savedDensity());
  protected readonly densities: { n: Density; bars: number[] }[] = [
    { n: 2, bars: [1, 2] },
    { n: 3, bars: [1, 2, 3] },
    { n: 4, bars: [1, 2, 3, 4] },
  ];
  protected readonly cardHeight = computed(() => CARD_HEIGHT[this.density()]);
  /** The piece open in "Quick view". */
  protected readonly quick = signal<Product | null>(null);
  /** What is typed in the search box (sent to the address after a short pause). */
  protected readonly searchText = signal('');
  private searchTimer?: ReturnType<typeof setTimeout>;
  /** Each load gets a number; an answer that arrives after a newer request is ignored. */
  private request = 0;

  /** What is selected right now, read from the address. */
  protected readonly selected = computed(() => {
    const p = this.params();
    return {
      category: (p['category'] as string) ?? '',
      atelier: (p['atelier'] as string) ?? '',
      style: (p['style'] as string) ?? '',
      material: (p['material'] as string) ?? '',
      color: (p['color'] as string) ?? '',
      price: (p['price'] as string) ?? '',
      sort: (p['sort'] as string) ?? 'newest',
      q: (p['q'] as string) ?? '',
    };
  });

  protected readonly category = computed(() => this.categories().find((c) => c.slug === this.selected().category));
  protected readonly title = computed(() => this.category()?.name ?? 'Collections');
  protected readonly intro = computed(() => INTROS[this.selected().category] ?? INTROS['']);

  /** The little "Modern ×" buttons under the filter bar. */
  protected readonly chips = computed(() => {
    const s = this.selected();
    const chips: { key: FilterKey; label: string }[] = [];
    if (this.category()) chips.push({ key: 'category', label: this.category()!.name });
    if (s.atelier) {
      const maker = this.products().find((p) => p.atelier._id === s.atelier)?.atelier;
      chips.push({ key: 'atelier', label: `By ${maker?.atelierProfile?.shopName || maker?.name || 'one atelier'}` });
    }
    if (s.style) chips.push({ key: 'style', label: s.style });
    if (s.material) chips.push({ key: 'material', label: s.material });
    if (s.color) chips.push({ key: 'color', label: s.color });
    const price = PRICES.find((x) => x.key === s.price);
    if (price) chips.push({ key: 'price', label: price.label });
    if (s.q) chips.push({ key: 'q', label: `“${s.q}”` });
    return chips;
  });

  protected readonly firstRow = computed(() => this.products().slice(0, 3));
  protected readonly rest = computed(() => this.products().slice(3));
  protected readonly progress = computed(() => (this.total() ? (this.products().length / this.total()) * 100 : 0));

  constructor() {
    this.api.categories().then((c) => this.categories.set(c), () => undefined);
    // Each time the filters in the address change, load page 1 again.
    // (With ?category=… it also waits for the categories, to turn "seating" into its id.)
    effect(() => void this.load(1));
    // Keep the search box in step with the address (Back button, "×" on the chip).
    effect(() => this.searchText.set(this.selected().q));
  }

  protected search(text: string): void {
    this.searchText.set(text);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => this.setParam('q', text.trim() || null), 350);
  }

  protected setDensity(d: Density): void {
    this.density.set(d);
    try {
      localStorage.setItem(DENSITY_KEY, String(d));
    } catch {
      // private window: just not remembered
    }
  }

  /** Before the first answer: show "Loading…" instead of "0 pieces". */
  protected readonly firstLoad = computed(() => this.loading() && this.products().length === 0);

  private filters(page: number): ProductFilters | null {
    const s = this.selected();
    let category: string | undefined;
    if (s.category) {
      category = this.category()?._id;
      if (!category) return null; // categories not loaded yet
    }
    const price = PRICES.find((x) => x.key === s.price);
    return {
      category,
      atelier: s.atelier || undefined,
      style: s.style || undefined,
      material: s.material || undefined,
      color: s.color || undefined,
      minPrice: price?.min,
      maxPrice: price?.max,
      sort: s.sort as ProductFilters['sort'],
      q: s.q || undefined,
      page,
      limit: PAGE_SIZE,
    };
  }

  private async load(page: number): Promise<void> {
    const filters = this.filters(page);
    if (!filters) return;
    const request = ++this.request;
    this.loading.set(true);
    this.error.set(null);
    try {
      const result = await this.api.products(filters);
      if (request !== this.request) return;
      this.products.update((list) => (page === 1 ? result.items : [...list, ...result.items]));
      this.total.set(result.total);
      this.page.set(page);
    } catch (e) {
      if (request === this.request) this.error.set(friendlyError(e));
    } finally {
      if (request === this.request) this.loading.set(false);
    }
  }

  protected loadMore(): void {
    void this.load(this.page() + 1);
  }

  /** Click an option: select it, or unselect it if it was already selected. */
  protected toggle(key: FilterKey, value: string): void {
    const current = this.selected()[key];
    this.setParam(key, current === value ? null : value);
  }

  protected remove(key: FilterKey): void {
    this.setParam(key, null);
  }

  protected clearAll(): void {
    void this.router.navigate([], { queryParams: { sort: this.params()['sort'] ?? null } });
  }

  protected sortBy(value: string): void {
    this.setParam('sort', value === 'newest' ? null : value);
  }

  private setParam(key: string, value: string | null): void {
    void this.router.navigate([], { queryParams: { [key]: value }, queryParamsHandling: 'merge' });
  }
}
