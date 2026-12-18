import { ChangeDetectionStrategy, Component, model } from '@angular/core';
import type { RegisterRequest } from '../../core/auth/user.model';

export type ChosenRole = RegisterRequest['role'];

/** "I am joining as" — the I / II / III list from the Signup mockup. Use with [(role)]. */
@Component({
  selector: 'app-role-picker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <fieldset class="roles">
      <legend class="caption muted">I am joining as</legend>
      @for (r of roles; track r.value) {
        <label class="role" [class.role--on]="role() === r.value">
          <input type="radio" name="role" [value]="r.value" [checked]="role() === r.value" (change)="role.set(r.value)" />
          <span class="display italic role__n">{{ r.n }}</span>
          <span class="role__body">
            <span class="display role__title">{{ r.title }}</span>
            <span class="role__text">{{ r.text }}</span>
          </span>
        </label>
      }
    </fieldset>
  `,
  styles: `
    @use 'tokens' as t;
    .roles { display: flex; flex-direction: column; margin: 0; padding: 0; border: 0; }
    legend { padding-bottom: 16px; }
    .role {
      display: flex; gap: 20px; align-items: baseline; padding: 20px 0;
      border-top: 1px solid rgba(20, 18, 15, 0.15); cursor: pointer;
      input { accent-color: t.$ink; }
    }
    .role__n { width: 24px; font-size: 18px; color: t.$text-muted; }
    .role__body { display: flex; flex-direction: column; gap: 6px; flex: 1; }
    .role__title { font-size: 26px; color: t.$text-body; }
    .role--on .role__title { color: t.$ink; }
    .role__text { font-size: 13px; line-height: 1.6; color: t.$text-body; }
  `,
})
export class RolePicker {
  readonly role = model<ChosenRole>('client');

  protected readonly roles: { value: ChosenRole; n: string; title: string; text: string }[] = [
    { value: 'client', n: 'I', title: 'Client', text: 'Plan projects, compose moodboards, acquire pieces and book designers.' },
    { value: 'designer', n: 'II', title: 'Interior designer', text: 'Present your work and receive consultation requests.' },
    { value: 'atelier', n: 'III', title: 'Atelier or brand', text: 'Show your collection and fulfil orders from Amy clients.' },
  ];
}
