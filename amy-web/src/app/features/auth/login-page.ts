import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { AuthTabs } from './auth-tabs';
import { GoogleButton } from './google-button';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, GoogleButton, AuthTabs],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.html',
  styleUrl: './auth-page.scss',
})
export class LoginPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Coming back from "Forgotten password" after saving a new one. */
  protected readonly resetDone = this.route.snapshot.queryParamMap.get('reset') === 'done';
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
    keepSignedIn: [true],
  });

  protected async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { email, password, keepSignedIn } = this.form.getRawValue();
    await this.run(() => this.auth.signInWithEmail(email, password, keepSignedIn));
  }

  protected async google(): Promise<void> {
    await this.run(() => this.auth.signInWithGoogle());
  }

  /** Runs a login, shows errors, then sends the person to the right page. */
  private async run(login: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await login();
      const state = this.auth.state();
      if (state === 'needs-registration') {
        await this.router.navigateByUrl('/welcome'); // Google account without an Amy account yet
      } else if (state === 'ready') {
        const pending = this.auth.user()?.status === 'pending';
        await this.router.navigateByUrl(pending ? '/pending' : (this.route.snapshot.queryParamMap.get('returnUrl') ?? '/'));
      } else {
        this.error.set(this.auth.problem() ?? 'Could not sign you in.');
      }
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
