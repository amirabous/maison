import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { AvatarEditor } from '../../core/layout/avatar-editor/avatar-editor';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { PeopleApi } from '../../core/shop/people.api';
import { designerLinks } from './designer-links';

const STYLE_CHOICES = ['Classic', 'Modern', 'Minimal', 'Scandinavian', 'Art Deco', 'Mediterranean', 'Industrial', 'Japandi'];
const MAX_STYLES = 3;

/** "Public profile" (ProfileEdit mockup): what clients see on /designers/<id>. */
@Component({
  selector: 'app-profile-edit-page',
  imports: [ReactiveFormsModule, RouterLink, SpaceShell, AvatarEditor],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './profile-edit-page.html',
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class ProfileEditPage {
  private readonly auth = inject(AuthStore);
  protected readonly user = this.auth.user;
  private readonly profile = this.auth.user()?.designerProfile;

  private readonly openRequests = signal(0);
  protected readonly links = computed(() => designerLinks(this.openRequests()));
  protected readonly styleChoices = STYLE_CHOICES;
  protected readonly maxStyles = MAX_STYLES;
  protected readonly styles = signal<string[]>(this.profile?.specialties ?? []);
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    studioName: [this.profile?.studioName ?? '', Validators.maxLength(100)],
    city: [this.profile?.city ?? '', Validators.maxLength(100)],
    tagline: [this.profile?.tagline ?? '', Validators.maxLength(160)],
    bio: [this.profile?.bio ?? '', Validators.maxLength(2000)],
    years: [this.profile?.yearsOfPractice != null ? String(this.profile.yearsOfPractice) : '', Validators.pattern(/^\d{0,2}$/)],
    languages: [(this.profile?.languages ?? []).join(', ')],
    rate: [this.profile?.hourlyRateCents ? String(this.profile.hourlyRateCents / 100) : '', Validators.pattern(/^\d*$/)],
    formats: [this.profile?.formats ?? 'both'],
  });

  constructor() {
    inject(PeopleApi).appointments().then(
      (page) => this.openRequests.set(page.items.filter((a) => a.status === 'requested').length),
      () => undefined,
    );
  }

  protected toggleStyle(style: string): void {
    this.styles.update((list) =>
      list.includes(style) ? list.filter((s) => s !== style) : list.length < MAX_STYLES ? [...list, style] : list,
    );
  }

  protected async save(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.message.set({ ok: false, text: 'Please check the years of practice and the hourly rate (numbers only).' });
      return;
    }
    const v = this.form.getRawValue();
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.auth.updateMe({
        designerProfile: {
          studioName: v.studioName.trim(),
          city: v.city.trim(),
          tagline: v.tagline.trim(),
          bio: v.bio.trim(),
          specialties: this.styles(),
          yearsOfPractice: v.years ? Number(v.years) : undefined,
          languages: v.languages.split(',').map((l) => l.trim()).filter(Boolean),
          hourlyRateCents: v.rate ? Number(v.rate) * 100 : undefined,
          formats: v.formats as 'both' | 'video' | 'in_person',
        },
      });
      this.message.set({ ok: true, text: 'Your public profile is up to date.' });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
