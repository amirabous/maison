import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Appointment, AppointmentStatus } from '../../core/shop/shop.models';
import { projectRoomLabel } from '../studio/studio-data';
import { designerLinks } from './designer-links';

type Tab = 'waiting' | 'confirmed' | 'completed' | 'closed';

const TABS: { id: Tab; label: string; statuses: AppointmentStatus[] }[] = [
  { id: 'waiting', label: 'Awaiting', statuses: ['requested'] },
  { id: 'confirmed', label: 'Confirmed', statuses: ['accepted'] },
  { id: 'completed', label: 'Completed', statuses: ['completed'] },
  { id: 'closed', label: 'Declined & cancelled', statuses: ['declined', 'cancelled'] },
];

const STATUS: Record<AppointmentStatus, { label: string; tone: string }> = {
  requested: { label: 'Awaiting reply', tone: 'wait' },
  accepted: { label: 'Confirmed', tone: 'ok' },
  completed: { label: 'Completed', tone: 'ok' },
  declined: { label: 'Declined', tone: 'bad' },
  cancelled: { label: 'Cancelled', tone: 'off' },
};

/** "Consultation requests" (Requests mockup): the list on the left, the chosen one on the right. */
@Component({
  selector: 'app-requests-page',
  imports: [RouterLink, DatePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './requests-page.html',
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './requests-page.scss'],
})
export class RequestsPage {
  private readonly people = inject(PeopleApi);
  private readonly user = inject(AuthStore).user;

  protected readonly all = signal<Appointment[] | null>(null);
  protected readonly tab = signal<Tab>('waiting');
  protected readonly chosenId = signal<string | null>(null);
  protected readonly note = signal('');
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly status = STATUS;

  protected readonly tabs = computed(() =>
    TABS.map((t) => ({ ...t, count: (this.all() ?? []).filter((a) => t.statuses.includes(a.status)).length })),
  );
  protected readonly list = computed(() => {
    const statuses = TABS.find((t) => t.id === this.tab())!.statuses;
    return (this.all() ?? []).filter((a) => statuses.includes(a.status));
  });
  protected readonly chosen = computed<Appointment | null>(() => this.list().find((a) => a._id === this.chosenId()) ?? this.list()[0] ?? null);
  protected readonly links = computed(() => designerLinks((this.all() ?? []).filter((a) => a.status === 'requested').length));

  constructor() {
    this.people.appointments().then(
      (page) => this.all.set(page.items),
      (e) => {
        this.all.set([]);
        this.message.set({ ok: false, text: friendlyError(e) });
      },
    );
  }

  protected choose(tab: Tab): void {
    this.tab.set(tab);
    this.chosenId.set(null);
    this.note.set('');
  }

  protected pick(a: Appointment): void {
    this.chosenId.set(a._id);
    this.note.set(a.designerNote ?? '');
    this.message.set(null);
  }

  protected subject(a: Appointment): string {
    return a.project ? [a.project.name, projectRoomLabel(a.project.room)].filter(Boolean).join(' · ') : 'First consultation';
  }

  protected facts(a: Appointment) {
    const rate = this.user()?.designerProfile?.hourlyRateCents ?? 0;
    return [
      { k: 'Asked for', v: new Date(a.startsAt).toLocaleString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) },
      { k: 'Format', v: `${a.mode === 'video' ? 'Video call' : 'At home'} · ${a.durationMinutes} min` },
      { k: 'Project', v: a.project?.name ?? 'None linked' },
      { k: 'Fee', v: rate ? formatPrice((rate * a.durationMinutes) / 60, 'TND') : '—' },
    ];
  }

  protected async act(a: Appointment, action: 'accept' | 'decline' | 'complete'): Promise<void> {
    if (action === 'decline' && !confirm(`Decline the request of ${a.client.name}?`)) return;
    this.busy.set(true);
    this.message.set(null);
    try {
      const updated = await this.people.appointmentAction(a._id, action, this.note().trim() || undefined);
      this.all.update((list) => list!.map((x) => (x._id === a._id ? { ...x, status: updated.status, designerNote: updated.designerNote } : x)));
      const done = { accept: 'Accepted — the client has been notified.', decline: 'Declined — the client has been notified.', complete: 'Marked as completed. The client can now review it.' };
      this.message.set({ ok: true, text: done[action] });
      this.chosenId.set(a._id);
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
