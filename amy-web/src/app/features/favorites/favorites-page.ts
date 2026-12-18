import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { MyAmyMenu } from '../../core/layout/my-amy-menu/my-amy-menu';
import { isDarkMood, moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Favorite } from '../../core/shop/shop.models';

type Tab = 'product' | 'design' | 'designer';

/** "Kept close" (Favorites mockup): saved pieces, rooms and designers. */
@Component({
  selector: 'app-favorites-page',
  imports: [RouterLink, PricePipe, MyAmyMenu],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './favorites-page.html',
  styleUrl: './favorites-page.scss',
})
export class FavoritesPage {
  private readonly people = inject(PeopleApi);
  private readonly shop = inject(ShopApi);

  protected readonly favorites = signal<Favorite[] | null>(null);
  protected readonly tab = signal<Tab>('product');
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly busy = signal<string | null>(null);

  protected readonly tabs = computed(() => {
    const all = this.favorites() ?? [];
    const count = (t: Tab) => all.filter((f) => f.targetType === t).length;
    return [
      { id: 'product' as Tab, label: 'Pieces', count: count('product') },
      { id: 'design' as Tab, label: 'Rooms', count: count('design') },
      { id: 'designer' as Tab, label: 'Designers', count: count('designer') },
    ];
  });
  protected readonly shown = computed(() => (this.favorites() ?? []).filter((f) => f.targetType === this.tab()));

  constructor() {
    this.people.favorites().then(
      (list) => this.favorites.set(list),
      (e) => {
        this.favorites.set([]);
        this.message.set({ ok: false, text: friendlyError(e) });
      },
    );
  }

  protected mood(f: Favorite): string {
    return moodFor({ _id: f.targetId });
  }

  protected dark(f: Favorite): boolean {
    return isDarkMood(this.mood(f));
  }

  protected async remove(f: Favorite): Promise<void> {
    this.favorites.update((list) => list!.filter((x) => x.id !== f.id));
    try {
      await this.people.setFavorite(f.targetType, f.targetId, false);
    } catch (e) {
      this.favorites.update((list) => [f, ...list!]);
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async addToBag(f: Favorite): Promise<void> {
    this.busy.set(f.id);
    this.message.set(null);
    try {
      await this.shop.addToCart(f.targetId, 1);
      this.message.set({ ok: true, text: `${f.item?.name} was added to your bag.` });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(null);
    }
  }
}
