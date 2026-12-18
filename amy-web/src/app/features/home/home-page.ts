import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Reveal } from '../../core/layout/reveal/reveal';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Designer, Product } from '../../core/shop/shop.models';

/** One project from a designer's portfolio, with who made it. */
interface Project {
  title: string;
  image: string;
  caption: string; // "Bedroom · Modern"
  designer: string;
  designerId: string;
}

/**
 * The front page. Pieces, ateliers, designers and their projects come from the API;
 * while they load (or if there are none yet), the soft gradient "photos" stay in their place.
 */
@Component({
  selector: 'app-home-page',
  imports: [RouterLink, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './home-page.html',
  styleUrl: './home-page.scss',
})
export class HomePage {
  private readonly shop = inject(ShopApi);
  private readonly people = inject(PeopleApi);

  private readonly products = signal<Product[]>([]);
  private readonly designers = signal<Designer[]>([]);
  protected readonly ateliers = signal<string[]>([]);

  /** Pieces that have a photo, newest first. */
  private readonly withPhoto = computed(() => this.products().filter((p) => p.imageUrls.length));

  /** Every portfolio project, taking one from each designer in turn so the page mixes them. */
  protected readonly projects = computed<Project[]>(() => {
    const lists = this.designers().map((d) =>
      d.designerProfile.portfolio
        .filter((p) => p.imageUrls.length)
        .map((p) => ({
          title: p.title,
          image: p.imageUrls[0],
          caption: captionOf(p.description),
          designer: d.name,
          designerId: d.id,
        })),
    );
    const mixed: Project[] = [];
    for (let i = 0; lists.some((l) => i < l.length); i++) {
      for (const list of lists) if (list[i]) mixed.push(list[i]);
    }
    return mixed;
  });

  // Each section uses different photos, so nothing appears twice.
  protected readonly heroPhoto = computed(() => this.projects()[0]?.image);
  protected readonly rooms = computed(() => this.projects().slice(3, 5));

  /** The most precious piece with a photo becomes "piece of the season". */
  protected readonly season = computed(() =>
    [...this.withPhoto()].sort((a, b) => b.priceCents - a.priceCents)[0],
  );
  protected readonly pieces = computed(() =>
    this.withPhoto().filter((p) => p._id !== this.season()?._id).slice(0, 4),
  );

  /** A designer with a portrait and words of their own, for the quote. */
  protected readonly featured = computed(() => {
    const ds = this.designers().filter((d) => d.avatarUrl);
    const d = ds.find((d) => d.designerProfile.tagline || d.designerProfile.bio) ?? ds[0];
    if (!d) return undefined;
    const p = d.designerProfile;
    const words = p.tagline || firstSentence(p.bio ?? '') || 'Rooms that feel collected over time, never bought in one go.';
    return { id: d.id, name: d.name, photo: d.avatarUrl!, words, line: [p.studioName, p.city].filter(Boolean).join(' · ') };
  });

  protected readonly ways = computed(() => {
    const projects = this.projects();
    const piece = this.withPhoto().find((p) => p._id !== this.season()?._id);
    return [
      {
        n: 'I', title: 'The Studio', link: '/studio', cta: 'Begin a project', mood: 'stone', photo: projects[1]?.image,
        text: 'Compose each room on a moodboard — pieces, materials, colors and notes — with your budget kept beside it.',
      },
      {
        n: 'II', title: 'The Ateliers', link: '/shop', cta: 'Explore the collection', mood: 'walnut', photo: piece?.imageUrls[0],
        text: 'Furniture from independent makers, with exact dimensions, materials and the hands behind each piece.',
      },
      {
        n: 'III', title: 'The Designers', link: '/designers', cta: 'Meet the designers', mood: 'linen', photo: projects[2]?.image,
        text: 'Choose an interior designer by style and city, and request a consultation online or at home.',
      },
    ];
  });

  protected readonly price = formatPrice;

  constructor() {
    // Each list loads on its own: if one fails, the rest of the page still fills in.
    this.shop.products({ sort: 'newest', limit: 24 }).then((r) => this.products.set(r.items), () => {});
    this.people.designers({ limit: 12 }).then((r) => this.designers.set(r.items), () => {});
    this.shop.ateliers().then(
      (r) => this.ateliers.set(r.items.map((a) => a.atelierProfile?.shopName || a.name).filter(Boolean)),
      () => {},
    );
  }

  protected atelierName(p: Product): string {
    return p.atelier?.atelierProfile?.shopName || p.atelier?.name || '';
  }
}

/** "bedroom · Modern Luxury · 2026\n…" → "Bedroom · Modern Luxury" */
function captionOf(description = ''): string {
  const first = description.split('\n')[0];
  if (!first.includes('·')) return '';
  const parts = first.split('·').map((s) => s.trim()).filter((s) => s && !/^\d{4}$/.test(s));
  return parts.map((s) => s[0].toUpperCase() + s.slice(1)).join(' · ');
}

function firstSentence(text: string): string {
  const s = text.trim().split(/(?<=[.!?])\s/)[0] ?? '';
  return s.length > 180 ? '' : s;
}
