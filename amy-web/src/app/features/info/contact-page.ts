import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { ShopApi } from '../../core/shop/shop.api';

const TOPICS = [
  { value: 'order', label: 'An order' },
  { value: 'delivery', label: 'Delivery' },
  { value: 'returns', label: 'A return' },
  { value: 'designer', label: 'Working with a designer' },
  { value: 'atelier', label: 'Selling as an atelier' },
  { value: 'other', label: 'Something else' },
];

/** Contact: a message to the Amy team (every admin receives it as a notification). */
@Component({
  selector: 'app-contact-page',
  imports: [ReactiveFormsModule, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="intro">
      <div class="intro__left">
        <span class="label">Help · Contact</span>
        <h1 class="display intro__title">Write <span class="italic">to us</span></h1>
      </div>
      <p class="intro__text">
        A question about a piece, an order or a delivery? The Amy team reads every message and answers within one working day.
      </p>
    </section>
    <nav class="help-nav" aria-label="Help">
      <a routerLink="/delivery" routerLinkActive="is-active">Delivery</a>
      <a routerLink="/returns" routerLinkActive="is-active">Returns</a>
      <a routerLink="/contact" routerLinkActive="is-active">Contact</a>
    </nav>

    <section class="block">
      <div class="block__head">
        <h2 class="display">Your <span class="italic">message</span></h2>
        <p>For an order, add its number (AMY-…): you find it in your orders.</p>
        <div class="aside">
          <span class="label">Before writing</span>
          <a routerLink="/delivery">Delivery prices and times</a>
          <a routerLink="/returns">Returns and cancellations</a>
          <a routerLink="/orders">Follow my orders</a>
        </div>
      </div>
      <div class="block__body">
        @if (sent()) {
          <div class="card done" role="status">
            <span class="display done__title">Thank you, <span class="italic">{{ sent() }}.</span></span>
            <p>Your message has reached the Amy team. We answer by email within one working day.</p>
            <button type="button" class="link-caps" (click)="again()">Write another message</button>
          </div>
        } @else {
          <form class="form" [formGroup]="form" (ngSubmit)="send()" novalidate>
            <label class="field">
              <span class="label">Your name</span>
              <input class="field__input" formControlName="name" autocomplete="name" />
              @if (form.controls.name.touched && form.controls.name.invalid) { <span class="field__error">Please write your name</span> }
            </label>
            <label class="field">
              <span class="label">Email</span>
              <input class="field__input" type="email" formControlName="email" autocomplete="email" />
              @if (form.controls.email.touched && form.controls.email.invalid) { <span class="field__error">Please write a valid email</span> }
            </label>
            <label class="field">
              <span class="label">About</span>
              <select class="field__input" formControlName="topic">
                @for (t of topics; track t.value) { <option [value]="t.value">{{ t.label }}</option> }
              </select>
            </label>
            <label class="field">
              <span class="label">Order number <span class="muted">(optional)</span></span>
              <input class="field__input" formControlName="orderNumber" placeholder="AMY-4F2A9C" />
            </label>
            <label class="field wide">
              <span class="label">Message</span>
              <textarea class="field__input" rows="6" formControlName="message" maxlength="3000" placeholder="Tell us how we can help…"></textarea>
              @if (form.controls.message.touched && form.controls.message.invalid) { <span class="field__error">A few more words, please (10 characters at least)</span> }
            </label>
            @if (error(); as e) { <p class="notice notice--error wide" role="alert">{{ e }}</p> }
            <div class="wide"><button type="submit" class="btn" [disabled]="busy()">{{ busy() ? 'Sending…' : 'Send the message' }}</button></div>
          </form>
        }
      </div>
    </section>
  `,
  styleUrl: './info.scss',
  styles: `
    @use 'tokens' as t;
    .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 22px 24px;
      @media (max-width: 600px) { grid-template-columns: minmax(0, 1fr); } }
    .wide { grid-column: 1 / -1; }
    textarea.field__input { resize: vertical; min-height: 140px; }
    .aside { display: flex; flex-direction: column; gap: 10px; margin-top: 18px; padding-top: 18px; border-top: 1px solid t.$line;
      a { font-size: 14px; color: t.$ink; } }
    .done { display: flex; flex-direction: column; align-items: flex-start; gap: 14px; }
    .done__title { font-size: 34px; color: t.$ink; }
    .link-caps { padding: 0; border: 0; background: none; cursor: pointer; }
  `,
})
export class ContactPage {
  private readonly api = inject(ShopApi);
  private readonly user = inject(AuthStore).user;

  protected readonly topics = TOPICS;
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  /** The first name of the person, once the message is sent. */
  protected readonly sent = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: [this.user()?.name ?? '', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    email: [this.user()?.email ?? '', [Validators.required, Validators.email]],
    topic: ['order'],
    orderNumber: [''],
    message: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(3000)]],
  });

  protected async send(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.api.contact({
        name: v.name.trim(),
        email: v.email.trim(),
        topic: v.topic,
        orderNumber: v.orderNumber.trim() || undefined,
        message: v.message.trim(),
      });
      this.sent.set(v.name.trim().split(' ')[0]);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected again(): void {
    this.form.controls.message.reset('');
    this.form.controls.orderNumber.reset('');
    this.sent.set(null);
  }
}
