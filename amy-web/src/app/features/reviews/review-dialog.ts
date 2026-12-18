import { ChangeDetectionStrategy, Component, ElementRef, computed, inject, input, output, signal, viewChild, afterNextRender } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { PeopleApi } from '../../core/shop/people.api';

export interface ReviewTarget {
  type: 'product' | 'designer';
  id: string;
  /** "Lune lounge chair" or "Selma Gharbi" */
  name: string;
  /** "Delivered · 3 October 2026" */
  caption: string;
}

const WORDS = ['', 'Disappointing', 'Could be better', 'Good', 'Very good', 'Exceptional'];

/**
 * "Write a review" window (Review mockup). Uses the browser's own <dialog>,
 * so Escape closes it and keyboard focus stays inside.
 */
@Component({
  selector: 'app-review-dialog',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './review-dialog.html',
  styleUrl: './review-dialog.scss',
})
export class ReviewDialog {
  private readonly api = inject(PeopleApi);
  private readonly user = inject(AuthStore).user;
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  readonly target = input.required<ReviewTarget>();
  readonly closed = output<boolean>(); // true = a review was published

  protected readonly rating = signal(0);
  protected readonly hover = signal(0);
  protected readonly word = computed(() => WORDS[this.hover() || this.rating()]);
  protected readonly stars = [1, 2, 3, 4, 5];
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  /** "Camille R." — how the name is shown under the review. */
  protected readonly publicName = computed(() => {
    const [first, last] = (this.user()?.name ?? '').split(' ');
    return last ? `${first} ${last[0]}.` : first;
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', Validators.maxLength(120)],
    comment: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(1000)]],
  });
  protected readonly length = signal(0);

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
    this.form.controls.comment.valueChanges.subscribe((v) => this.length.set(v.length));
  }

  protected close(published = false): void {
    this.dialog().nativeElement.close();
    this.closed.emit(published);
  }

  protected async publish(): Promise<void> {
    if (!this.rating()) {
      this.error.set('Please choose from one to five stars.');
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Please write a few words (at least 10 characters).');
      return;
    }
    const { title, comment } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.api.writeReview({
        targetType: this.target().type,
        targetId: this.target().id,
        rating: this.rating(),
        title: title.trim(),
        comment: comment.trim(),
      });
      this.close(true);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
