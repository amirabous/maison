import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Appointment, Project } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { STATUS_LABELS, editedLabel, projectMood, projectRoomLabel } from '../studio/studio-data';
import { designerLinks } from './designer-links';

/** The boards clients shared with this designer (linked to an accepted consultation). Each opens read-only. */
@Component({
  selector: 'app-client-projects-page',
  imports: [RouterLink, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Designer studio" [links]="links()">
      <div class="head__titles">
        <span class="label">Shared with you · view only</span>
        <h1 class="display title">Client <span class="italic">projects</span></h1>
      </div>
      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }
      @if (projects(); as list) {
        @if (list.length) {
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Project</th><th>Client</th><th>Room</th><th>Status</th><th>Budget</th><th>Board</th><th>Last change</th><th></th></tr></thead>
              <tbody>
                @for (p of list; track p._id) {
                  @let r = row(p);
                  <tr>
                    <td><span class="thumb mood mood--{{ r.mood }}"></span>{{ p.name }}</td>
                    <td>{{ r.client }}</td>
                    <td>{{ r.room }}</td>
                    <td><span class="badge" data-tone="wait">{{ r.status }}</span></td>
                    <td>{{ r.budget }}</td>
                    <td>{{ r.pieces }}</td>
                    <td>{{ r.edited }}</td>
                    <td><a class="link" [routerLink]="['/studio', p._id]">Open</a></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else {
          <p class="empty">No board is shared with you yet. When a client links a project to a consultation and you accept it, the board appears here.</p>
        }
      } @else {
        <p class="empty">Loading…</p>
      }
    </app-space-shell>
  `,
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class ClientProjectsPage {
  private readonly people = inject(PeopleApi);
  private readonly studio = inject(StudioApi);

  protected readonly projects = signal<Project[] | null>(null);
  private readonly appointments = signal<Appointment[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly links = computed(() => designerLinks(this.appointments().filter((a) => a.status === 'requested').length));

  constructor() {
    Promise.all([this.studio.projects(), this.people.appointments()]).then(
      ([projects, appointments]) => {
        this.appointments.set(appointments.items);
        this.projects.set(projects);
      },
      (e) => {
        this.projects.set([]);
        this.error.set(friendlyError(e));
      },
    );
  }

  protected row(p: Project) {
    const pieces = (p.moodboard ?? []).filter((i) => i.type === 'furniture').length;
    return {
      mood: projectMood(p.style),
      client: this.appointments().find((a) => a.project?._id === p._id)?.client.name ?? '',
      room: [projectRoomLabel(p.room), p.style].filter(Boolean).join(' · '),
      status: STATUS_LABELS[p.status],
      budget: p.budgetCents ? formatPrice(p.budgetCents, p.currency) : '—',
      pieces: `${pieces} ${pieces === 1 ? 'piece' : 'pieces'}`,
      edited: editedLabel(p.updatedAt).replace('Edited ', ''),
    };
  }
}
