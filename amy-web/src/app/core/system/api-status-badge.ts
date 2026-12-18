import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { ApiStatusStore } from './api-status.store';

/** Small dot + text showing whether the backend is reachable. */
@Component({
  selector: 'app-api-status-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" class="badge" [attr.data-state]="store.state()" (click)="store.check()"
            title="Click to check again">
      <span class="dot" aria-hidden="true"></span>
      <span role="status">{{ store.label() }}</span>
    </button>
  `,
  styles: `
    @use 'tokens' as t;
    .badge {
      display: inline-flex; align-items: center; gap: t.$space-2;
      background: none; border: 0; padding: 0; cursor: pointer;
      font: inherit; font-size: 0.8rem; color: inherit;
    }
    .dot { width: 8px; height: 8px; border-radius: 50%; background: t.$text-muted; }
    [data-state='connected'] .dot { background: t.$success; }
    [data-state='offline'] .dot,
    [data-state='database-down'] .dot { background: t.$danger; }
  `,
})
export class ApiStatusBadge implements OnInit {
  protected readonly store = inject(ApiStatusStore);

  ngOnInit(): void {
    this.store.check();
  }
}
