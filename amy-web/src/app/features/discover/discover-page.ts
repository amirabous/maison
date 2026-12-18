import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { isDarkMood } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import type { Look } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { LOOK_STYLES, ROOMS, lookMood, roomLabel } from './discover-data';

// Different heights make the "wall of photos" of the mockup.
const HEIGHTS = [560, 420, 620, 440, 520, 600, 480, 560, 440];

/** "Discover" (Discover mockup): rooms composed by designers. Filters in the address: /discover?room=living&style=Modern */
@Component({
  selector: 'app-discover-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './discover-page.html',
  styleUrl: './discover-page.scss',
})
export class DiscoverPage {
  private readonly api = inject(StudioApi);
  private readonly people = inject(PeopleApi);
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly query = toSignal(inject(ActivatedRoute).queryParamMap, { requireSync: true });

  protected readonly rooms = ROOMS;
  protected readonly styles = LOOK_STYLES;
  protected readonly room = computed(() => this.query().get('room') ?? '');
  protected readonly style = computed(() => this.query().get('style') ?? '');

  protected readonly looks = signal<Look[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly saved = signal<ReadonlySet<string>>(new Set());
  private request = 0;

  /** The looks shared out over 3 columns, like the mockup. */
  protected readonly columns = computed(() => {
    const cols: { look: Look; height: number; mood: string; dark: boolean }[][] = [[], [], []];
    (this.looks() ?? []).forEach((look, i) => {
      const mood = lookMood(look._id);
      cols[i % 3].push({ look, height: HEIGHTS[i % HEIGHTS.length], mood, dark: isDarkMood(mood) });
    });
    return cols;
  });

  constructor() {
    effect(() => void this.load(this.room(), this.style()));
    if (this.auth.isClient()) {
      this.people.favorites().then(
        (list) => this.saved.set(new Set(list.filter((f) => f.targetType === 'design').map((f) => f.targetId))),
        () => undefined,
      );
    }
  }

  private async load(room: string, style: string): Promise<void> {
    const id = ++this.request;
    this.error.set(null);
    try {
      const page = await this.api.looks({ room: room || undefined, style: style || undefined, limit: 30 });
      if (id === this.request) this.looks.set(page.items);
    } catch (e) {
      if (id === this.request) {
        this.looks.set([]);
        this.error.set(friendlyError(e));
      }
    }
  }

  protected choose(key: 'room' | 'style', value: string): void {
    void this.router.navigate([], { queryParams: { [key]: value || null }, queryParamsHandling: 'merge' });
  }

  protected tag(look: Look): string {
    return [roomLabel(look.room), look.style].filter(Boolean).join(' · ');
  }

  protected async toggleSave(look: Look, event: Event): Promise<void> {
    event.preventDefault(); // the button sits inside the link to the look
    event.stopPropagation();
    if (!this.auth.isLoggedIn()) {
      void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
      return;
    }
    const on = !this.saved().has(look._id);
    const flip = () =>
      this.saved.update((set) => {
        const next = new Set(set);
        if (next.has(look._id)) next.delete(look._id);
        else next.add(look._id);
        return next;
      });
    flip();
    try {
      await this.people.setFavorite('design', look._id, on);
    } catch {
      flip();
    }
  }
}
