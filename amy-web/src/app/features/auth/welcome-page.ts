import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import type { RegisterRequest } from '../../core/auth/user.model';
import { RolePicker, type ChosenRole } from './role-picker';

/** For someone who signed in with Google on the Sign-in page but has no Amy account yet. */
@Component({
  selector: 'app-welcome-page',
  imports: [ReactiveFormsModule, RouterLink, RolePicker],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './welcome-page.html',
  styleUrl: './auth-page.scss',
})
export class WelcomePage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  protected readonly role = signal<ChosenRole>('client');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: [this.auth.firebaseUser()?.displayName ?? '', [Validators.required, Validators.minLength(2)]],
    businessName: [''],
    city: [''],
    terms: [false, Validators.requiredTrue],
  });

  protected async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      if (this.form.controls.terms.invalid) this.error.set('Please accept the terms to continue.');
      return;
    }
    const v = this.form.getRawValue();
    const role = this.role();
    const request: RegisterRequest = { name: v.name.trim(), role };
    const city = v.city.trim() || undefined;
    const business = v.businessName.trim() || undefined;
    if (role === 'designer') request.designerProfile = { studioName: business, city };
    if (role === 'atelier') request.atelierProfile = { shopName: business, city };

    this.busy.set(true);
    this.error.set(null);
    try {
      const user = await this.auth.register(request);
      await this.router.navigateByUrl(user.status === 'pending' ? '/pending' : '/account');
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected async cancel(): Promise<void> {
    await this.auth.signOut();
    await this.router.navigateByUrl('/');
  }
}
