import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { PASSWORD_RULES, strongPassword } from '../../core/auth/password-rules';
import type { AmyUser, RegisterRequest } from '../../core/auth/user.model';
import { AuthTabs } from './auth-tabs';
import { GoogleButton } from './google-button';
import { RolePicker, type ChosenRole } from './role-picker';

@Component({
  selector: 'app-signup-page',
  imports: [ReactiveFormsModule, RouterLink, GoogleButton, AuthTabs, RolePicker],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './signup-page.html',
  styleUrl: './auth-page.scss',
})
export class SignupPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  // ?role=designer from the footer link "Join as a designer" pre-selects the role.
  private readonly startRole = inject(ActivatedRoute).snapshot.queryParamMap.get('role');
  protected readonly role = signal<ChosenRole>(
    this.startRole === 'designer' || this.startRole === 'atelier' ? this.startRole : 'client',
  );

  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', [Validators.required, Validators.minLength(1)]],
    lastName: [''],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, strongPassword]],
    businessName: [''],
    city: [''],
    terms: [false, Validators.requiredTrue],
  });

  /** The 3 password rules, each with ok = true/false, updated while typing. */
  private readonly password = toSignal(this.form.controls.password.valueChanges, { initialValue: '' });
  protected readonly rules = computed(() =>
    PASSWORD_RULES.map((rule) => ({ label: rule.label, ok: rule.test(this.password()) })),
  );

  /** What we send to POST /users/register. */
  private buildRequest(): RegisterRequest {
    const v = this.form.getRawValue();
    const role = this.role();
    const request: RegisterRequest = { name: `${v.firstName} ${v.lastName}`.trim(), role };
    const city = v.city.trim() || undefined;
    const business = v.businessName.trim() || undefined;
    if (role === 'designer') request.designerProfile = { studioName: business, city };
    if (role === 'atelier') request.atelierProfile = { shopName: business, city };
    return request;
  }

  protected async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      if (this.form.controls.password.invalid) this.error.set('Your password must follow the three rules below it.');
      return;
    }
    const { email, password } = this.form.getRawValue();
    await this.run(() => this.auth.signUpWithEmail(email, password, this.buildRequest()));
  }

  /** Google: only the role, terms and (optional) studio/city are needed; Google gives the name and email. */
  protected async google(): Promise<void> {
    const terms = this.form.controls.terms;
    if (!terms.value) {
      terms.markAsTouched();
      this.error.set('Please accept the terms first.');
      return;
    }
    const request = this.buildRequest();
    await this.run(() => this.auth.signUpWithGoogle({ ...request, name: request.name || undefined }));
  }

  private async run(signUp: () => Promise<AmyUser>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      const user = await signUp();
      // Designers and ateliers wait for approval; clients go straight in.
      await this.router.navigateByUrl(user.status === 'pending' ? '/pending' : '/account');
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
