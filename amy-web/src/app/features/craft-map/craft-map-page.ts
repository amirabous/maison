import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { PeopleApi } from '../../core/shop/people.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Designer, Product, PublicAtelier } from '../../core/shop/shop.models';
import { CHOTTS, CRAFTS, LAND, MAP_H, MAP_W, cityPoint, project, type Craft } from './map-data';

/** A person on the map: an atelier or a designer, placed at their city. */
interface Maker {
  kind: 'atelier' | 'designer';
  id: string;
  title: string;
  city: string;
  text: string;
  link: string[];
  x: number;
  y: number;
  lonLat: [number, number];
}

type Pick = { type: 'craft'; craft: Craft } | { type: 'maker'; maker: Maker };
type Layer = 'all' | 'crafts' | 'ateliers' | 'designers';

/**
 * The craft map: Tunisia drawn by hand, with each region's craft and the ateliers and designers of Amy.
 * Click a place to read its story and see its pieces.
 */
@Component({
  selector: 'app-craft-map-page',
  imports: [RouterLink, PricePipe, NgTemplateOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './craft-map-page.html',
  styleUrl: './craft-map-page.scss',
})
export class CraftMapPage {
  private readonly shop = inject(ShopApi);
  private readonly people = inject(PeopleApi);

  protected readonly w = MAP_W;
  protected readonly h = MAP_H;
  protected readonly land = LAND;
  protected readonly chotts = CHOTTS;
  protected readonly crafts = CRAFTS.map((c) => ({ ...c, ...project(c.at) }));
  protected readonly label = (lonLat: [number, number]) => project(lonLat);

  protected readonly makers = signal<Maker[]>([]);
  protected readonly layer = signal<Layer>('all');
  protected readonly picked = signal<Pick | null>(null);
  protected readonly hovered = signal<string | null>(null);

  protected readonly ateliers = computed(() => this.makers().filter((m) => m.kind === 'atelier'));
  protected readonly designers = computed(() => this.makers().filter((m) => m.kind === 'designer'));
  protected readonly layers = computed(() => [
    { id: 'all' as Layer, label: 'Everything' },
    { id: 'crafts' as Layer, label: `Crafts · ${CRAFTS.length}` },
    { id: 'ateliers' as Layer, label: `Ateliers · ${this.ateliers().length}` },
    { id: 'designers' as Layer, label: `Designers · ${this.designers().length}` },
  ]);
  protected show(kind: 'crafts' | 'ateliers' | 'designers'): boolean {
    return this.layer() === 'all' || this.layer() === kind;
  }

  /** People within ~60 km of the picked craft. */
  protected readonly nearby = computed(() => {
    const p = this.picked();
    if (p?.type !== 'craft') return [];
    const [lon, lat] = p.craft.at;
    return this.makers().filter((m) => Math.hypot(m.lonLat[0] - lon, m.lonLat[1] - lat) < 0.6);
  });

  protected readonly pieces = signal<Product[] | null>(null);
  protected readonly piecesFromNearby = signal(false);
  private piecesRun = 0;

  constructor() {
    void this.loadMakers();
    // The pieces shown in the panel: the atelier's own, or pieces of that craft.
    effect(() => {
      const p = this.picked();
      const run = ++this.piecesRun;
      this.pieces.set(null);
      if (!p || (p.type === 'maker' && p.maker.kind === 'designer')) return;
      this.piecesFromNearby.set(false);
      void this.loadPieces(p, run);
    });
  }

  /** A craft with no matching piece yet shows the pieces of the ateliers around it. */
  private async loadPieces(p: Pick, run: number): Promise<void> {
    try {
      if (p.type === 'maker') {
        const page = await this.shop.products({ atelier: p.maker.id, limit: 4 });
        if (run === this.piecesRun) this.pieces.set(page.items);
        return;
      }
      let items = (await this.shop.products({ q: p.craft.search, limit: 4 })).items;
      const near = this.nearby().find((m) => m.kind === 'atelier');
      if (!items.length && near) {
        items = (await this.shop.products({ atelier: near.id, limit: 4 })).items;
        if (run === this.piecesRun) this.piecesFromNearby.set(items.length > 0);
      }
      if (run === this.piecesRun) this.pieces.set(items);
    } catch {
      if (run === this.piecesRun) this.pieces.set([]);
    }
  }

  private async loadMakers(): Promise<void> {
    const [ateliers, designers] = await Promise.all([
      this.shop.ateliers(100).catch(() => ({ items: [] as PublicAtelier[] })),
      this.people.designers({ limit: 100 }).catch(() => ({ items: [] as Designer[] })),
    ]);
    const people: Omit<Maker, 'x' | 'y' | 'lonLat'>[] = [
      ...ateliers.items.map((a) => ({
        kind: 'atelier' as const,
        id: a.id,
        title: a.atelierProfile?.shopName || a.name,
        city: a.atelierProfile?.city ?? '',
        text: a.atelierProfile?.description ?? '',
        link: ['/ateliers', a.id],
      })),
      ...designers.items.map((d) => ({
        kind: 'designer' as const,
        id: d.id,
        title: d.designerProfile?.studioName || d.name,
        city: d.designerProfile?.city ?? '',
        text: d.designerProfile?.tagline || d.designerProfile?.bio || '',
        link: ['/designers', d.id],
      })),
    ];
    // Several people in the same city sit on a small circle around it.
    const byCity = new Map<string, number>();
    const placed: Maker[] = [];
    for (const m of people) {
      const at = cityPoint(m.city);
      if (!at) continue;
      const key = at.join();
      // A city that already has a craft marker: start beside it, not on top of it.
      const onCraft = CRAFTS.some((c) => Math.hypot(c.at[0] - at[0], c.at[1] - at[1]) < 0.08);
      const n = byCity.get(key) ?? (onCraft ? 1 : 0);
      byCity.set(key, n + 1);
      const { x, y } = project(at);
      const angle = n * 2.4;
      const r = n ? 11 : 0;
      placed.push({ ...m, lonLat: at, x: +(x + r * Math.cos(angle)).toFixed(1), y: +(y + r * Math.sin(angle)).toFixed(1) });
    }
    this.makers.set(placed);
  }

  protected pickCraft(craft: Craft): void {
    this.picked.set(this.isCraft(craft) ? null : { type: 'craft', craft });
  }

  protected pickMaker(maker: Maker): void {
    this.picked.set(this.isMaker(maker) ? null : { type: 'maker', maker });
  }

  protected isCraft(craft: Craft): boolean {
    const p = this.picked();
    return p?.type === 'craft' && p.craft.id === craft.id;
  }

  protected isMaker(maker: Maker): boolean {
    const p = this.picked();
    return p?.type === 'maker' && p.maker.id === maker.id;
  }

  protected diamond(c: { x: number; y: number }): string {
    const r = 6.5;
    return `${c.x},${c.y - r} ${c.x + r},${c.y} ${c.x},${c.y + r} ${c.x - r},${c.y}`;
  }

  /** The label of a craft goes left or right of its marker. */
  protected anchor(craft: Craft): 'start' | 'end' {
    return craft.side === 'left' ? 'end' : 'start';
  }
}
