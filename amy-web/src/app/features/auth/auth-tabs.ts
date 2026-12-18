import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

/** The "SIGN IN · JOIN AMY" tabs at the top of the forms (from the mockups). */
@Component({
  selector: 'app-auth-tabs',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="tabs" aria-label="Sign in or join">
      <a routerLink="/login" class="caption" [class.active]="active() === 'login'"
         [attr.aria-current]="active() === 'login' ? 'page' : null">Sign in</a>
      <a routerLink="/signup" class="caption" [class.active]="active() === 'signup'"
         [attr.aria-current]="active() === 'signup' ? 'page' : null">Join Amy</a>
    </nav>
  `,
  styles: `
    @use 'tokens' as t;
    .tabs { display: flex; gap: 36px; }
    a {
      padding: 12px 0; font-size: 11px; text-decoration: none; color: t.$text-muted;
      border-bottom: 1px solid transparent;
      &.active { color: t.$ink; border-bottom-color: t.$ink; }
    }
  `,
})
export class AuthTabs {
  readonly active = input.required<'login' | 'signup'>();
}
