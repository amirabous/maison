import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, type AdminStats } from '../../core/shop/admin.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { adminLinks } from './admin-links';

/** Amy takes 15% of every sale. */
const COMMISSION = 0.15;

/** AdminDash mockup: "The house, today". */
@Component({
  selector: 'app-admin-dash-page',
  imports: [RouterLink, DatePipe, PricePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">{{ today | date: 'EEEE d MMMM y' }} · Good day, {{ firstName() }}</span>
          <h1 class="display title">The house, <span class="italic">today</span></h1>
        </div>
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }

      @if (stats(); as s) {
        <span class="label">The last 30 days</span>
        <div class="kpis">
          <div class="kpi"><span class="label">Sales</span><span class="display kpi__value">{{ s.last30.salesCents | price }}</span><span class="kpi__note">paid orders</span></div>
          <div class="kpi"><span class="label">Orders</span><span class="display kpi__value">{{ s.last30.orders }}</span><span class="kpi__note">{{ s.ordersByStatus['paid'] ?? 0 }} to be delivered</span></div>
          <div class="kpi"><span class="label">Consultations</span><span class="display kpi__value">{{ s.last30.consultations }}</span><span class="kpi__note">requested</span></div>
          <div class="kpi"><span class="label">New clients</span><span class="display kpi__value">{{ s.last30.newClients }}</span><span class="kpi__note">{{ s.usersByRole.client ?? 0 }} in all</span></div>
          <div class="kpi kpi--alert"><span class="label">Commission · 15%</span><span class="display kpi__value">{{ s.last30.salesCents * commission | price }}</span><span class="kpi__note">Amy's share</span></div>
        </div>

        <div class="cols">
          <section class="section">
            <div class="section__head"><h2 class="display subtitle">Needs <span class="italic">you</span></h2></div>
            <div class="needs">
              @for (n of needs(); track n.path) {
                <a class="needs__row" [routerLink]="n.path">
                  <span class="display needs__count">{{ n.count }}</span>
                  <span class="needs__text"><span>{{ n.title }}</span><span class="small muted">{{ n.note }}</span></span>
                  <span aria-hidden="true">→</span>
                </a>
              }
            </div>
          </section>

          <section class="section">
            <div class="section__head">
              <h2 class="display subtitle">Sales by <span class="italic">week</span></h2>
              <span class="label">6 weeks</span>
            </div>
            <div class="bars" role="img" [attr.aria-label]="barsLabel()">
              @for (w of s.weeks; track w.start; let last = $last) {
                <div class="bars__col">
                  <span class="bars__value">{{ w.totalCents ? (w.totalCents | price) : '' }}</span>
                  <span class="bars__bar" [class.is-last]="last" [style.height.%]="barHeight(w.totalCents)"></span>
                </div>
              }
            </div>
            <div class="bars__labels" aria-hidden="true">
              @for (w of s.weeks; track w.start; let last = $last) {
                <span>{{ last ? 'This week' : (w.start | date: 'd MMM') }}</span>
              }
            </div>

            <div class="section__head"><span class="label">Top ateliers · 6 weeks</span></div>
            @for (a of s.topAteliers; track a.name; let i = $index) {
              <div class="agenda">
                <span class="display agenda__time">{{ i + 1 }}</span>
                <span class="agenda__who"><span>{{ a.name }}</span><span class="small muted">{{ a.totalCents | price }} sold</span></span>
              </div>
            } @empty {
              <p class="empty">No sales in the last six weeks yet.</p>
            }
          </section>
        </div>

        <div class="kpis">
          <div class="kpi"><span class="label">Designers</span><span class="display kpi__value">{{ s.usersByRole.designer ?? 0 }}</span></div>
          <div class="kpi"><span class="label">Ateliers</span><span class="display kpi__value">{{ s.usersByRole.atelier ?? 0 }}</span></div>
          <div class="kpi"><span class="label">Pieces in the shop</span><span class="display kpi__value">{{ s.activeProducts }}</span></div>
          <div class="kpi"><span class="label">All-time sales</span><span class="display kpi__value">{{ s.revenueCents | price }}</span></div>
        </div>
      } @else if (!error()) {
        <p class="empty">Loading…</p>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class AdminDashPage {
  private readonly api = inject(AdminApi);
  private readonly auth = inject(AuthStore);
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));
  protected readonly today = new Date();
  protected readonly commission = COMMISSION;
  protected readonly firstName = computed(() => (this.auth.user()?.name ?? '').split(' ')[0]);

  protected readonly needs = computed(() => {
    const s = this.stats();
    if (!s) return [];
    return [
      { path: '/admin/approvals', count: s.pendingApprovals, title: 'Applications waiting', note: 'Designers and ateliers who want to join' },
      { path: '/admin/orders', count: s.ordersByStatus['paid'] ?? 0, title: 'Paid orders on their way', note: 'Ateliers still have to deliver them' },
      { path: '/admin/moderation', count: s.hiddenReviews, title: 'Hidden reviews', note: 'Check them again or show them' },
      { path: '/admin/gallery', count: s.usersByRole.designer ?? 0, title: 'Designers publishing looks', note: 'Look after the Discover gallery' },
    ];
  });

  private readonly maxWeek = computed(() => Math.max(1, ...(this.stats()?.weeks ?? []).map((w) => w.totalCents)));
  protected barHeight(cents: number): number {
    return Math.round((cents / this.maxWeek()) * 100);
  }
  protected barsLabel(): string {
    const weeks = this.stats()?.weeks ?? [];
    return 'Sales per week, oldest first: ' + weeks.map((w) => `${Math.round(w.totalCents / 100)} TND`).join(', ');
  }

  constructor() {
    this.api.stats().then(
      (s) => this.stats.set(s),
      (e) => this.error.set(friendlyError(e)),
    );
  }
}
