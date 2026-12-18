import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import type { DiaryEntry, DiaryStep } from './shop.models';

/** The steps an atelier can post, in the order a piece is made. */
export const DIARY_STEPS: { value: DiaryStep; label: string; hint: string }[] = [
  { value: 'started', label: 'Work has started', hint: 'The wood is chosen, the first cuts are made' },
  { value: 'making', label: 'Taking shape', hint: 'The frame, the joints, the weaving…' },
  { value: 'finishing', label: 'The finishing touches', hint: 'Sanding, oil, fabric, polishing' },
  { value: 'ready', label: 'Ready to leave the workshop', hint: 'Checked, wrapped and waiting for the carrier' },
  { value: 'note', label: 'A word from the workshop', hint: 'Anything you want to share' },
];

export function diaryLabel(step: DiaryStep): string {
  return DIARY_STEPS.find((s) => s.value === step)?.label ?? step;
}

/**
 * The workshop diary of one piece, as a vertical timeline with photos.
 * <app-diary [entries]="item.diary" [maker]="'Maison Oréa'" />
 */
@Component({
  selector: 'app-diary',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (list().length) {
      <ol class="dy" [attr.aria-label]="'Workshop diary' + (maker() ? ' of ' + maker() : '')">
        @for (e of list(); track e._id; let first = $first) {
          <li class="dy__entry" [class.is-latest]="first">
            <span class="dy__dot" aria-hidden="true"></span>
            <div class="dy__body">
              <span class="dy__when">{{ e.at | date: 'd MMM · HH:mm' }}</span>
              <span class="dy__title">{{ label(e.step) }}</span>
              @if (e.note) { <p class="dy__note">“{{ e.note }}”</p> }
              @if (e.imageUrl) {
                <a class="dy__photo" [href]="e.imageUrl" target="_blank" rel="noopener"><img [src]="e.imageUrl" alt="Photo from the workshop" loading="lazy" /></a>
              }
            </div>
          </li>
        }
      </ol>
    }
  `,
  styles: `
    @use 'tokens' as t;
    .dy { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; }
    .dy__entry { position: relative; display: flex; gap: 18px; padding-bottom: 22px;
      &::before { content: ''; position: absolute; left: 5px; top: 14px; bottom: 0; width: 1px; background: t.$line-strong; }
      &:last-child { padding-bottom: 0; &::before { display: none; } } }
    .dy__dot { flex: 0 0 11px; height: 11px; margin-top: 4px; border: 1px solid t.$ink; border-radius: 50%; background: t.$bone; z-index: 1;
      .is-latest & { background: t.$gold; border-color: t.$gold; box-shadow: 0 0 0 5px rgba(184, 146, 84, 0.18); animation: dy-pulse 2.4s ease-in-out infinite; } }
    @keyframes dy-pulse { 50% { box-shadow: 0 0 0 9px rgba(184, 146, 84, 0.05); } }
    @media (prefers-reduced-motion: reduce) { .dy__dot { animation: none !important; } }
    .dy__body { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
    .dy__when { font-size: 10px; letter-spacing: 0.22em; text-transform: uppercase; color: t.$text-muted; }
    .dy__title { font-family: t.$font-display; font-size: 21px; line-height: 1.2; color: t.$ink; }
    .dy__note { margin: 0; font-size: 14px; line-height: 1.6; color: t.$text-body; font-style: italic; }
    .dy__photo { display: block; width: min(320px, 100%); margin-top: 4px; overflow: hidden;
      img { display: block; width: 100%; aspect-ratio: 4 / 3; object-fit: cover; transition: transform 0.8s t.$ease-lux; }
      &:hover img { transform: scale(1.04); } }
  `,
})
export class Diary {
  readonly entries = input<DiaryEntry[] | undefined>([]);
  readonly maker = input('');
  /** Newest first. */
  protected readonly list = computed(() => [...(this.entries() ?? [])].reverse());
  protected readonly label = diaryLabel;
}
