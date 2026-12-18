import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { isDarkMood, moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import { formatPrice } from '../../core/shop/price.pipe';
import type { Designer, ProjectSummary, Review } from '../../core/shop/shop.models';
import { splitName } from './designer-filters';

const SLOTS = ['09:00', '10:30', '12:00', '14:00', '15:30', '17:00'];
const DURATIONS = [60, 90, 120];

/** "YYYY-MM-DD" of a date in the visitor's own time zone (what <input type="date"> uses). */
function dayString(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** One designer (Designer mockup): portrait, selected work, and "Request a consultation". Address: /designers/<id> */
@Component({
  selector: 'app-designer-page',
  imports: [RouterLink, ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './designer-page.html',
  styleUrl: './designer-page.scss',
})
export class DesignerPage {
  private readonly api = inject(PeopleApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  /** From the address /designers/:id */
  readonly id = input.required<string>();

  protected readonly designer = signal<Designer | null>(null);
  protected readonly reviews = signal<Review[]>([]);
  protected readonly projects = signal<ProjectSummary[]>([]);
  protected readonly notFound = signal(false);
  protected readonly favorite = signal(false);

  protected readonly name = computed(() => splitName(this.designer()?.name ?? ''));
  protected readonly portrait = computed(() => moodFor({ _id: this.id() }));
  protected readonly dark = computed(() => isDarkMood(this.portrait()));
  protected readonly rate = computed(() => this.designer()?.designerProfile.hourlyRateCents ?? 0);

  /** Only clients book; designers, ateliers and admins see a note instead of the button. */
  protected readonly canBook = computed(() => !this.auth.isLoggedIn() || this.auth.user()?.role === 'client');

  // ── Booking form ───────────────────────────────────────────────────────────
  protected readonly slots = SLOTS;
  protected readonly durations = DURATIONS;
  protected readonly tomorrow = dayString(new Date(Date.now() + 86_400_000));
  protected readonly form = inject(FormBuilder).nonNullable.group({
    mode: ['video' as 'video' | 'in_person'],
    date: [this.tomorrow],
    time: ['10:30'],
    duration: [60],
    project: [''],
    message: [''],
  });
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  constructor() {
    effect(() => void this.load(this.id()));
  }

  private async load(id: string): Promise<void> {
    this.designer.set(null);
    this.notFound.set(false);
    this.message.set(null);
    try {
      const d = await this.api.designer(id);
      this.designer.set(d);
      // Only at home? Then the form starts on "At home".
      if (d.designerProfile.formats === 'in_person') this.form.controls.mode.setValue('in_person');
    } catch {
      this.notFound.set(true);
      return;
    }
    this.api.designerReviews(id).then((page) => this.reviews.set(page.items), () => undefined);
    if (this.auth.isClient()) {
      this.api.favorites().then(
        (list) => this.favorite.set(list.some((f) => f.targetType === 'designer' && f.targetId === id)),
        () => undefined,
      );
      if (this.auth.user()?.role === 'client') {
        this.api.myProjects().then((list) => this.projects.set(list), () => undefined);
      }
    }
  }

  /** "Studio work" items, laid out big / small / small / big like the mockup. */
  protected readonly work = computed(() =>
    (this.designer()?.designerProfile.portfolio ?? []).map((w, i) => {
      const [kind, style, year] = (w.description ?? '').split('\n')[0].split(' · ');
      return {
        id: w._id,
        title: w.title,
        meta: [kind, style].filter(Boolean).join(' · '),
        year: year ?? '',
        image: w.imageUrls[0],
        mood: moodFor({ _id: w._id }),
        big: i % 4 === 0 || i % 4 === 3,
        offset: i % 4 === 1,
      };
    }),
  );

  protected price(minutes: number): string {
    return this.rate() ? formatPrice((this.rate() * minutes) / 60, 'TND') : 'price on request';
  }

  protected reviewer(r: Review): string {
    const { first, last } = splitName(r.author?.name ?? 'A client');
    return last ? `${first} ${last[0]}.` : first;
  }

  private needLogin(): boolean {
    if (this.auth.isLoggedIn()) return false;
    void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
    return true;
  }

  protected async toggleFavorite(): Promise<void> {
    if (this.needLogin()) return;
    const next = !this.favorite();
    this.favorite.set(next);
    try {
      await this.api.setFavorite('designer', this.id(), next);
    } catch (e) {
      this.favorite.set(!next);
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async book(): Promise<void> {
    if (this.needLogin()) return;
    const v = this.form.getRawValue();
    const startsAt = new Date(`${v.date}T${v.time}:00`); // the visitor's own time zone
    if (!v.date || Number.isNaN(startsAt.getTime()) || startsAt.getTime() <= Date.now()) {
      this.message.set({ ok: false, text: 'Please choose a date in the future.' });
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.api.requestAppointment({
        designer: this.id(),
        project: v.project || undefined,
        startsAt: startsAt.toISOString(),
        durationMinutes: Number(v.duration),
        mode: v.mode,
        message: v.message.trim(),
      });
      await this.router.navigate(['/appointments'], { queryParams: { sent: 1 } });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
