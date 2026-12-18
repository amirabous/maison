import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { friendlyError } from '../../auth/auth-errors';
import { AuthStore } from '../../auth/auth.store';
import { IMAGE_ACCEPT, UploadApi } from '../../shop/upload.api';

/**
 * The signed-in person's profile photo (designer portrait, atelier logo): upload, change or remove.
 * Saves at once in the profile (avatarUrl). <app-avatar-editor label="Portrait" shape="round" />
 */
@Component({
  selector: 'app-avatar-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="avatar">
      @if (url(); as src) {
        <img class="avatar__img" [class.avatar__img--round]="shape() === 'round'" [src]="src" [alt]="label()" />
      } @else {
        <span class="avatar__img avatar__img--empty" [class.avatar__img--round]="shape() === 'round'" aria-hidden="true">{{ initial() }}</span>
      }
      <div class="avatar__text">
        <span class="avatar__label">{{ label() }}</span>
        <span class="avatar__hint">{{ hint() }}</span>
        <div class="avatar__actions">
          <label class="avatar__button" [class.is-busy]="busy()">
            {{ busy() ? 'Sending…' : url() ? 'Change' : 'Upload a photo' }}
            <input #picker type="file" class="visually-hidden" [accept]="accept" [disabled]="busy()" (change)="choose(picker)" />
          </label>
          @if (url() && !busy()) {
            <button type="button" class="avatar__remove" (click)="remove()">Remove</button>
          }
        </div>
        @if (error(); as e) { <span class="avatar__error" role="alert">{{ e }}</span> }
      </div>
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    .avatar { display: flex; align-items: center; gap: 22px; flex-wrap: wrap; }
    .avatar__img { flex: 0 0 96px; width: 96px; height: 96px; object-fit: cover; background: t.$paper; &--round { border-radius: 50%; } }
    .avatar__img--empty { display: flex; align-items: center; justify-content: center; font-family: t.$font-display; font-size: 40px; color: t.$text-muted; border: 1px solid t.$line-strong; }
    .avatar__text { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
    .avatar__label { font-size: 10px; letter-spacing: 0.3em; text-transform: uppercase; }
    .avatar__hint { font-size: 13px; color: t.$text-muted; }
    .avatar__actions { display: flex; gap: 18px; align-items: center; flex-wrap: wrap; }
    .avatar__button {
      display: inline-flex; align-items: center; min-height: t.$touch-target; padding: 0 20px; border: 1px solid t.$ink;
      font-size: 10px; letter-spacing: 0.28em; text-transform: uppercase; cursor: pointer;
      &:hover { background: t.$ink; color: t.$bone; }
      &:focus-within { outline: 1px solid t.$ink; outline-offset: 3px; }
      &.is-busy { opacity: 0.6; cursor: progress; }
    }
    .avatar__remove { min-height: t.$touch-target; padding: 0; border: 0; background: none; font: inherit; font-size: 13px; color: t.$danger; text-decoration: underline; cursor: pointer; }
    .avatar__error { font-size: 13px; color: t.$danger; }
  `,
})
export class AvatarEditor {
  private readonly auth = inject(AuthStore);
  private readonly upload = inject(UploadApi);
  readonly label = input('Profile photo');
  readonly hint = input('A clear photo, JPG, PNG or WebP, up to 8 MB.');
  readonly shape = input<'round' | 'square'>('round');
  protected readonly accept = IMAGE_ACCEPT;
  protected readonly url = computed(() => this.auth.user()?.avatarUrl);
  protected readonly initial = computed(() => (this.auth.user()?.name ?? '?').charAt(0).toUpperCase());
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async choose(picker: HTMLInputElement): Promise<void> {
    const file = picker.files?.[0];
    picker.value = '';
    if (!file) return;
    await this.run(async () => {
      const photo = await this.upload.image(file);
      await this.auth.updateMe({ avatarUrl: photo.url });
    });
  }

  protected async remove(): Promise<void> {
    await this.run(() => this.auth.updateMe({ avatarUrl: null }));
  }

  private async run(job: () => Promise<unknown>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await job();
    } catch (e) {
      this.error.set(e instanceof Error ? e.message : friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
