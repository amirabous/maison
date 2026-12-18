import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, inject, input, output, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { friendlyError } from '../../core/auth/auth-errors';
import type { BoardItem, Look, Project } from '../../core/shop/shop.models';
import { StudioApi } from '../../core/shop/studio.api';
import { IMAGE_ACCEPT, MAX_IMAGE_BYTES, UploadApi } from '../../core/shop/upload.api';
import { shrink, sizeOf } from './cutout';
import { PROJECT_ROOMS, PROJECT_STYLES } from './studio-data';

/** "A new room" (NewProject mockup), a window over the projects list. */
@Component({
  selector: 'app-new-project-dialog',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './new-project-dialog.html',
  styleUrl: './new-project-dialog.scss',
})
export class NewProjectDialog {
  private readonly api = inject(StudioApi);
  private readonly upload = inject(UploadApi);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  /** From "Add to a project → A new project" on a Discover look. */
  readonly startLook = input<string | null>(null);
  readonly closed = output<Project | null>();

  protected readonly rooms = PROJECT_ROOMS;
  protected readonly styles = PROJECT_STYLES;
  protected readonly looks = signal<Look[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  /** The photo of the room as it is today (optional), and a preview of it. */
  protected readonly photoAccept = IMAGE_ACCEPT;
  protected readonly photo = signal<File | null>(null);
  protected readonly photoPreview = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    room: ['living'],
    style: ['Scandinavian'],
    budget: ['', Validators.pattern(/^\d[\d\s]*$/)],
    look: [''],
  });

  constructor() {
    afterNextRender(() => {
      this.dialog().nativeElement.showModal();
      if (this.startLook()) this.form.controls.look.setValue(this.startLook()!);
    });
    // Free the preview's memory when the window closes.
    inject(DestroyRef).onDestroy(() => this.setPreview(null));
    this.api.looks({ limit: 30 }).then((page) => this.looks.set(page.items), () => undefined);
  }

  protected pickPhoto(picker: HTMLInputElement): void {
    const file = picker.files?.[0];
    picker.value = '';
    if (!file) return;
    this.error.set(null);
    if (!IMAGE_ACCEPT.split(',').includes(file.type)) {
      this.error.set('Please choose a JPG, PNG or WebP photo.');
      return;
    }
    // Big phone photos are fine: they are made smaller before sending. This only stops huge files.
    if (file.size > MAX_IMAGE_BYTES * 4) {
      this.error.set('This photo is too big. Please choose one under 32 MB.');
      return;
    }
    this.photo.set(file);
    this.setPreview(URL.createObjectURL(file));
  }

  protected clearPhoto(): void {
    this.photo.set(null);
    this.setPreview(null);
  }

  private setPreview(url: string | null): void {
    const old = this.photoPreview();
    if (old) URL.revokeObjectURL(old);
    this.photoPreview.set(url);
  }

  /** Makes the room photo lighter, sends it, and returns it as a large picture for the top-left of the board. */
  private async sendRoomPhoto(file: File): Promise<BoardItem> {
    const image = await shrink(file, 'image/jpeg');
    const size = await sizeOf(image);
    const name = (file.name.replace(/\.[^.]+$/, '') || 'room').slice(0, 80);
    const saved = await this.upload.image(new File([image], `${name}.jpg`, { type: 'image/jpeg' }));
    const width = 520;
    const height = Math.max(120, Math.round((size.height / size.width) * width));
    return { type: 'image', imageUrl: saved.url, label: 'The room today', x: 20, y: 20, width, height, z: 0 };
  }

  protected close(project: Project | null = null): void {
    this.dialog().nativeElement.close();
    this.closed.emit(project);
  }

  protected async create(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set(this.form.controls.name.invalid ? 'Please give your project a name.' : 'The budget must be a number, in TND.');
      return;
    }
    const v = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    try {
      // The photo is sent first: if it fails, nothing is created and the message says why.
      const photo = this.photo();
      const roomPhoto = photo ? await this.sendRoomPhoto(photo) : null;
      const project = await this.api.createProject({
        name: v.name.trim(),
        room: v.room,
        style: v.style,
        budgetCents: Number(v.budget.replace(/\s/g, '') || 0) * 100,
        status: 'planning',
      });
      // The room as it is today goes on the board first; the look's pieces go below it.
      if (roomPhoto) await this.api.saveBoard(project._id, [roomPhoto]);
      // "Start from a Discover look": put its pieces on the new board.
      if (v.look) {
        const look = await this.api.look(v.look);
        const ids = look.products.map((p) => (typeof p === 'string' ? p : p._id));
        if (ids.length) await this.api.addPiecesToBoard(project._id, ids);
      }
      this.close(project);
    } catch (e) {
      this.error.set(e instanceof Error ? e.message : friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
