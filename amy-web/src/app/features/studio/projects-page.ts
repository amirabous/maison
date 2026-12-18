import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { MyAmyMenu } from '../../core/layout/my-amy-menu/my-amy-menu';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Project } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { NewProjectDialog } from './new-project-dialog';
import { STATUS_LABELS, editedLabel, projectMood, projectRoomLabel } from './studio-data';

/** "Your projects" (Projects mockup). /studio/new opens the "A new room" window on top. */
@Component({
  selector: 'app-projects-page',
  imports: [RouterLink, MyAmyMenu, NewProjectDialog],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './projects-page.html',
  styleUrl: './projects-page.scss',
})
export class ProjectsPage {
  private readonly api = inject(StudioApi);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthStore);

  /** true on /studio/new (route data). */
  readonly newProject = input(false);
  /** ?look=<id> from a Discover look. */
  readonly look = input<string | null>(null);

  protected readonly isClient = computed(() => this.auth.user()?.role === 'client');
  protected readonly projects = signal<Project[] | null>(null);
  protected readonly error = signal<string | null>(null);
  /** The project whose "Remove?" question is open. */
  protected readonly confirming = signal<string | null>(null);
  protected readonly removing = signal(false);

  constructor() {
    this.api.projects().then(
      (list) => this.projects.set(list),
      (e) => {
        this.projects.set([]);
        this.error.set(friendlyError(e));
      },
    );
  }

  protected card(p: Project) {
    const spent = (p.expenses ?? []).reduce((sum, e) => sum + e.amountCents, 0);
    const used = p.budgetCents ? Math.min(100, Math.round((spent / p.budgetCents) * 100)) : 0;
    return {
      status: STATUS_LABELS[p.status],
      mood: projectMood(p.style),
      meta: [projectRoomLabel(p.room), p.style].filter(Boolean).join(' · '),
      used,
      budget: p.budgetCents
        ? `${formatPrice(spent, p.currency)} of ${formatPrice(p.budgetCents, p.currency)}`
        : `${formatPrice(spent, p.currency)} spent`,
      edited: editedLabel(p.updatedAt),
    };
  }

  protected async remove(project: Project): Promise<void> {
    this.removing.set(true);
    this.error.set(null);
    try {
      await this.api.deleteProject(project._id);
      this.projects.update((list) => (list ?? []).filter((p) => p._id !== project._id));
      this.confirming.set(null);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.removing.set(false);
    }
  }

  protected async dialogClosed(project: Project | null): Promise<void> {
    await this.router.navigate(project ? ['/studio', project._id] : ['/studio']);
  }
}
