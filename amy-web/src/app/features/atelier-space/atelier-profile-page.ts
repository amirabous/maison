import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { AvatarEditor } from '../../core/layout/avatar-editor/avatar-editor';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi } from '../../core/shop/atelier.api';
import type { Sale } from '../../core/shop/shop.models';
import { atelierLinks, countToPrepare } from './atelier-links';

/** "Atelier profile" (AtelierProfile mockup): the workshop, shipping and returns shown in the shop. */
@Component({
  selector: 'app-atelier-profile-page',
  imports: [ReactiveFormsModule, RouterLink, SpaceShell, AvatarEditor],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Atelier" [links]="links()">
      <form class="section" [formGroup]="form" (ngSubmit)="save()" novalidate>
        <div class="head">
          <h1 class="display title">Atelier <span class="italic">profile</span></h1>
          <div class="head__buttons">
            @if (user(); as u) {
              <a class="b b--ghost" routerLink="/shop" [queryParams]="{ atelier: u.id }">View storefront</a>
            }
            <button type="submit" class="b" [disabled]="busy()">{{ busy() ? 'Saving…' : 'Save changes' }}</button>
          </div>
        </div>

        @if (message(); as m) {
          <p class="notice" [class.notice--error]="!m.ok" role="status">{{ m.text }}</p>
        }

        <section class="form-section">
          <div class="form-section__intro"><h2 class="display">Logo</h2><span>Shown on your atelier page, on each of your pieces, and in your space. Saved as soon as you choose it.</span></div>
          <div class="form-section__fields">
            <app-avatar-editor class="wide" label="Your logo" shape="square" hint="Your logo or a photo of the workshop. JPG, PNG or WebP, up to 8 MB." />
          </div>
        </section>

        <section class="form-section">
          <div class="form-section__intro"><h2 class="display">The workshop</h2></div>
          <div class="form-section__fields">
            <label class="field">
              <span class="label">Atelier name</span>
              <input class="field__input" formControlName="shopName" />
              @if (form.controls.shopName.touched && form.controls.shopName.invalid) { <span class="field__error">At least 2 letters</span> }
            </label>
            <label class="field"><span class="label">Founded</span><input class="field__input" formControlName="foundedYear" inputmode="numeric" placeholder="2011" /></label>
            <label class="field"><span class="label">Workshop location</span><input class="field__input" formControlName="city" placeholder="Nabeul" /></label>
            <label class="field"><span class="label">Craftspeople</span><input class="field__input" formControlName="craftspeople" inputmode="numeric" /></label>
            <label class="field wide"><span class="label">Our story</span><textarea class="field__input" rows="4" formControlName="description" maxlength="2000"></textarea></label>
          </div>
        </section>

        <section class="form-section">
          <div class="form-section__intro"><h2 class="display">Shipping &amp; returns</h2><span>Shown on every product page.</span></div>
          <div class="form-section__fields">
            <label class="field"><span class="label">Ships to</span><input class="field__input" formControlName="shipsTo" placeholder="All of Tunisia" /></label>
            <label class="field">
              <span class="label">Returns</span>
              <select class="field__input" formControlName="returnsPolicy">
                <option value="">—</option>
                <option>14 days, in-stock pieces only</option>
                <option>30 days, all pieces</option>
                <option>No returns on made-to-order pieces</option>
              </select>
            </label>
            <label class="field"><span class="label">Usual lead time</span><input class="field__input" formControlName="leadTime" placeholder="3 to 4 weeks" /></label>
          </div>
        </section>

        <section class="form-section">
          <div class="form-section__intro"><h2 class="display">Payouts</h2><span>Paid every Monday for delivered orders.</span></div>
          <div class="form-section__fields">
            <p class="small muted wide">Payments are simulated in this first version of Amy, so there is no bank account to fill in yet.</p>
          </div>
        </section>
      </form>
    </app-space-shell>
  `,
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class AtelierProfilePage {
  private readonly auth = inject(AuthStore);
  protected readonly user = this.auth.user;
  private readonly profile = this.auth.user()?.atelierProfile;
  private readonly sales = signal<Sale[]>([]);
  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales())));
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    shopName: [this.profile?.shopName ?? '', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    foundedYear: [this.profile?.foundedYear ? String(this.profile.foundedYear) : '', Validators.pattern(/^\d{4}$/)],
    city: [this.profile?.city ?? ''],
    craftspeople: [this.profile?.craftspeople != null ? String(this.profile.craftspeople) : '', Validators.pattern(/^\d*$/)],
    description: [this.profile?.description ?? ''],
    shipsTo: [this.profile?.shipsTo ?? ''],
    returnsPolicy: [this.profile?.returnsPolicy ?? ''],
    leadTime: [this.profile?.leadTime ?? ''],
  });

  constructor() {
    inject(AtelierApi).sales().then((page) => this.sales.set(page.items), () => undefined);
  }

  protected async save(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.message.set({ ok: false, text: 'Please check the name, the year (4 digits) and the number of craftspeople.' });
      return;
    }
    const v = this.form.getRawValue();
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.auth.updateMe({
        atelierProfile: {
          shopName: v.shopName.trim(),
          foundedYear: v.foundedYear ? Number(v.foundedYear) : undefined,
          city: v.city.trim(),
          craftspeople: v.craftspeople ? Number(v.craftspeople) : undefined,
          description: v.description.trim(),
          shipsTo: v.shipsTo.trim(),
          returnsPolicy: v.returnsPolicy,
          leadTime: v.leadTime.trim(),
        },
      });
      this.message.set({ ok: true, text: 'Saved — your storefront is up to date.' });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
