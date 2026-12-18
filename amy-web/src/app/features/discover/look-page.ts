import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { moodFor } from '../../core/shop/mood';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Look, Product, Project } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { lookMood, roomLabel } from './discover-data';

// Where the numbered dots sit on the photo (left %, top %).
const DOTS = [
  [58, 52],
  [44, 70],
  [74, 22],
  [20, 58],
  [32, 34],
  [84, 66],
];

type LookPiece = Product;

/** One room from Discover (Look mockup): the photo with numbered pieces, the story, and "shop the look". Address: /discover/<id> */
@Component({
  selector: 'app-look-page',
  imports: [RouterLink, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './look-page.html',
  styleUrl: './look-page.scss',
})
export class LookPage {
  private readonly api = inject(StudioApi);
  private readonly shop = inject(ShopApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  readonly id = input.required<string>();

  protected readonly look = signal<Look | null>(null);
  protected readonly notFound = signal(false);
  /** Pieces the visitor unticked ("Include"). */
  protected readonly excluded = signal<ReadonlySet<string>>(new Set());
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly projects = signal<Project[] | null>(null);
  protected readonly choosing = signal(false);

  protected readonly mood = computed(() => lookMood(this.id()));
  protected readonly pieces = computed(() =>
    (this.look()?.products ?? []).filter((p): p is Product => typeof p !== 'string'),
  );
  protected readonly dots = computed(() =>
    this.pieces().slice(0, DOTS.length).map((p, i) => ({ n: i + 1, name: p.name, left: DOTS[i][0], top: DOTS[i][1] })),
  );
  protected readonly included = computed(() => this.pieces().filter((p) => !this.excluded().has(p._id)));
  protected readonly total = computed(() => this.included().reduce((sum, p) => sum + p.priceCents, 0));
  protected readonly currency = computed(() => this.pieces()[0]?.currency ?? 'TND');
  protected readonly titleParts = computed(() => {
    const words = (this.look()?.title ?? '').split(' ');
    const cut = Math.max(1, Math.ceil(words.length / 2) - 1);
    return { first: words.slice(0, cut).join(' '), rest: words.slice(cut).join(' ') };
  });
  /** The first sentence, in large type; the rest underneath. */
  protected readonly story = computed(() => {
    const text = this.look()?.description ?? '';
    const end = text.indexOf('. ');
    return end > 0 ? { lead: text.slice(0, end + 1), more: text.slice(end + 2) } : { lead: text, more: '' };
  });
  protected readonly isClient = computed(() => !this.auth.isLoggedIn() || this.auth.user()?.role === 'client');

  constructor() {
    effect(() => void this.load(this.id()));
  }

  private async load(id: string): Promise<void> {
    this.look.set(null);
    this.notFound.set(false);
    this.excluded.set(new Set());
    this.message.set(null);
    try {
      this.look.set(await this.api.look(id));
    } catch {
      this.notFound.set(true);
    }
  }

  protected tag(look: Look): string {
    return [roomLabel(look.room), look.style].filter(Boolean).join(' · ');
  }

  protected pieceMood(p: LookPiece): string {
    return moodFor({ _id: p._id });
  }

  protected toggle(p: LookPiece): void {
    this.excluded.update((set) => {
      const next = new Set(set);
      if (next.has(p._id)) next.delete(p._id);
      else next.add(p._id);
      return next;
    });
  }

  private needLogin(): boolean {
    if (this.auth.isLoggedIn()) return false;
    void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
    return true;
  }

  protected async addLookToBag(): Promise<void> {
    if (this.needLogin() || !this.included().length) return;
    this.busy.set(true);
    this.message.set(null);
    const soldOut: string[] = [];
    try {
      for (const p of this.included()) {
        if (p.stock < 1) soldOut.push(p.name);
        else await this.shop.addToCart(p._id, 1);
      }
      if (soldOut.length) {
        this.message.set({ ok: true, text: `Added to your bag — except ${soldOut.join(', ')} (sold out).` });
      } else {
        await this.router.navigateByUrl('/cart');
      }
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  /** "Add to a project": shows the visitor's projects to choose from. */
  protected async openProjects(): Promise<void> {
    if (this.needLogin()) return;
    this.choosing.update((open) => !open);
    if (this.projects() === null) {
      this.projects.set(await this.api.projects().catch(() => []));
    }
  }

  protected async addToProject(project: Project): Promise<void> {
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.api.addPiecesToBoard(project._id, this.included().map((p) => p._id));
      this.choosing.set(false);
      this.message.set({ ok: true, text: `Added to “${project.name}”.` });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
