import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { type AmyNotification, NotificationStore } from '../../notifications/notification.store';

/**
 * "Notices (2)" — opens a small panel with the latest notifications.
 * <app-bell />  on light pages,  <app-bell tone="dark" align="left" />  on dark ones.
 */
@Component({
  selector: 'app-bell',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:click)': 'outside($event)',
    '(document:keydown.escape)': 'open.set(false)',
  },
  template: `
    <div class="bell" [class.bell--dark]="tone() === 'dark'">
      <button type="button" class="bell__button" [attr.aria-expanded]="open()" aria-controls="bell-panel"
              [attr.aria-label]="'Notifications, ' + store.unread() + ' unread'" (click)="toggle()">
        Notices
        @if (store.unread()) { <span class="bell__count" aria-hidden="true">{{ store.unread() }}</span> }
      </button>

      @if (open()) {
        <div id="bell-panel" class="bell__panel" [class.bell__panel--left]="align() === 'left'" role="dialog" aria-label="Notifications">
          <div class="bell__head">
            <span class="bell__label">Notifications</span>
            @if (store.unread()) {
              <button type="button" class="bell__all" (click)="store.readAll()">Mark all read</button>
            }
          </div>
          <ul class="bell__list">
            @for (n of store.items(); track n._id) {
              <li>
                <button type="button" class="bell__item" [class.is-unread]="!n.read" (click)="go(n)">
                  <span class="bell__title">{{ n.title }}</span>
                  <span class="bell__body">{{ n.body }}</span>
                  <span class="bell__date">{{ n.createdAt | date: 'd MMM, HH:mm' }}</span>
                </button>
              </li>
            } @empty {
              <li class="bell__empty">Nothing yet. We will let you know here.</li>
            }
          </ul>
        </div>
      }
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    :host { display: inline-block; }
    .bell { position: relative; }
    .bell__button {
      display: inline-flex; align-items: center; gap: 8px; min-height: t.$touch-target; padding: 0;
      border: 0; background: none; color: inherit; font: inherit; letter-spacing: inherit; text-transform: inherit; cursor: pointer;
    }
    .bell__count {
      min-width: 18px; height: 18px; padding: 0 5px; border-radius: 9px; background: #9a7a4c; color: #fff;
      font-size: 10px; line-height: 18px; letter-spacing: 0; text-align: center;
    }
    .bell__panel {
      position: absolute; z-index: 50; top: calc(100% + 8px); right: 0; width: min(360px, calc(100vw - 32px));
      max-height: 70vh; overflow-y: auto; background: t.$bone; color: t.$ink; border: 1px solid t.$line-strong;
      box-shadow: 0 18px 50px rgba(20, 18, 15, 0.18); text-transform: none; letter-spacing: normal;
      &--left { right: auto; left: 0; }
    }
    .bell__head { display: flex; justify-content: space-between; align-items: center; padding: 16px 18px; border-bottom: 1px solid t.$line; }
    .bell__label { font-size: 10px; letter-spacing: 0.3em; text-transform: uppercase; }
    .bell__all { border: 0; background: none; font: inherit; font-size: 12px; color: t.$text-muted; text-decoration: underline; cursor: pointer; }
    .bell__list { margin: 0; padding: 0; list-style: none; }
    .bell__item {
      width: 100%; display: flex; flex-direction: column; gap: 4px; padding: 14px 18px; border: 0; border-bottom: 1px solid t.$line;
      border-left: 2px solid transparent; background: none; color: t.$ink; font: inherit; text-align: left; cursor: pointer;
      &:hover { background: t.$paper; }
      &.is-unread { border-left-color: #9a7a4c; .bell__title { font-weight: t.$weight-regular; } }
    }
    .bell__title { font-size: 15px; }
    .bell__body { font-size: 13px; line-height: 1.55; color: t.$text-body; white-space: pre-line; }
    .bell__date { font-size: 11px; color: t.$text-muted; }
    .bell__empty { padding: 24px 18px; font-size: 14px; color: t.$text-muted; }
  `,
})
export class Bell {
  protected readonly store = inject(NotificationStore);
  private readonly router = inject(Router);
  private readonly host = inject(ElementRef<HTMLElement>);
  readonly tone = input<'light' | 'dark'>('light');
  readonly align = input<'left' | 'right'>('right');
  protected readonly open = signal(false);

  protected toggle(): void {
    this.open.update((o) => !o);
    if (this.open()) void this.store.refresh();
  }

  protected async go(n: AmyNotification): Promise<void> {
    this.open.set(false);
    await this.store.markRead(n);
    if (n.link) await this.router.navigateByUrl(n.link);
  }

  protected outside(event: Event): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) this.open.set(false);
  }
}
