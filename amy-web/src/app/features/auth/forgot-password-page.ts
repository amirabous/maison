import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { PASSWORD_RULES, samePasswords, strongPassword } from '../../core/auth/password-rules';

/**
 * From the Forgot mockup — two steps side by side:
 *  1. type your email → Firebase sends a link
 *  2. the link opens this page again with ?oobCode=… → choose the new password
 */
@Component({
  selector: 'app-forgot-password-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './forgot-password-page.html',
  styleUrls: ['./auth-page.scss', './forgot-password-page.scss'],
})
export class ForgotPasswordPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  /** The one-time code from the email link (empty when you arrive normally). */
  protected readonly code = inject(ActivatedRoute).snapshot.queryParamMap.get('oobCode') ?? '';
  protected readonly rulesText = PASSWORD_RULES.map((r) => r.label).join(' · ');

  protected readonly sendForm = this.fb.group({ email: ['', [Validators.required, Validators.email]] });
  protected readonly sending = signal(false);
  protected readonly sent = signal(false);
  protected readonly sendError = signal<string | null>(null);

  protected readonly resetForm = this.fb.group(
    { password: ['', [Validators.required, strongPassword]], confirm: ['', Validators.required] },
    { validators: samePasswords },
  );
  protected readonly saving = signal(false);
  protected readonly resetError = signal<string | null>(null);
  protected readonly accountEmail = signal<string | null>(null);

  constructor() {
    if (this.code) {
      this.auth.checkResetCode(this.code).then(
        (email) => this.accountEmail.set(email),
        (e) => this.resetError.set(friendlyError(e)),
      );
    }
  }

  protected async send(): Promise<void> {
    if (this.sendForm.invalid) {
      this.sendForm.markAllAsTouched();
      return;
    }
    this.sending.set(true);
    this.sendError.set(null);
    try {
      await this.auth.sendPasswordReset(this.sendForm.getRawValue().email);
      this.sent.set(true);
    } catch (e) {
      // "user-not-found" is shown as success too, so nobody can test which emails have an account.
      const notFound = (e as { code?: string }).code === 'auth/user-not-found';
      if (notFound) this.sent.set(true);
      else this.sendError.set(friendlyError(e));
    } finally {
      this.sending.set(false);
    }
  }

  protected async save(): Promise<void> {
    if (this.resetForm.invalid) {
      this.resetForm.markAllAsTouched();
      this.resetError.set(
        this.resetForm.hasError('mismatch') ? 'The two passwords are not the same.' : `Your password needs: ${this.rulesText}.`,
      );
      return;
    }
    this.saving.set(true);
    this.resetError.set(null);
    try {
      await this.auth.confirmNewPassword(this.code, this.resetForm.getRawValue().password);
      await this.router.navigate(['/login'], { queryParams: { reset: 'done' } });
    } catch (e) {
      this.resetError.set(friendlyError(e));
    } finally {
      this.saving.set(false);
    }
  }
}
