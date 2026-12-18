import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { MyAmyMenu } from '../../core/layout/my-amy-menu/my-amy-menu';
import { PASSWORD_RULES, samePasswords, strongPassword } from '../../core/auth/password-rules';

const ROLE_LABELS = { client: 'Client', designer: 'Designer', atelier: 'Atelier', admin: 'Administrator' } as const;

/** From the Account mockup: side menu "My Amy" + Profile, Password, Addresses, Letters, Close the account. */
@Component({
  selector: 'app-account-page',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, MyAmyMenu],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './account-page.html',
  styleUrl: './account-page.scss',
})
export class AccountPage {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly user = this.auth.user;
  protected readonly roleLabel = computed(() => ROLE_LABELS[this.user()?.role ?? 'client']);

  // ── Profile ──────────────────────────────────────────────────────────────
  private readonly nameParts = (this.user()?.name ?? '').split(' ');
  protected readonly profileForm = this.fb.group({
    firstName: [this.nameParts[0] ?? '', Validators.required],
    lastName: [this.nameParts.slice(1).join(' ')],
    phone: [this.user()?.phone ?? '', Validators.maxLength(30)],
  });
  protected readonly profileBusy = signal(false);
  protected readonly profileMessage = signal<{ ok: boolean; text: string } | null>(null);

  protected async saveProfile(): Promise<void> {
    if (this.profileForm.invalid) {
      this.profileForm.markAllAsTouched();
      return;
    }
    const v = this.profileForm.getRawValue();
    this.profileBusy.set(true);
    this.profileMessage.set(null);
    try {
      await this.auth.updateMe({ name: `${v.firstName} ${v.lastName}`.trim(), phone: v.phone.trim() });
      this.profileForm.markAsPristine();
      this.profileMessage.set({ ok: true, text: 'Profile saved.' });
    } catch (e) {
      this.profileMessage.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.profileBusy.set(false);
    }
  }

  // ── Password (only for email + password accounts; Google manages its own) ──
  protected readonly rulesText = PASSWORD_RULES.map((r) => r.label).join(' · ');
  protected readonly passwordForm = this.fb.group(
    {
      current: ['', Validators.required],
      password: ['', [Validators.required, strongPassword]],
      confirm: ['', Validators.required],
    },
    { validators: samePasswords },
  );
  protected readonly passwordBusy = signal(false);
  protected readonly passwordMessage = signal<{ ok: boolean; text: string } | null>(null);

  protected async changePassword(): Promise<void> {
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      const text = this.passwordForm.hasError('mismatch')
        ? 'The two new passwords are not the same.'
        : this.passwordForm.controls.password.invalid
          ? `Your new password needs: ${this.rulesText}.`
          : 'Please fill in your current password.';
      this.passwordMessage.set({ ok: false, text });
      return;
    }
    const v = this.passwordForm.getRawValue();
    this.passwordBusy.set(true);
    this.passwordMessage.set(null);
    try {
      await this.auth.changePassword(v.current, v.password);
      this.passwordForm.reset();
      this.passwordMessage.set({ ok: true, text: 'Password updated.' });
    } catch (e) {
      this.passwordMessage.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.passwordBusy.set(false);
    }
  }

  // ── Close the account ────────────────────────────────────────────────────
  protected readonly confirmingDelete = signal(false);
  protected readonly deletePassword = signal('');
  protected readonly deleteBusy = signal(false);
  protected readonly deleteError = signal<string | null>(null);
  private readonly deleteField = viewChild<ElementRef<HTMLInputElement>>('deleteField');
  /** Puts the cursor in the password box as soon as it appears. */
  private readonly focusDeleteField = effect(() => this.deleteField()?.nativeElement.focus());

  protected startDelete(): void {
    this.deleteError.set(null);
    this.confirmingDelete.set(true);
  }

  protected cancelDelete(): void {
    this.confirmingDelete.set(false);
    this.deletePassword.set('');
    this.deleteError.set(null);
  }

  protected async deleteAccount(): Promise<void> {
    if (this.auth.hasPassword() && !this.deletePassword()) {
      this.deleteError.set('Please type your password in the box above to confirm.');
      this.deleteField()?.nativeElement.focus();
      return;
    }
    this.deleteBusy.set(true);
    this.deleteError.set(null);
    try {
      await this.auth.deleteAccount(this.deletePassword());
      await this.router.navigateByUrl('/');
    } catch (e) {
      this.deleteError.set(friendlyError(e));
    } finally {
      this.deleteBusy.set(false);
    }
  }
}
