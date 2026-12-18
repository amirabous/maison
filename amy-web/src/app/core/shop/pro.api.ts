import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { PortfolioItem } from '../auth/user.model';
import type { Look } from './shop.models';

/** What a designer sends to publish a look on Discover. */
export interface LookInput {
  title: string;
  description: string;
  imageUrls: string[];
  room?: string;
  style?: string;
  products: string[];
  status: 'published' | 'hidden';
}

/** Calls only professionals make (portfolio of a designer). Profile changes go through AuthStore.updateMe. */
@Injectable({ providedIn: 'root' })
export class ProApi {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  addPortfolioItem(item: { title: string; description?: string; imageUrls?: string[] }): Promise<PortfolioItem> {
    return firstValueFrom(this.http.post<PortfolioItem>(`${this.api}/users/me/portfolio`, item));
  }

  updatePortfolioItem(id: string, changes: { title?: string; description?: string; imageUrls?: string[] }): Promise<PortfolioItem> {
    return firstValueFrom(this.http.patch<PortfolioItem>(`${this.api}/users/me/portfolio/${id}`, changes));
  }

  removePortfolioItem(id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`${this.api}/users/me/portfolio/${id}`));
  }

  // ── Looks on Discover ─────────────────────────────────────────────────────
  myLooks(): Promise<Look[]> {
    return firstValueFrom(this.http.get<Look[]>(`${this.api}/designs/mine`));
  }

  createLook(look: LookInput): Promise<Look> {
    return firstValueFrom(this.http.post<Look>(`${this.api}/designs`, look));
  }

  updateLook(id: string, changes: Partial<LookInput>): Promise<Look> {
    return firstValueFrom(this.http.patch<Look>(`${this.api}/designs/${id}`, changes));
  }

  removeLook(id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`${this.api}/designs/${id}`));
  }
}
