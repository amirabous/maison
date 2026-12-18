import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Designer } from '../../core/shop/shop.models';
import { CITIES, DESIGN_STYLES, RATES, splitName } from './designer-filters';

const PAGE_SIZE = 6;

/** "An expert eye" (Designers mockup). The filters live in the address: /designers?city=Tunis&style=Modern&rate=150 */
@Component({
  selector: 'app-designers-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './designers-page.html',
  styleUrl: './designers-page.scss',
})
export class DesignersPage {
  private readonly api = inject(PeopleApi);
  private readonly router = inject(Router);
  private readonly query = toSignal(inject(ActivatedRoute).queryParamMap, { requireSync: true });

  protected readonly cities = CITIES;
  protected readonly styles = DESIGN_STYLES;
  protected readonly rates = RATES;

  protected readonly selected = computed(() => ({
    city: this.query().get('city') ?? '',
    style: this.query().get('style') ?? '',
    rate: this.query().get('rate') ?? '',
  }));

  protected readonly designers = signal<Designer[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(1);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  private request = 0;

  constructor() {
    effect(() => void this.load(1));
  }

  protected async load(page: number): Promise<void> {
    const { city, style, rate } = this.selected();
    const id = ++this.request; // only the newest answer counts
    this.loading.set(true);
    this.error.set(null);
    try {
      const result = await this.api.designers({
        city: city || undefined,
        specialty: style || undefined,
        maxRate: rate ? Number(rate) * 100 : undefined,
        page,
        limit: PAGE_SIZE,
      });
      if (id !== this.request) return;
      this.designers.update((list) => (page === 1 ? result.items : [...list, ...result.items]));
      this.total.set(result.total);
      this.page.set(page);
    } catch (e) {
      if (id === this.request) this.error.set(friendlyError(e));
    } finally {
      if (id === this.request) this.loading.set(false);
    }
  }

  protected choose(key: 'city' | 'style' | 'rate', value: string): void {
    void this.router.navigate([], { queryParams: { [key]: value || null }, queryParamsHandling: 'merge' });
  }

  protected name(d: Designer) {
    return splitName(d.name);
  }

  protected portrait(d: Designer): string {
    return moodFor({ _id: d.id });
  }

  /** 3 small pictures of their work (photos, or a mood gradient until photos exist). */
  protected work(d: Designer) {
    return d.designerProfile.portfolio.slice(0, 3).map((w) => ({
      id: w._id,
      title: w.title,
      image: w.imageUrls[0],
      mood: moodFor({ _id: w._id }),
    }));
  }

  protected rating(d: Designer): string {
    const { ratingAvg, ratingCount } = d.designerProfile;
    return ratingCount ? `${ratingAvg.toFixed(1)} — ${ratingCount} ${ratingCount === 1 ? 'review' : 'reviews'}` : 'New on Amy';
  }

  protected rate(d: Designer): string {
    const cents = d.designerProfile.hourlyRateCents;
    return cents ? `From ${formatPrice(cents, 'TND')} / hour` : 'Rate on request';
  }
}
