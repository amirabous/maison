import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, type AdminLook, type AdminStats } from '../../core/shop/admin.api';
import { lookMood, roomLabel } from '../discover/discover-data';
import { adminLinks } from './admin-links';

type Tab = 'published' | 'hidden';

/** AdminGallery mockup: the looks on the Discover page; hide the ones that should not be there. */
@Component({
  selector: 'app-admin-gallery-page',
  imports: [RouterLink, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">Looks published by designers</span>
          <h1 class="display title">Discover <span class="italic">gallery</span></h1>
        </div>
        <a class="b b--ghost" routerLink="/discover">See it as a visitor</a>
      </div>

      <div class="tabs" role="tablist">
        @for (t of tabs(); track t.id) {
          <button type="button" class="tab" role="tab" [class.is-on]="tab() === t.id" [attr.aria-selected]="tab() === t.id"
                  (click)="tab.set(t.id)">{{ t.label }} · {{ t.count }}</button>
        }
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }

      @if (looks() === null) {
        <p class="empty">Loading…</p>
      } @else {
        <div class="gallery">
          @for (l of shown(); track l._id) {
            <article class="look" [class.is-hidden]="l.status === 'hidden'">
              <a [routerLink]="['/discover', l._id]" [attr.aria-label]="'Open ' + l.title">
                @if (l.imageUrls[0]) { <img class="look__img" [src]="l.imageUrls[0]" alt="" /> }
                @else { <span class="look__img mood mood--{{ mood(l._id) }}"></span> }
              </a>
              <div class="look__row">
                <span class="display" style="font-size: 20px">{{ l.title }}</span>
                <span class="badge" [attr.data-tone]="l.status === 'published' ? 'ok' : 'bad'">{{ l.status === 'published' ? 'Live' : 'Hidden' }}</span>
              </div>
              <span class="small muted">{{ l.author?.name ?? 'Unknown' }} · {{ room(l.room) }}{{ l.style ? ' · ' + l.style : '' }} · {{ l.products.length }} pieces</span>
              <div>
                @if (l.status === 'published') {
                  <button type="button" class="link link--danger" [disabled]="busy() === l._id" (click)="toggle(l, false)">Hide from Discover</button>
                } @else {
                  <button type="button" class="link" [disabled]="busy() === l._id" (click)="toggle(l, true)">Publish again</button>
                }
              </div>
            </article>
          } @empty {
            <p class="empty">No looks here.</p>
          }
        </div>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class AdminGalleryPage {
  private readonly api = inject(AdminApi);
  protected readonly looks = signal<AdminLook[] | null>(null);
  protected readonly tab = signal<Tab>('published');
  protected readonly busy = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));

  protected readonly tabs = computed(() => {
    const all = this.looks() ?? [];
    return [
      { id: 'published' as Tab, label: 'Published', count: all.filter((l) => l.status === 'published').length },
      { id: 'hidden' as Tab, label: 'Hidden', count: all.filter((l) => l.status === 'hidden').length },
    ];
  });
  protected readonly shown = computed(() => (this.looks() ?? []).filter((l) => l.status === this.tab()));

  constructor() {
    this.api.looks().then(
      (page) => this.looks.set(page.items),
      (e) => {
        this.looks.set([]);
        this.error.set(friendlyError(e));
      },
    );
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
  }

  protected mood(id: string): string {
    return lookMood(id);
  }

  protected room(value?: string): string {
    return roomLabel(value) || 'Any room';
  }

  protected async toggle(l: AdminLook, visible: boolean): Promise<void> {
    this.busy.set(l._id);
    this.error.set(null);
    try {
      await this.api.setVisible('designs', l._id, visible);
      this.looks.update((list) => (list ?? []).map((x) => (x._id === l._id ? { ...x, status: visible ? 'published' : 'hidden' } : x)));
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }
}
