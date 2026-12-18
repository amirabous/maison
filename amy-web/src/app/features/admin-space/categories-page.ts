import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, slugify, type AdminStats, type CatalogUsage } from '../../core/shop/admin.api';
import { ShopApi } from '../../core/shop/shop.api';
import type { Category } from '../../core/shop/shop.models';
import { ROOMS } from '../discover/discover-data';
import { adminLinks } from './admin-links';

/** Categories mockup: the shelves of the shop, the styles and the rooms. */
@Component({
  selector: 'app-categories-page',
  imports: [ReactiveFormsModule, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">How the shop is organised</span>
          <h1 class="display title">Categories <span class="italic">&amp; styles</span></h1>
        </div>
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }
      @if (message(); as m) {
        <p class="notice" role="status">{{ m }}</p>
      }

      <div class="cols">
        <section class="section">
          <div class="section__head">
            <h2 class="display subtitle">Categories</h2>
            <span class="label">{{ categories().length }}</span>
          </div>
          <div class="cat-list">
            @for (c of ordered(); track c._id) {
              <div class="cat" [class.cat--child]="!!c.parent">
                @if (editing() === c._id) {
                  <form class="cat__name" (submit)="$event.preventDefault(); rename(c, name.value)">
                    <label class="visually-hidden" [for]="'cat-' + c._id">New name</label>
                    <input #name class="field__input cat__input" [id]="'cat-' + c._id" [value]="c.name" maxlength="80" />
                  </form>
                  <button type="button" class="link" (click)="rename(c, name.value)">Save</button>
                  <button type="button" class="link link--muted" (click)="editing.set(null)">Cancel</button>
                } @else {
                  <span class="cat__name"><span class="display">{{ c.name }}</span><span class="small muted">/{{ c.slug }}</span></span>
                  <span class="cat__count">{{ count(c) }} pieces</span>
                  <button type="button" class="link" (click)="editing.set(c._id)">Rename</button>
                  <button type="button" class="link link--danger" [disabled]="!canDelete(c)"
                          [attr.title]="canDelete(c) ? null : 'Only an empty category can be deleted'" (click)="remove(c)">Delete</button>
                }
              </div>
            } @empty {
              <p class="empty">No categories yet.</p>
            }
          </div>

          <form class="card" [formGroup]="form" (ngSubmit)="create()">
            <span class="label label--ink">New category</span>
            <label class="field">
              <span class="label">Name</span>
              <input class="field__input" formControlName="name" maxlength="80" placeholder="Lighting" />
              @if (form.controls.name.touched && form.controls.name.invalid) {
                <span class="field__error">At least 2 letters.</span>
              }
            </label>
            <label class="field">
              <span class="label">Inside (optional)</span>
              <select class="field__input" formControlName="parent">
                <option value="">— A main category —</option>
                @for (c of mainCategories(); track c._id) { <option [value]="c._id">{{ c.name }}</option> }
              </select>
            </label>
            <div><button class="b" type="submit" [disabled]="busy()">Add the category</button></div>
          </form>
        </section>

        <section class="section">
          <div class="section__head"><h2 class="display subtitle">Styles</h2></div>
          <p class="small muted">The styles ateliers choose for their pieces, and how many pieces use each.</p>
          <div class="chips">
            @for (s of styles(); track s.name) {
              <span class="chip">{{ s.name }} · {{ s.count }}</span>
            } @empty {
              <span class="small muted">No styles in use yet.</span>
            }
          </div>

          <div class="section__head"><h2 class="display subtitle">Rooms</h2></div>
          <p class="small muted">Used by the Discover looks and the clients' projects.</p>
          <p>{{ rooms }}</p>
        </section>
      </div>
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class CategoriesPage {
  private readonly api = inject(AdminApi);
  private readonly shop = inject(ShopApi);
  protected readonly categories = signal<Category[]>([]);
  protected readonly usage = signal<CatalogUsage | null>(null);
  protected readonly editing = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));
  protected readonly rooms = ROOMS.map((r) => r.label).join(' · ');

  protected readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.minLength(2)] }),
    parent: new FormControl('', { nonNullable: true }),
  });

  protected readonly mainCategories = computed(() => this.categories().filter((c) => !c.parent));
  /** Main categories, each followed by its sub-categories. */
  protected readonly ordered = computed(() => {
    const all = this.categories();
    return this.mainCategories().flatMap((m) => [m, ...all.filter((c) => c.parent === m._id)]);
  });
  protected readonly styles = computed(() =>
    Object.entries(this.usage()?.styles ?? {})
      .map(([name, count]) => ({ name, count }))
      .sort((a, b) => b.count - a.count),
  );

  constructor() {
    this.reload();
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
  }

  private async reload(): Promise<void> {
    try {
      const [list, usage] = await Promise.all([this.shop.categories(), this.api.usage()]);
      this.categories.set(list);
      this.usage.set(usage);
    } catch (e) {
      this.error.set(friendlyError(e));
    }
  }

  protected count(c: Category): number {
    return this.usage()?.categories[c._id] ?? 0;
  }

  protected canDelete(c: Category): boolean {
    return this.count(c) === 0 && !this.categories().some((x) => x.parent === c._id);
  }

  private async run(job: () => Promise<unknown>, done: string): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      await job();
      this.message.set(done);
      await this.reload();
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected create(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { name, parent } = this.form.getRawValue();
    this.run(async () => {
      await this.api.createCategory({ name: name.trim(), slug: slugify(name), parent: parent || null });
      this.form.reset();
    }, `“${name.trim()}” was added. Ateliers can choose it now.`);
  }

  protected rename(c: Category, name: string): void {
    const clean = name.trim();
    if (clean.length < 2 || clean === c.name) {
      this.editing.set(null);
      return;
    }
    this.run(async () => {
      await this.api.updateCategory(c._id, { name: clean });
      this.editing.set(null);
    }, `Renamed to “${clean}”.`);
  }

  protected remove(c: Category): void {
    if (!confirm(`Delete the category “${c.name}”?`)) return;
    this.run(() => this.api.deleteCategory(c._id), `“${c.name}” was deleted.`);
  }
}
