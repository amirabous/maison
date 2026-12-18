import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { environment } from '../../../environments/environment';

/** How many pieces are in the bag, for "Bag (2)" in the header. */
@Injectable({ providedIn: 'root' })
export class CartCountStore {
  private readonly http = inject(HttpClient);
  private readonly _count = signal(0);
  readonly count = this._count.asReadonly();

  refresh(): void {
    this.http
      .get<{ items: { quantity: number }[] }>(`${environment.apiUrl}/cart`)
      .subscribe({
        next: (cart) => this._count.set(cart.items.reduce((sum, i) => sum + i.quantity, 0)),
        error: () => this._count.set(0),
      });
  }

  set(count: number): void {
    this._count.set(count);
  }

  clear(): void {
    this._count.set(0);
  }
}
