import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import type { PortfolioItem } from '../../core/auth/user.model';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { moodFor } from '../../core/shop/mood';
import { PeopleApi } from '../../core/shop/people.api';
import { ProApi } from '../../core/shop/pro.api';
import { IMAGE_ACCEPT, UploadApi } from '../../core/shop/upload.api';
import { designerLinks } from './designer-links';

/** "Your portfolio" (Portfolio mockup): the projects shown on the public profile. */
@Component({
  selector: 'app-portfolio-page',
  imports: [ReactiveFormsModule, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './portfolio-page.html',
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './portfolio-page.scss'],
})
export class PortfolioPage {
  private readonly api = inject(ProApi);
  private readonly auth = inject(AuthStore);

  protected readonly items = signal<PortfolioItem[]>(this.auth.user()?.designerProfile?.portfolio ?? []);
  private readonly openRequests = signal(0);
  protected readonly links = computed(() => designerLinks(this.openRequests()));
  /** null = form closed, 'new' = adding, or the id being edited. */
  protected readonly editing = signal<string | null>(null);
  protected readonly busy = signal(false);
  private readonly upload = inject(UploadApi);
  protected readonly accept = IMAGE_ACCEPT;
  protected readonly maxPhotos = 10;
  /** The photos of the project being edited; the first one is the cover. */
  protected readonly photos = signal<string[]>([]);
  protected readonly uploading = signal(0);
  /** One grey square per photo still being sent. */
  protected readonly sending = computed(() => Array.from({ length: this.uploading() }, (_, i) => i));
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(150)]],
    room: [''],
    style: [''],
    year: [String(new Date().getFullYear())],
    story: [''],
  });

  constructor() {
    inject(PeopleApi).appointments().then(
      (page) => this.openRequests.set(page.items.filter((a) => a.status === 'requested').length),
      () => undefined,
    );
  }

  protected mood(item: PortfolioItem): string {
    return moodFor({ _id: item._id });
  }

  /** The description is stored as "Living · Classic · 2025" followed by an optional story on the next line. */
  private split(description = '') {
    const [first, ...rest] = description.split('\n');
    const [room = '', style = '', year = ''] = first.split(' · ');
    return { room, style, year, story: rest.join('\n').trim() };
  }

  protected meta(item: PortfolioItem): string {
    return (item.description ?? '').split('\n')[0];
  }

  protected add(): void {
    this.form.reset({ title: '', room: '', style: '', year: String(new Date().getFullYear()), story: '' });
    this.photos.set([]);
    this.editing.set('new');
    this.message.set(null);
  }

  protected edit(item: PortfolioItem): void {
    this.form.reset({ title: item.title, ...this.split(item.description) });
    this.photos.set([...item.imageUrls]);
    this.editing.set(item._id);
    this.message.set(null);
  }

  protected async save(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const line = [v.room.trim(), v.style.trim(), v.year.trim()].filter(Boolean).join(' · ');
    const body = { title: v.title.trim(), description: [line, v.story.trim()].filter(Boolean).join('\n'), imageUrls: this.photos() };
    this.busy.set(true);
    try {
      const id = this.editing();
      if (id === 'new') {
        const created = await this.api.addPortfolioItem(body);
        this.items.update((list) => [...list, created]);
      } else if (id) {
        const updated = await this.api.updatePortfolioItem(id, body);
        this.items.update((list) => list.map((i) => (i._id === id ? updated : i)));
      }
      this.editing.set(null);
      this.message.set({ ok: true, text: 'Saved — it shows on your public profile.' });
      void this.auth.loadProfile();
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  /** Sends the chosen photos one after the other, up to 10 per project. */
  protected async addPhotos(input: HTMLInputElement): Promise<void> {
    const files = [...(input.files ?? [])].slice(0, this.maxPhotos - this.photos().length);
    input.value = '';
    this.message.set(null);
    for (const file of files) {
      this.uploading.update((n) => n + 1);
      try {
        const photo = await this.upload.image(file);
        this.photos.update((list) => [...list, photo.url]);
      } catch (e) {
        this.message.set({ ok: false, text: e instanceof Error ? e.message : friendlyError(e) });
      } finally {
        this.uploading.update((n) => n - 1);
      }
    }
  }

  protected makeCover(url: string): void {
    this.photos.update((list) => [url, ...list.filter((u) => u !== url)]);
  }

  protected removePhoto(url: string): void {
    this.photos.update((list) => list.filter((u) => u !== url));
  }

  protected async remove(item: PortfolioItem): Promise<void> {
    if (!confirm(`Remove “${item.title}” from your portfolio?`)) return;
    try {
      await this.api.removePortfolioItem(item._id);
      this.items.update((list) => list.filter((i) => i._id !== item._id));
      if (this.editing() === item._id) this.editing.set(null);
      void this.auth.loadProfile();
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }
}
