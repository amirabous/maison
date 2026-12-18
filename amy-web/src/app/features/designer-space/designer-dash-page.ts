import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Appointment, Project } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { editedLabel, projectMood, projectRoomLabel } from '../studio/studio-data';
import { designerLinks } from './designer-links';

/** "Good morning, Selma" (DesignerDash mockup): figures, new requests, this week, client projects. */
@Component({
  selector: 'app-designer-dash-page',
  imports: [RouterLink, DatePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './designer-dash-page.html',
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class DesignerDashPage {
  private readonly people = inject(PeopleApi);
  private readonly studio = inject(StudioApi);
  protected readonly user = inject(AuthStore).user;

  protected readonly appointments = signal<Appointment[]>([]);
  protected readonly projects = signal<Project[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal<string | null>(null);
  protected readonly today = new Date();

  protected readonly requests = computed(() => this.appointments().filter((a) => a.status === 'requested'));
  protected readonly links = computed(() => designerLinks(this.requests().length));
  protected readonly firstName = computed(() => (this.user()?.name ?? '').split(' ')[0]);
  protected readonly greeting = computed(() => {
    const h = this.today.getHours();
    return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
  });

  /** Confirmed meetings in the next 7 days. */
  protected readonly week = computed(() => {
    const now = Date.now();
    const end = now + 7 * 86_400_000;
    return this.appointments().filter((a) => {
      const t = new Date(a.startsAt).getTime();
      return a.status === 'accepted' && t >= now - 3_600_000 && t <= end;
    });
  });

  protected readonly kpis = computed(() => {
    const now = new Date();
    const thisMonth = (a: Appointment) => {
      const d = new Date(a.startsAt);
      return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear();
    };
    const rate = this.user()?.designerProfile?.hourlyRateCents ?? 0;
    const monthly = this.appointments().filter((a) => thisMonth(a) && (a.status === 'accepted' || a.status === 'completed'));
    const earned = monthly
      .filter((a) => a.status === 'completed')
      .reduce((sum, a) => sum + (rate * a.durationMinutes) / 60, 0);
    const profile = this.user()?.designerProfile;
    const month = now.toLocaleDateString('en-GB', { month: 'long' });
    return [
      { label: 'Open requests', value: String(this.requests().length), note: 'Answer within 48 hours', alert: this.requests().length > 0 },
      { label: 'Consultations', value: String(monthly.length), note: 'This month', alert: false },
      { label: 'Earned', value: formatPrice(earned, 'TND'), note: `${month}, completed`, alert: false },
      {
        label: 'Rating',
        value: profile?.ratingCount ? profile.ratingAvg.toFixed(1) : '—',
        note: `${profile?.ratingCount ?? 0} reviews`,
        alert: false,
      },
    ];
  });

  constructor() {
    void this.load();
  }

  private async load(): Promise<void> {
    try {
      const [appointments, projects] = await Promise.all([this.people.appointments(), this.studio.projects()]);
      this.appointments.set(appointments.items);
      this.projects.set(projects);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.loading.set(false);
    }
  }

  protected subject(a: Appointment): string {
    const project = a.project ? [a.project.name, projectRoomLabel(a.project.room)].filter(Boolean).join(' · ') : '';
    return project || a.message || 'First consultation';
  }

  protected where(a: Appointment): string {
    return `${a.mode === 'video' ? 'Video call' : 'At the client’s home'} · ${a.durationMinutes} min`;
  }

  /** The client of a shared project (found through the appointment that links it). */
  protected client(p: Project): string {
    return this.appointments().find((a) => a.project?._id === p._id)?.client.name ?? '';
  }

  protected row(p: Project) {
    const pieces = (p.moodboard ?? []).filter((i) => i.type === 'furniture').length;
    return {
      mood: projectMood(p.style),
      meta: [projectRoomLabel(p.room), p.style].filter(Boolean).join(' · '),
      budget: p.budgetCents ? formatPrice(p.budgetCents, p.currency) : '—',
      pieces: `${pieces} ${pieces === 1 ? 'piece' : 'pieces'}`,
      edited: editedLabel(p.updatedAt).replace('Edited ', ''),
    };
  }

  protected async answer(a: Appointment, action: 'accept' | 'decline'): Promise<void> {
    this.busy.set(a._id);
    this.error.set(null);
    try {
      const updated = await this.people.appointmentAction(a._id, action);
      this.appointments.update((list) => list.map((x) => (x._id === a._id ? { ...x, status: updated.status } : x)));
      if (action === 'accept' && a.project) this.projects.set(await this.studio.projects());
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }
}
