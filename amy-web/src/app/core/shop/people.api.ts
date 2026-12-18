import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { Appointment, Designer, Favorite, Paged, ProjectSummary, Review } from './shop.models';

export interface DesignerFilters {
  city?: string;
  specialty?: string;
  maxRate?: number;
  page?: number;
  limit?: number;
}

export interface AppointmentRequest {
  designer: string;
  project?: string;
  startsAt: string;
  durationMinutes: number;
  mode: 'in_person' | 'video';
  message: string;
}

/** Calls for designers, favorites, appointments and reviews. */
@Injectable({ providedIn: 'root' })
export class PeopleApi {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  // ── Designers (public) ────────────────────────────────────────────────────
  designers(filters: DesignerFilters = {}): Promise<Paged<Designer>> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== '') params = params.set(key, String(value));
    }
    return firstValueFrom(this.http.get<Paged<Designer>>(`${this.api}/designers`, { params }));
  }

  designer(id: string): Promise<Designer> {
    return firstValueFrom(this.http.get<Designer>(`${this.api}/designers/${id}`));
  }

  designerReviews(id: string): Promise<Paged<Review>> {
    const params = { targetType: 'designer', targetId: id, limit: 3 };
    return firstValueFrom(this.http.get<Paged<Review>>(`${this.api}/reviews`, { params }));
  }

  // ── Favorites ─────────────────────────────────────────────────────────────
  favorites(): Promise<Favorite[]> {
    return firstValueFrom(this.http.get<Favorite[]>(`${this.api}/favorites`));
  }

  setFavorite(type: Favorite['targetType'], id: string, on: boolean): Promise<unknown> {
    const url = `${this.api}/favorites/${type}/${id}`;
    return firstValueFrom(on ? this.http.put(url, {}) : this.http.delete(url));
  }

  // ── Appointments ──────────────────────────────────────────────────────────
  appointments(): Promise<Paged<Appointment>> {
    return firstValueFrom(this.http.get<Paged<Appointment>>(`${this.api}/appointments`, { params: { limit: 100 } }));
  }

  requestAppointment(request: AppointmentRequest): Promise<Appointment> {
    return firstValueFrom(this.http.post<Appointment>(`${this.api}/appointments`, request));
  }

  appointmentAction(id: string, action: 'accept' | 'decline' | 'complete' | 'cancel', note?: string): Promise<Appointment> {
    return firstValueFrom(this.http.post<Appointment>(`${this.api}/appointments/${id}/${action}`, { note }));
  }

  // ── Projects (for "link a project" when booking) ─────────────────────────
  myProjects(): Promise<ProjectSummary[]> {
    return firstValueFrom(this.http.get<ProjectSummary[]>(`${this.api}/projects`));
  }

  // ── Reviews ───────────────────────────────────────────────────────────────
  writeReview(review: {
    targetType: 'product' | 'designer';
    targetId: string;
    rating: number;
    title: string;
    comment: string;
  }): Promise<Review> {
    return firstValueFrom(this.http.post<Review>(`${this.api}/reviews`, review));
  }
}
