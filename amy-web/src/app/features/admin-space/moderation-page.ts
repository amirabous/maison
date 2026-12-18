import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, type AdminReview, type AdminStats } from '../../core/shop/admin.api';
import { adminLinks } from './admin-links';

type Tab = 'all' | 'visible' | 'hidden';

/** Moderation mockup: read the reviews and hide the ones that break the rules. */
@Component({
  selector: 'app-moderation-page',
  imports: [DatePipe, RouterLink, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">A hidden review no longer counts in the rating</span>
          <h1 class="display title">Review <span class="italic">moderation</span></h1>
        </div>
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

      @if (reviews() === null) {
        <p class="empty">Loading…</p>
      } @else {
        <div class="reviews">
          @for (r of shown(); track r._id) {
            <article class="review" [class.is-hidden]="r.status === 'hidden'">
              <div class="review__top">
                <span class="stars" [attr.aria-label]="r.rating + ' out of 5'">{{ stars(r.rating) }}</span>
                <span class="small muted">
                  {{ r.author?.name ?? 'Deleted account' }} · on
                  @if (r.targetType === 'product') {
                    <a class="link link--muted" [routerLink]="['/shop', r.targetId]">{{ r.targetName }}</a>
                  } @else {
                    <a class="link link--muted" [routerLink]="['/designers', r.targetId]">{{ r.targetName }}</a>
                  }
                  · {{ r.createdAt | date: 'd MMM y' }}
                </span>
              </div>
              @if (r.title) { <h2 class="display review__title">{{ r.title }}</h2> }
              <p class="review__body">{{ r.comment || 'No text — only stars.' }}</p>
              <div class="review__top">
                <span class="badge" [attr.data-tone]="r.status === 'hidden' ? 'bad' : 'ok'">{{ r.status === 'hidden' ? 'Hidden' : 'Visible' }}</span>
                @if (r.status === 'visible') {
                  <button type="button" class="b b--danger" [disabled]="busy() === r._id" (click)="toggle(r, false)">Hide</button>
                } @else {
                  <button type="button" class="b b--ghost" [disabled]="busy() === r._id" (click)="toggle(r, true)">Show again</button>
                }
              </div>
            </article>
          } @empty {
            <p class="empty">No reviews here.</p>
          }
        </div>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class ModerationPage {
  private readonly api = inject(AdminApi);
  protected readonly reviews = signal<AdminReview[] | null>(null);
  protected readonly tab = signal<Tab>('all');
  protected readonly busy = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));

  protected readonly tabs = computed(() => {
    const all = this.reviews() ?? [];
    return [
      { id: 'all' as Tab, label: 'All', count: all.length },
      { id: 'visible' as Tab, label: 'Visible', count: all.filter((r) => r.status === 'visible').length },
      { id: 'hidden' as Tab, label: 'Hidden', count: all.filter((r) => r.status === 'hidden').length },
    ];
  });
  protected readonly shown = computed(() => {
    const all = this.reviews() ?? [];
    return this.tab() === 'all' ? all : all.filter((r) => r.status === this.tab());
  });

  constructor() {
    this.api.reviews().then(
      (page) => this.reviews.set(page.items),
      (e) => {
        this.reviews.set([]);
        this.error.set(friendlyError(e));
      },
    );
    this.loadStats();
  }

  private loadStats(): void {
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
  }

  protected stars(n: number): string {
    return '★'.repeat(n) + '☆'.repeat(5 - n);
  }

  protected async toggle(r: AdminReview, visible: boolean): Promise<void> {
    this.busy.set(r._id);
    this.error.set(null);
    try {
      await this.api.setVisible('reviews', r._id, visible);
      this.reviews.update((list) => (list ?? []).map((x) => (x._id === r._id ? { ...x, status: visible ? 'visible' : 'hidden' } : x)));
      this.loadStats();
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }
}
