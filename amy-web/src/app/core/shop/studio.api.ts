import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CartCountStore } from '../cart/cart-count.store';
import type { BoardItem, Budget, CartView, Expense, Look, Paged, Project } from './shop.models';

export interface LookFilters {
  room?: string;
  style?: string;
  author?: string;
  page?: number;
  limit?: number;
}

export interface ProjectInput {
  name: string;
  room?: string;
  style?: string;
  description?: string;
  budgetCents?: number;
  status?: Project['status'];
}

export type ExpenseInput = Pick<Expense, 'label' | 'category' | 'amountCents' | 'paid'> & { date?: string };

/** Discover looks and the client's Studio projects (moodboard, budget, expenses). */
@Injectable({ providedIn: 'root' })
export class StudioApi {
  private readonly http = inject(HttpClient);
  private readonly cartCount = inject(CartCountStore);
  private readonly api = environment.apiUrl;

  // ── Discover ──────────────────────────────────────────────────────────────
  looks(filters: LookFilters = {}): Promise<Paged<Look>> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== '') params = params.set(key, String(value));
    }
    return firstValueFrom(this.http.get<Paged<Look>>(`${this.api}/designs`, { params }));
  }

  look(id: string): Promise<Look> {
    return firstValueFrom(this.http.get<Look>(`${this.api}/designs/${id}`));
  }

  // ── Projects ──────────────────────────────────────────────────────────────
  projects(): Promise<Project[]> {
    return firstValueFrom(this.http.get<Project[]>(`${this.api}/projects`));
  }

  project(id: string): Promise<Project> {
    return firstValueFrom(this.http.get<Project>(`${this.api}/projects/${id}`));
  }

  createProject(input: ProjectInput): Promise<Project> {
    return firstValueFrom(this.http.post<Project>(`${this.api}/projects`, input));
  }

  updateProject(id: string, changes: Partial<ProjectInput>): Promise<Project> {
    return firstValueFrom(this.http.patch<Project>(`${this.api}/projects/${id}`, changes));
  }

  deleteProject(id: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`${this.api}/projects/${id}`));
  }

  budget(id: string): Promise<Budget> {
    return firstValueFrom(this.http.get<Budget>(`${this.api}/projects/${id}/budget`));
  }

  /** Saves the whole board (the API replaces it). Full objects are turned back into ids. */
  saveBoard(id: string, items: BoardItem[]): Promise<BoardItem[]> {
    const plain = items.map(({ _id, product, design, ...rest }) => ({
      ...rest,
      ...(product && { product: typeof product === 'string' ? product : product._id }),
      ...(design && { design: typeof design === 'string' ? design : design._id }),
    }));
    return firstValueFrom(this.http.put<BoardItem[]>(`${this.api}/projects/${id}/moodboard`, { items: plain }));
  }

  /** "Add board to bag": every piece on the board that is in stock. */
  async boardToBag(id: string): Promise<{ added: number; skipped: number }> {
    const result = await firstValueFrom(
      this.http.post<{ added: number; skipped: number; cart: CartView }>(`${this.api}/projects/${id}/moodboard/add-to-cart`, {}),
    );
    this.cartCount.set(result.cart.items.reduce((n, l) => n + l.quantity, 0));
    return result;
  }

  addExpense(id: string, expense: ExpenseInput): Promise<Expense> {
    return firstValueFrom(this.http.post<Expense>(`${this.api}/projects/${id}/expenses`, expense));
  }

  updateExpense(id: string, expenseId: string, changes: Partial<ExpenseInput>): Promise<Expense> {
    return firstValueFrom(this.http.patch<Expense>(`${this.api}/projects/${id}/expenses/${expenseId}`, changes));
  }

  deleteExpense(id: string, expenseId: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`${this.api}/projects/${id}/expenses/${expenseId}`));
  }

  /** Puts pieces on a project's board (used by "Add to a project"), next to what is already there. */
  async addPiecesToBoard(projectId: string, productIds: string[]): Promise<void> {
    const project = await this.project(projectId);
    const board = project.moodboard ?? [];
    const top = board.reduce((max, i) => Math.max(max, i.y + i.height), 0);
    const added: BoardItem[] = productIds.map((product, i) => ({
      type: 'furniture',
      product,
      x: 20 + (i % 3) * 240,
      y: top + 20 + Math.floor(i / 3) * 300,
      width: 220,
      height: 270,
      z: board.length + i,
    }));
    await this.saveBoard(projectId, [...board, ...added]);
  }
}
