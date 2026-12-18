import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthStore } from '../../auth/auth.store';
import { Bell } from '../bell/bell';

export interface SpaceLink {
  path: string;
  label: string;
  /** A small number next to the link (e.g. 3 new requests). */
  count?: number;
  /** true = active only on this exact address (for the Overview link). */
  exact?: boolean;
}

/**
 * The frame of the designer, atelier and admin spaces (DesignerDash, Vendor and AdminDash mockups):
 * a dark menu on the left, the page on the right. Use it as <app-space-shell title="Designer studio" [links]="…">page</app-space-shell>.
 */
@Component({
  selector: 'app-space-shell',
  imports: [RouterLink, RouterLinkActive, Bell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="shell">
      <aside class="side" [class.side--admin]="admin()">
        <a routerLink="/" class="side__logo">AMY</a>
        <span class="side__title">{{ title() }}</span>
        <app-bell class="side__bell" tone="dark" align="left" />
        <nav class="side__nav" [attr.aria-label]="title()">
          @for (link of links(); track link.path) {
            <a [routerLink]="link.path" routerLinkActive="is-active" [routerLinkActiveOptions]="{ exact: !!link.exact }"
               ariaCurrentWhenActive="page" #rla="routerLinkActive">
              {{ link.label }}
              @if (rla.isActive) {
                <span aria-hidden="true">—</span>
              } @else if (link.count) {
                <span class="side__count">{{ link.count }}</span>
              }
            </a>
          }
        </nav>
        <div class="side__me">
          @if (auth.user()?.avatarUrl; as src) {
            <img class="side__avatar side__avatar--img" [src]="src" alt="" />
          } @else {
            <span class="side__avatar" aria-hidden="true">{{ initial() }}</span>
          }
          <div class="side__who">
            <span>{{ auth.user()?.name }}</span>
            <span class="side__small">{{ subtitle() }}</span>
          </div>
        </div>
        <div class="side__foot">
          <a routerLink="/account">Account</a>
          <button type="button" (click)="signOut()">Sign out</button>
        </div>
      </aside>
      <main class="page">
        <ng-content />
      </main>
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    .shell { min-height: 100vh; display: flex; flex-wrap: wrap; align-items: stretch; background: t.$bone; }

    .side {
      flex: 0 0 270px;
      padding: 32px 0;
      display: flex;
      flex-direction: column;
      background: t.$night;
      color: t.$bone;
      @media (max-width: 800px) { flex: 1 1 100%; padding: 20px 0 8px; }
    }
    .side__logo {
      padding: 0 28px;
      font-family: t.$font-display;
      font-size: 24px;
      letter-spacing: 0.45em;
      text-decoration: none;
      color: t.$bone;
    }
    .side__title, .side__count, .side__small {
      font-size: 9px;
      font-weight: t.$weight-regular;
      letter-spacing: 0.3em;
      text-transform: uppercase;
      color: rgba(236, 232, 225, 0.5);
    }
    .side__bell { margin: -28px 28px 20px; font-size: 13px; color: rgba(236, 232, 225, 0.75); @media (max-width: 800px) { margin: 0 28px 8px; } }
    .side__title { padding: 10px 28px 40px; .side--admin & { color: t.$admin-gold; } @media (max-width: 800px) { padding-bottom: 16px; } }
    .side__count { padding: 3px 7px; border: 1px solid rgba(236, 232, 225, 0.3); color: t.$bone; letter-spacing: 0.1em; }

    .side__nav {
      display: flex;
      flex-direction: column;
      @media (max-width: 800px) { flex-direction: row; flex-wrap: wrap; padding: 0 16px; }
      a {
        display: flex;
        justify-content: space-between;
        align-items: center;
        gap: 12px;
        min-height: 46px;
        padding: 0 28px;
        font-size: 14px;
        text-decoration: none;
        color: rgba(236, 232, 225, 0.6);
        &:hover, &.is-active { color: t.$bone; }
        @media (max-width: 800px) { padding: 0 12px; }
      }
    }

    .side__me {
      margin-top: auto;
      padding: 24px 28px 0;
      display: flex;
      gap: 14px;
      align-items: center;
      border-top: 1px solid rgba(236, 232, 225, 0.12);
      @media (max-width: 800px) { display: none; }
    }
    .side__avatar--img { object-fit: cover; }
    .side__avatar {
      flex: 0 0 40px;
      width: 40px;
      height: 40px;
      border-radius: 50%;
      display: flex;
      align-items: center;
      justify-content: center;
      background: rgba(236, 232, 225, 0.12);
      font-family: t.$font-display;
      font-size: 18px;
    }
    .side__who { display: flex; flex-direction: column; gap: 4px; font-size: 14px; }
    .side__foot {
      padding: 16px 28px 0;
      display: flex;
      gap: 20px;
      @media (max-width: 800px) { padding: 0 28px; }
      a, button {
        min-height: t.$touch-target;
        padding: 0;
        border: 0;
        background: none;
        font: t.$weight-regular 9px t.$font-body;
        letter-spacing: 0.3em;
        text-transform: uppercase;
        text-decoration: none;
        color: rgba(236, 232, 225, 0.55);
        cursor: pointer;
        display: inline-flex;
        align-items: center;
        &:hover { color: t.$bone; }
      }
    }

    .page {
      flex: 1 1 640px;
      min-width: 0;
      padding: 56px 56px 96px;
      display: flex;
      flex-direction: column;
      gap: 48px;
      @media (max-width: 800px) { padding: 32px t.$gutter-phone 72px; gap: 36px; }
    }
  `,
})
export class SpaceShell {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  readonly title = input.required<string>();
  readonly links = input.required<SpaceLink[]>();
  readonly admin = input(false);

  protected readonly initial = computed(() => (this.auth.user()?.name ?? '?')[0].toUpperCase());
  protected readonly subtitle = computed(() => {
    const u = this.auth.user();
    const city = u?.designerProfile?.city ?? u?.atelierProfile?.city;
    return [city, u?.status === 'active' ? 'approved' : u?.status].filter(Boolean).join(' · ');
  });

  protected async signOut(): Promise<void> {
    await this.auth.signOut();
    await this.router.navigateByUrl('/');
  }
}
