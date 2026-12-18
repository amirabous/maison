import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import type { AmyUser, Role } from '../../core/auth/user.model';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, type AdminStats } from '../../core/shop/admin.api';
import type { Paged } from '../../core/shop/shop.models';
import { adminLinks, ROLE_LABELS, USER_STATUS } from './admin-links';

/** Users mockup: everyone on Amy, with search and role filters. */
@Component({
  selector: 'app-users-page',
  imports: [DatePipe, RouterLink, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">{{ totalUsers() }} people</span>
          <h1 class="display title"><span class="italic">Users</span></h1>
        </div>
      </div>

      <div class="toolbar">
        <form class="search" role="search" (submit)="$event.preventDefault(); search(q.value)">
          <label class="visually-hidden" for="user-q">Search by name or email</label>
          <input #q id="user-q" class="field__input" type="search" placeholder="Search a name or an email" [value]="query()" />
          <button class="b b--ghost" type="submit">Search</button>
        </form>
        <div class="chips" role="group" aria-label="Filter by role">
          @for (c of roleChips(); track c.label) {
            <button type="button" class="chip" [class.is-on]="role() === c.role" [attr.aria-pressed]="role() === c.role" (click)="setRole(c.role)">
              {{ c.label }} {{ c.count }}
            </button>
          }
        </div>
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }
      @if (message(); as m) {
        <p class="notice" role="status">{{ m }}</p>
      }

      @if (page(); as p) {
        @if (p.items.length) {
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Joined</th><th></th></tr></thead>
              <tbody>
                @for (u of p.items; track u.id) {
                  <tr>
                    <td><span class="display">{{ u.name }}</span></td>
                    <td class="small">{{ u.email }}</td>
                    <td>{{ roles[u.role] }}</td>
                    <td><span class="badge" [attr.data-tone]="status[u.status].tone">{{ status[u.status].label }}</span></td>
                    <td class="small">{{ u.createdAt | date: 'd MMM y' }}</td>
                    <td>
                      @if (u.id === me()) {
                        <span class="small muted">You</span>
                      } @else {
                        @switch (u.status) {
                          @case ('pending') { <a class="link" routerLink="/admin/approvals">Review</a> }
                          @case ('suspended') { <button type="button" class="link" [disabled]="busy()" (click)="act(u, 'reactivate')">Reinstate</button> }
                          @default {
                            @if (u.role !== 'admin') {
                              <button type="button" class="link link--danger" [disabled]="busy()" (click)="act(u, 'suspend')">Suspend</button>
                            }
                          }
                        }
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="pager">
            <button type="button" class="link" [disabled]="p.page <= 1" (click)="load(p.page - 1)">← Previous</button>
            <span class="muted">Page {{ p.page }} of {{ p.totalPages || 1 }}</span>
            <button type="button" class="link" [disabled]="p.page >= p.totalPages" (click)="load(p.page + 1)">Next →</button>
          </div>
        } @else {
          <p class="empty">No one matches.</p>
        }
      } @else if (!error()) {
        <p class="empty">Loading…</p>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class UsersPage {
  private readonly api = inject(AdminApi);
  private readonly auth = inject(AuthStore);
  protected readonly me = computed(() => this.auth.user()?.id);
  protected readonly roles = ROLE_LABELS;
  protected readonly status = USER_STATUS;
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));
  protected readonly page = signal<Paged<AmyUser> | null>(null);
  protected readonly role = signal<Role | undefined>(undefined);
  protected readonly query = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);

  protected readonly totalUsers = computed(() => Object.values(this.stats()?.usersByRole ?? {}).reduce((a, b) => a + (b ?? 0), 0));
  protected readonly roleChips = computed(() => {
    const by = this.stats()?.usersByRole ?? {};
    return [
      { role: undefined, label: 'All', count: this.totalUsers() },
      ...(['client', 'designer', 'atelier', 'admin'] as Role[]).map((r) => ({ role: r as Role | undefined, label: ROLE_LABELS[r] + 's', count: by[r] ?? 0 })),
    ];
  });

  constructor() {
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
    this.load(1);
  }

  protected async load(pageNumber: number): Promise<void> {
    this.error.set(null);
    try {
      this.page.set(await this.api.users({ role: this.role(), q: this.query(), page: pageNumber }));
    } catch (e) {
      this.page.set(null);
      this.error.set(friendlyError(e));
    }
  }

  protected search(text: string): void {
    this.query.set(text.trim());
    this.load(1);
  }

  protected setRole(role: Role | undefined): void {
    this.role.set(role);
    this.load(1);
  }

  protected async act(u: AmyUser, action: 'suspend' | 'reactivate'): Promise<void> {
    this.busy.set(true);
    this.message.set(null);
    try {
      const updated = await this.api.userAction(u.id, action);
      this.page.update((p) => p && { ...p, items: p.items.map((x) => (x.id === u.id ? updated : x)) });
      this.message.set(`${u.name} is ${action === 'suspend' ? 'suspended — they can no longer use Amy' : 'active again'}.`);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
