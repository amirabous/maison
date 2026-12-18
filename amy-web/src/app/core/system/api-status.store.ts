import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { HealthResponse } from '../models/health';

export type ApiState = 'checking' | 'connected' | 'database-down' | 'offline';

/**
 * A "store" = a service that owns a piece of state as signals.
 *
 * - `_state` is private and writable: only this class can change it.
 * - `state` is the public, read-only view that components read.
 * - `computed()` values update automatically when `_state` changes.
 *
 * Every feature store in AMY follows this same pattern (no NgRx needed).
 */
@Injectable({ providedIn: 'root' })
export class ApiStatusStore {
  private readonly http = inject(HttpClient);

  private readonly _state = signal<ApiState>('checking');
  readonly state = this._state.asReadonly();
  readonly isConnected = computed(() => this._state() === 'connected');
  readonly label = computed(() => LABELS[this._state()]);

  check(): void {
    this._state.set('checking');
    // The URL is relative: the dev proxy (proxy.conf.json) forwards /api to the Express API on :8090.
    this.http.get<HealthResponse>('/api/v1/health').subscribe({
      next: (res) => this._state.set(res.database === 'UP' ? 'connected' : 'database-down'),
      error: () => this._state.set('offline'),
    });
  }
}

const LABELS: Record<ApiState, string> = {
  checking: 'Checking API…',
  connected: 'API connected',
  'database-down': 'API up, database unreachable',
  offline: 'API offline',
};
