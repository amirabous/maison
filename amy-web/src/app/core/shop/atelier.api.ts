import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { DiaryStep, MyPiece, Order, OrderItemStatus, Paged, Sale } from './shop.models';

export interface PieceInput {
  category: string;
  name: string;
  description: string;
  priceCents: number;
  stock: number;
  style?: string;
  material?: string;
  color?: string;
  dimensionsCm?: { width?: number; height?: number; depth?: number };
  status?: 'active' | 'archived';
  /** Photo addresses; the first one is the cover. */
  imageUrls?: string[];
}

/** Calls of the atelier space: its pieces and the orders it must ship. */
@Injectable({ providedIn: 'root' })
export class AtelierApi {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  myPieces(): Promise<Paged<MyPiece>> {
    return firstValueFrom(this.http.get<Paged<MyPiece>>(`${this.api}/products/mine`, { params: { limit: 100 } }));
  }

  /** One of my pieces (from my list, so archived ones work too). */
  async myPiece(id: string): Promise<MyPiece | undefined> {
    return (await this.myPieces()).items.find((p) => p._id === id);
  }

  createPiece(input: PieceInput): Promise<MyPiece> {
    return firstValueFrom(this.http.post<MyPiece>(`${this.api}/products`, input));
  }

  updatePiece(id: string, changes: Partial<PieceInput>): Promise<MyPiece> {
    return firstValueFrom(this.http.patch<MyPiece>(`${this.api}/products/${id}`, changes));
  }

  sales(status?: OrderItemStatus): Promise<Paged<Sale>> {
    let params = new HttpParams().set('limit', 100);
    if (status) params = params.set('status', status);
    return firstValueFrom(this.http.get<Paged<Sale>>(`${this.api}/orders/sales`, { params }));
  }

  /** Moves one of my items forward: pending → shipped → delivered. */
  updateItem(orderId: string, itemId: string, status: 'shipped' | 'delivered', shipping?: { carrier?: string; trackingNumber?: string }): Promise<Order> {
    return firstValueFrom(this.http.patch<Order>(`${this.api}/orders/${orderId}/items/${itemId}`, { status, ...shipping }));
  }

  /** Adds a page to the workshop diary of one of my order items (the client is told). */
  addDiary(orderId: string, itemId: string, entry: { step: DiaryStep; note: string; imageUrl?: string }): Promise<Order> {
    return firstValueFrom(this.http.post<Order>(`${this.api}/orders/${orderId}/items/${itemId}/diary`, entry));
  }
}
