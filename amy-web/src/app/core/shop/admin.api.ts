import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { AmyUser, Role, UserStatus } from '../auth/user.model';
import type { Category, Look, Order, Paged } from './shop.models';

/** The numbers on the admin overview (GET /admin/stats). */
export interface AdminStats {
  usersByRole: Partial<Record<Role, number>>;
  pendingApprovals: number;
  activeProducts: number;
  ordersByStatus: Partial<Record<string, number>>;
  revenueCents: number;
  last30: { salesCents: number; orders: number; consultations: number; newClients: number };
  weeks: { start: string; totalCents: number }[];
  topAteliers: { name: string; totalCents: number }[];
  hiddenReviews: number;
}

export interface AdminReview {
  _id: string;
  rating: number;
  title?: string;
  comment: string;
  status: 'visible' | 'hidden';
  targetType: 'product' | 'designer';
  targetId: string;
  targetName: string;
  author: { name: string; email: string } | null;
  createdAt: string;
}

export interface AdminLook extends Look {
  status: 'published' | 'hidden';
}

export interface AdminOrder extends Omit<Order, 'items'> {
  user: { name: string; email: string } | null;
  items: (Omit<Order['items'][number], 'atelier'> & { atelier: { name: string; atelierProfile?: { shopName?: string } } | null })[];
}

export interface CatalogUsage {
  categories: Record<string, number>;
  styles: Record<string, number>;
  categoryCount: number;
}

export type UserAction = 'approve' | 'reject' | 'request_info' | 'suspend' | 'reactivate';
export type DecisionKind = 'approve' | 'reject' | 'request_info';

export interface MessageDraft {
  text: string;
  /** true = written by Gemini; false = the ready-made text. */
  ai: boolean;
  /** false = no GEMINI_API_KEY in .env. */
  aiAvailable: boolean;
}

/** Everything only an admin can do (routes under /api/v1/admin, plus categories). */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  private get<T>(path: string, params: Record<string, string | number | undefined> = {}): Promise<T> {
    const clean = Object.fromEntries(Object.entries(params).filter(([, v]) => v !== undefined && v !== '')) as Record<string, string>;
    return firstValueFrom(this.http.get<T>(`${this.api}${path}`, { params: clean }));
  }

  stats(): Promise<AdminStats> {
    return this.get('/admin/stats');
  }

  // ── people ──
  approvals(): Promise<AmyUser[]> {
    return this.get('/admin/approvals');
  }

  users(filter: { role?: Role; status?: UserStatus; q?: string; page?: number; limit?: number } = {}): Promise<Paged<AmyUser>> {
    return this.get('/admin/users', { limit: 20, ...filter });
  }

  userAction(id: string, action: UserAction, reason?: string): Promise<AmyUser> {
    return firstValueFrom(this.http.post<AmyUser>(`${this.api}/admin/users/${id}/${action}`, reason ? { reason } : {}));
  }

  /** Gemini writes a draft of the message to an applicant (the admin edits it before sending). */
  draftMessage(id: string, kind: DecisionKind, notes = ''): Promise<MessageDraft> {
    return firstValueFrom(this.http.post<MessageDraft>(`${this.api}/admin/users/${id}/draft-message`, { kind, notes }));
  }

  // ── content ──
  reviews(status?: 'visible' | 'hidden'): Promise<Paged<AdminReview>> {
    return this.get('/admin/reviews', { status, limit: 100 });
  }

  looks(status?: 'published' | 'hidden'): Promise<Paged<AdminLook>> {
    return this.get('/admin/designs', { status, limit: 100 });
  }

  /** Hide or show a review, a look ("designs") or a piece ("products"). */
  setVisible(kind: 'reviews' | 'designs' | 'products', id: string, visible: boolean): Promise<unknown> {
    return firstValueFrom(this.http.post(`${this.api}/admin/${kind}/${id}/${visible ? 'show' : 'hide'}`, {}));
  }

  orders(status?: string): Promise<Paged<AdminOrder>> {
    return this.get('/admin/orders', { status, limit: 100 });
  }

  // ── catalog ──
  usage(): Promise<CatalogUsage> {
    return this.get('/admin/catalog-usage');
  }

  createCategory(input: { name: string; slug: string; parent?: string | null }): Promise<Category> {
    return firstValueFrom(this.http.post<Category>(`${this.api}/categories`, input));
  }

  updateCategory(id: string, input: { name?: string; slug?: string; parent?: string | null }): Promise<Category> {
    return firstValueFrom(this.http.patch<Category>(`${this.api}/categories/${id}`, input));
  }

  deleteCategory(id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`${this.api}/categories/${id}`));
  }
}

/** "Living room" → "living-room" (the short name used in web addresses). */
export function slugify(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}
