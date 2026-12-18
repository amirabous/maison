import { HttpClient } from '@angular/common/http';
import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthStore } from '../auth/auth.store';

export interface AmyNotification {
  _id: string;
  title: string;
  body: string;
  link?: string;
  read: boolean;
  createdAt: string;
}

/** The bell: my latest notifications, refreshed every minute while I am signed in. */
@Injectable({ providedIn: 'root' })
export class NotificationStore {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthStore);
  private readonly url = `${environment.apiUrl}/notifications`;
  private timer: ReturnType<typeof setInterval> | null = null;

  private readonly _items = signal<AmyNotification[]>([]);
  private readonly _unread = signal(0);
  readonly items = this._items.asReadonly();
  readonly unread = this._unread.asReadonly();
  readonly hasAny = computed(() => this._items().length > 0);

  constructor() {
    // Signed in (even while waiting for approval) → load and keep checking; signed out → forget.
    effect(() => {
      const signedIn = this.auth.state() === 'ready';
      if (signedIn && !this.timer) {
        void this.refresh();
        this.timer = setInterval(() => void this.refresh(), 60_000);
      } else if (!signedIn && this.timer) {
        clearInterval(this.timer);
        this.timer = null;
        this._items.set([]);
        this._unread.set(0);
      }
    });
  }

  async refresh(): Promise<void> {
    try {
      const res = await firstValueFrom(this.http.get<{ items: AmyNotification[]; unread: number }>(this.url));
      this._items.set(res.items);
      this._unread.set(res.unread);
    } catch {
      // the bell is not important enough to show an error
    }
  }

  async markRead(n: AmyNotification): Promise<void> {
    if (n.read) return;
    this._items.update((list) => list.map((x) => (x._id === n._id ? { ...x, read: true } : x)));
    this._unread.update((u) => Math.max(0, u - 1));
    await firstValueFrom(this.http.post(`${this.url}/${n._id}/read`, {})).catch(() => undefined);
  }

  async readAll(): Promise<void> {
    this._items.update((list) => list.map((x) => ({ ...x, read: true })));
    this._unread.set(0);
    await firstValueFrom(this.http.post(`${this.url}/read-all`, {})).catch(() => undefined);
  }
}
