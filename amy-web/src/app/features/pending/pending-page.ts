import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import type { DocumentKind, VerificationDocument } from '../../core/auth/user.model';
import {
  DOCUMENT_ACCEPT,
  DOCUMENT_KINDS,
  documentKindLabel,
  MAX_DOCUMENT_BYTES,
  VerificationApi,
} from '../../core/auth/verification.api';
import { Bell } from '../../core/layout/bell/bell';

/** From the Pending mockup: shown to designers and ateliers while our team reviews them. Now with their proof. */
@Component({
  selector: 'app-pending-page',
  imports: [RouterLink, DatePipe, Bell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './pending-page.html',
  styleUrl: './pending-page.scss',
})
export class PendingPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly verification = inject(VerificationApi);

  protected readonly user = this.auth.user;
  protected readonly firstName = computed(() => this.user()?.name.split(' ')[0] ?? '');
  protected readonly kind = computed(() => (this.user()?.role === 'atelier' ? 'Atelier' : 'Designer'));
  protected readonly kinds = DOCUMENT_KINDS;
  protected readonly accept = DOCUMENT_ACCEPT;
  protected readonly kindLabel = documentKindLabel;

  protected readonly documents = computed(() => this.user()?.verification?.documents ?? []);
  protected readonly infoRequest = computed(() => this.user()?.verification?.infoRequest);
  protected readonly submittedAt = computed(() => this.user()?.verification?.submittedAt);
  protected readonly rejected = computed(() => this.user()?.status === 'rejected');

  /** What we ask for: an ID and photos of work for everyone, plus the business registration for ateliers. */
  protected readonly needed = computed(() => {
    const have = new Set(this.documents().map((d) => d.kind));
    const list: DocumentKind[] = this.user()?.role === 'atelier' ? ['id', 'business', 'work'] : ['id', 'work'];
    return list.map((k) => ({ kind: k, label: documentKindLabel(k), ok: have.has(k) }));
  });

  protected readonly chosenKind = signal<DocumentKind>('id');
  protected readonly message = signal('');
  protected readonly busy = signal(false);
  protected readonly notice = signal<{ ok: boolean; text: string } | null>(null);

  /** done = filled dot, current = white text, later = grey. */
  protected readonly steps = computed(() => {
    const sent = this.documents().length > 0 && !!this.submittedAt() && !this.infoRequest();
    return [
      { title: 'Account created', note: 'Your profile is with us', state: 'done' },
      { title: 'Send your proof', note: 'An ID and photos of your work', state: sent ? 'done' : 'current' },
      { title: 'Under review', note: 'A member of our team looks at everything', state: sent ? 'current' : 'later' },
      { title: 'Decision by email', note: 'Approved, or a note on what to add', state: 'later' },
      {
        title: 'Your profile goes live',
        note: this.user()?.role === 'atelier' ? 'Clients can find and buy your pieces' : 'Clients can find and book you',
        state: 'later',
      },
    ];
  });

  protected async add(input: HTMLInputElement): Promise<void> {
    const file = input.files?.[0];
    if (!file) return;
    this.notice.set(null);
    if (file.size > MAX_DOCUMENT_BYTES) {
      this.notice.set({ ok: false, text: 'This file is bigger than 8 MB. Try a smaller photo or a compressed PDF.' });
      input.value = '';
      return;
    }
    this.busy.set(true);
    try {
      await this.verification.upload(file, this.chosenKind());
      this.notice.set({ ok: true, text: `“${file.name}” was added.` });
    } catch (e) {
      this.notice.set({ ok: false, text: friendlyError(e) });
    } finally {
      input.value = '';
      this.busy.set(false);
    }
  }

  protected async open(doc: VerificationDocument): Promise<void> {
    try {
      await this.verification.open(doc.file);
    } catch (e) {
      this.notice.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async remove(doc: VerificationDocument): Promise<void> {
    this.busy.set(true);
    try {
      await this.verification.remove(doc._id);
    } catch (e) {
      this.notice.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  protected async submit(): Promise<void> {
    this.busy.set(true);
    this.notice.set(null);
    try {
      await this.verification.submit(this.message().trim() || undefined);
      this.message.set('');
      this.notice.set({ ok: true, text: 'Sent. Our team has been told — you will hear from us by email and in your notices.' });
    } catch (e) {
      this.notice.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  protected size(bytes = 0): string {
    return bytes > 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`;
  }

  protected async signOut(): Promise<void> {
    await this.auth.signOut();
    await this.router.navigateByUrl('/');
  }
}
