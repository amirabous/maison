import { ChangeDetectionStrategy, Component, computed, inject, input, model, output, signal } from '@angular/core';
import { friendlyError } from '../../auth/auth-errors';
import { IMAGE_ACCEPT, UploadApi } from '../../shop/upload.api';

/**
 * A list of photos to upload, reorder and remove (product photos, portfolio...). The first one is the cover.
 * <app-photo-list [(photos)]="photos" [max]="10" (busy)="uploading.set($event)" />
 * The original file is kept as it is: no cropping or compression.
 */
@Component({
  selector: 'app-photo-list',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="photos">
      <span class="photos__hint">{{ photos().length }} of {{ max() }} · JPG, PNG or WebP, up to 8 MB each. The first photo is the cover.</span>
      <ul class="photos__list">
        @for (url of photos(); track url; let first = $first) {
          <li class="photo">
            <img class="photo__img" [src]="url" alt="" />
            @if (first) { <span class="photo__cover">Cover</span> }
            <div class="photo__actions">
              @if (!first) { <button type="button" (click)="makeCover(url)">Make cover</button> }
              <button type="button" class="danger" (click)="remove(url)">Remove</button>
            </div>
          </li>
        }
        @for (n of sending(); track n) {
          <li class="photo"><span class="photo__img photo__img--loading">Sending…</span></li>
        }
        @if (photos().length + uploading() < max()) {
          <li>
            <label class="photos__add">
              <span aria-hidden="true">+</span>
              <span>Add photos</span>
              <input #picker type="file" class="visually-hidden" multiple [accept]="accept" (change)="add(picker)" />
            </label>
          </li>
        }
      </ul>
      @if (error(); as e) { <span class="photos__error" role="alert">{{ e }}</span> }
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    .photos { display: flex; flex-direction: column; gap: 14px; }
    .photos__hint { font-size: 13px; color: t.$text-muted; }
    .photos__list { margin: 0; padding: 0; list-style: none; display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 16px; }
    .photo { position: relative; display: flex; flex-direction: column; gap: 6px; }
    .photo__img { width: 100%; aspect-ratio: 1; object-fit: cover; background: t.$paper; }
    .photo__img--loading { display: flex; align-items: center; justify-content: center; font-size: 12px; color: t.$text-muted; }
    .photo__cover { position: absolute; top: 8px; left: 8px; padding: 4px 8px; background: rgba(236, 232, 225, 0.92); font-size: 9px; letter-spacing: 0.25em; text-transform: uppercase; }
    .photo__actions { display: flex; gap: 14px; flex-wrap: wrap;
      button { min-height: 32px; padding: 0; border: 0; background: none; font: inherit; font-size: 12px; text-decoration: underline; cursor: pointer; }
      .danger { color: t.$danger; } }
    .photos__add {
      width: 100%; aspect-ratio: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px;
      border: 1px dashed t.$line-strong; color: t.$text-muted; font-size: 13px; cursor: pointer;
      span[aria-hidden] { font-size: 26px; line-height: 1; }
      &:hover { color: t.$ink; border-color: t.$ink; }
      &:focus-within { outline: 1px solid t.$ink; outline-offset: 3px; }
    }
    .photos__error { font-size: 13px; color: t.$danger; }
  `,
})
export class PhotoList {
  private readonly upload = inject(UploadApi);
  readonly photos = model<string[]>([]);
  readonly max = input(10);
  /** true while photos are still being sent (so the page can wait before saving). */
  readonly busy = output<boolean>();
  protected readonly accept = IMAGE_ACCEPT;
  protected readonly uploading = signal(0);
  protected readonly sending = computed(() => Array.from({ length: this.uploading() }, (_, i) => i));
  protected readonly error = signal<string | null>(null);

  protected async add(picker: HTMLInputElement): Promise<void> {
    const files = [...(picker.files ?? [])].slice(0, this.max() - this.photos().length - this.uploading());
    picker.value = '';
    this.error.set(null);
    for (const file of files) {
      this.setUploading(1);
      try {
        const photo = await this.upload.image(file);
        this.photos.update((list) => [...list, photo.url]);
      } catch (e) {
        this.error.set(e instanceof Error ? e.message : friendlyError(e));
      } finally {
        this.setUploading(-1);
      }
    }
  }

  private setUploading(change: number): void {
    this.uploading.update((n) => n + change);
    this.busy.emit(this.uploading() > 0);
  }

  protected makeCover(url: string): void {
    this.photos.update((list) => [url, ...list.filter((u) => u !== url)]);
  }

  protected remove(url: string): void {
    this.photos.update((list) => list.filter((u) => u !== url));
  }
}
