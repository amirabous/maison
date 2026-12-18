import { DatePipe, formatDate } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { MyAmyMenu } from '../../core/layout/my-amy-menu/my-amy-menu';
import { moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import type { Appointment, AppointmentStatus } from '../../core/shop/shop.models';
import { ReviewDialog, type ReviewTarget } from '../reviews/review-dialog';

const LABELS: Record<AppointmentStatus, string> = {
  requested: 'Awaiting reply',
  accepted: 'Confirmed',
  completed: 'Completed',
  declined: 'Declined',
  cancelled: 'Cancelled',
};

/** "Your appointments" (Appointments mockup): upcoming cards, then the past ones. */
@Component({
  selector: 'app-appointments-page',
  imports: [RouterLink, DatePipe, MyAmyMenu, ReviewDialog],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './appointments-page.html',
  styleUrl: './appointments-page.scss',
})
export class AppointmentsPage {
  private readonly api = inject(PeopleApi);
  private readonly auth = inject(AuthStore);
  /** Designers can open this page too; they see their clients instead. */
  protected readonly client = computed(() => this.auth.user()?.role !== 'designer');

  protected readonly all = signal<Appointment[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal<string | null>(null);
  /** Just came back from "Send request" on a designer's page. */
  protected readonly sent = inject(ActivatedRoute).snapshot.queryParamMap.has('sent');

  /** Still to come: waiting for an answer, or confirmed. */
  protected readonly upcoming = computed(() =>
    (this.all() ?? []).filter((a) => a.status === 'requested' || a.status === 'accepted'),
  );
  /** Finished, declined or cancelled — newest first. */
  protected readonly past = computed(() =>
    (this.all() ?? []).filter((a) => !this.upcoming().includes(a)).sort((a, b) => b.startsAt.localeCompare(a.startsAt)),
  );

  protected readonly reviewing = signal<ReviewTarget | null>(null);
  protected readonly reviewed = signal<ReadonlySet<string>>(new Set());

  constructor() {
    this.api.appointments().then(
      (page) => this.all.set(page.items),
      (e) => {
        this.all.set([]);
        this.error.set(friendlyError(e));
      },
    );
  }

  protected label(a: Appointment): string {
    return LABELS[a.status];
  }

  /** The other person: the designer for a client (a designer sees the client). */
  protected other(a: Appointment) {
    return this.client() ? a.designer : a.client;
  }

  protected mood(a: Appointment): string {
    return moodFor({ _id: this.other(a)._id });
  }

  protected subject(a: Appointment): string {
    const project = a.project ? a.project.name + (a.project.room ? ` — ${a.project.room}` : '') : '';
    return project || a.message || 'First consultation';
  }

  protected where(a: Appointment): string {
    const mode = a.mode === 'video' ? 'Video call' : 'At home';
    return `${mode} · ${a.durationMinutes} minutes`;
  }

  protected async cancel(a: Appointment): Promise<void> {
    const when = formatDate(a.startsAt, 'd MMMM, HH:mm', 'en');
    if (!confirm(`Cancel your appointment with ${a.designer.name} on ${when}?`)) return;
    this.busy.set(a._id);
    this.error.set(null);
    try {
      const updated = await this.api.appointmentAction(a._id, 'cancel');
      this.all.update((list) => list!.map((x) => (x._id === a._id ? { ...x, status: updated.status } : x)));
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }

  protected review(a: Appointment): void {
    this.reviewing.set({
      type: 'designer',
      id: a.designer._id,
      name: a.designer.name,
      caption: 'Consultation · ' + formatDate(a.startsAt, 'd MMMM y', 'en'),
    });
  }

  protected reviewClosed(published: boolean): void {
    const target = this.reviewing();
    if (published && target) this.reviewed.update((set) => new Set(set).add(target.id));
    this.reviewing.set(null);
  }
}
