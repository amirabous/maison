import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { moodFor } from '../../core/shop/mood';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type {
  CartLine, CartView, DeliveryChoice, DeliveryExtra, DeliveryMethod, DeliveryOptions, DeliverySlot, Product, Quote,
} from '../../core/shop/shop.models';

const COUNTRIES = ['Tunisia', 'Algeria', 'Morocco', 'Libya', 'France', 'Italy'];

/** Bag + delivery + order summary on one page (Cart mockup). */
@Component({
  selector: 'app-cart-page',
  imports: [RouterLink, ReactiveFormsModule, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './cart-page.html',
  styleUrl: './cart-page.scss',
})
export class CartPage {
  private readonly api = inject(ShopApi);
  private readonly router = inject(Router);
  private readonly user = inject(AuthStore).user;

  protected readonly countries = COUNTRIES;
  protected readonly moodFor = moodFor;

  protected readonly cart = signal<CartView | null>(null);
  protected readonly loadError = signal<string | null>(null);
  protected readonly lineBusy = signal<string | null>(null);
  protected readonly placing = signal(false);
  protected readonly orderError = signal<string | null>(null);
  /** For testing the "card declined" path without a real card. */
  protected readonly simulateDecline = signal(false);
  /** The last attempt was refused because of the test box. */
  protected readonly declined = signal(false);

  // ── Delivery choices (priced by the server for this bag and country) ─────
  protected readonly options = signal<DeliveryOptions | null>(null);
  protected readonly method = signal<DeliveryMethod>('standard');
  protected readonly extras = signal<Set<DeliveryExtra>>(new Set());
  protected readonly slot = signal<DeliverySlot>('any');
  protected readonly giftMessage = signal('');
  protected readonly promoInput = signal('');
  protected readonly promoCode = signal<string | undefined>(undefined);
  protected readonly promoError = signal<string | null>(null);
  protected readonly quote = signal<Quote | null>(null);
  protected readonly quoting = signal(false);
  private quoteRun = 0;

  /** The extras that make sense with the chosen method. */
  protected readonly extraChoices = computed(() =>
    (this.options()?.extras ?? []).filter((e) => !e.notWith.includes(this.method())),
  );

  /** Lines grouped by atelier: "Shipped by Atelier Nord". */
  protected readonly groups = computed(() => {
    const groups = new Map<string, { vendor: string; lines: CartLine[] }>();
    for (const line of this.cart()?.items ?? []) {
      const atelier = line.product?.atelier;
      const key = atelier?._id ?? 'unknown';
      const vendor = atelier?.atelierProfile?.shopName || atelier?.name || 'Unavailable pieces';
      if (!groups.has(key)) groups.set(key, { vendor, lines: [] });
      groups.get(key)!.lines.push(line);
    }
    return [...groups.values()];
  });

  protected readonly pieceCount = computed(() => (this.cart()?.items ?? []).reduce((n, l) => n + l.quantity, 0));

  private readonly names = (this.user()?.name ?? '').split(' ');
  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: [this.names[0] ?? '', Validators.required],
    lastName: [this.names.slice(1).join(' '), Validators.required],
    line1: ['', [Validators.required, Validators.minLength(3)]],
    postalCode: [''],
    city: ['', [Validators.required, Validators.minLength(2)]],
    country: ['Tunisia', Validators.required],
    phone: [this.user()?.phone ?? '', [Validators.required, Validators.minLength(6), Validators.maxLength(30)]],
    line2: [''],
  });

  constructor() {
    this.api.cart().then(
      (cart) => {
        this.cart.set(cart);
        if (cart.items.length) this.loadOptions();
      },
      (e) => this.loadError.set(friendlyError(e)),
    );
    // Another country = other prices and methods.
    this.form.controls.country.valueChanges
      .pipe(takeUntilDestroyed(inject(DestroyRef)))
      .subscribe(() => this.loadOptions());
  }

  private async loadOptions(): Promise<void> {
    try {
      const options = await this.api.deliveryOptions(this.form.controls.country.value);
      this.options.set(options);
      // Keep the chosen method if it is offered there, otherwise fall back to the first one that is.
      if (!options.methods.find((m) => m.key === this.method())?.available) {
        this.method.set(options.methods.find((m) => m.available)?.key ?? 'standard');
      }
      await this.refreshQuote();
    } catch (e) {
      this.orderError.set(friendlyError(e));
    }
  }

  private choice(): DeliveryChoice {
    const extras = [...this.extras()].filter((x) => this.extraChoices().some((e) => e.key === x));
    return {
      method: this.method(),
      extras,
      slot: this.slot(),
      giftMessage: extras.includes('gift_wrap') ? this.giftMessage().trim() || undefined : undefined,
      promoCode: this.promoCode(),
    };
  }

  /** Asks the server for the exact total (the last answer wins if several are in flight). */
  protected async refreshQuote(): Promise<void> {
    const run = ++this.quoteRun;
    this.quoting.set(true);
    try {
      const quote = await this.api.quote(this.form.controls.country.value, this.choice());
      if (run === this.quoteRun) this.quote.set(quote);
    } catch (e) {
      if (run !== this.quoteRun) return;
      if (this.promoCode()) {
        // Most likely the promo code: drop it and price again without it.
        this.promoError.set(friendlyError(e));
        this.promoCode.set(undefined);
        await this.refreshQuote();
      } else {
        this.orderError.set(friendlyError(e));
      }
    } finally {
      if (run === this.quoteRun) this.quoting.set(false);
    }
  }

  protected chooseMethod(key: DeliveryMethod): void {
    this.method.set(key);
    void this.refreshQuote();
  }

  protected chooseSlot(key: DeliverySlot): void {
    this.slot.set(key);
    void this.refreshQuote();
  }

  protected toggleExtra(key: DeliveryExtra, on: boolean): void {
    this.extras.update((set) => {
      const next = new Set(set);
      if (on) next.add(key);
      else next.delete(key);
      return next;
    });
    void this.refreshQuote();
  }

  protected isIncluded(extra: { includedWith: DeliveryMethod[] }): boolean {
    return extra.includedWith.includes(this.method());
  }

  protected applyPromo(): void {
    const code = this.promoInput().trim().toUpperCase();
    this.promoError.set(null);
    this.promoCode.set(code || undefined);
    void this.refreshQuote();
  }

  protected removePromo(): void {
    this.promoCode.set(undefined);
    this.promoInput.set('');
    this.promoError.set(null);
    void this.refreshQuote();
  }

  /** "Bouclé & wool · Bone" */
  protected details(p: Product): string {
    return [p.material, p.color].filter(Boolean).join(' · ');
  }

  protected async setQuantity(line: CartLine, quantity: number): Promise<void> {
    if (quantity > 99) return;
    this.lineBusy.set(line.productId);
    this.orderError.set(null);
    try {
      this.cart.set(await this.api.setQuantity(line.productId, quantity));
      if (this.cart()?.items.length) void this.loadOptions(); // free delivery and insurance depend on the total
    } catch (e) {
      this.orderError.set(friendlyError(e));
    } finally {
      this.lineBusy.set(null);
    }
  }

  protected async placeOrder(): Promise<void> {
    this.declined.set(false);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.orderError.set('Please complete the delivery details (they are marked in red above).');
      // Bring the first missing field into view.
      setTimeout(() => {
        const field = document.querySelector<HTMLElement>('.delivery .ng-invalid');
        field?.scrollIntoView({ behavior: 'smooth', block: 'center' });
        field?.focus({ preventScroll: true });
      });
      return;
    }
    const v = this.form.getRawValue();
    this.placing.set(true);
    this.orderError.set(null);
    try {
      const order = await this.api.checkout(
        {
          fullName: `${v.firstName} ${v.lastName}`.trim(),
          phone: v.phone.trim(),
          line1: v.line1.trim(),
          line2: v.line2.trim() || undefined,
          city: v.city.trim(),
          postalCode: v.postalCode.trim() || undefined,
          country: v.country,
        },
        this.choice(),
        this.simulateDecline() ? 'failure' : 'success',
      );
      await this.router.navigate(['/orders', order._id, 'confirmed']);
    } catch (e) {
      const code = (e as HttpErrorResponse).error?.error?.code;
      if (code === 'PAYMENT_FAILED') {
        this.declined.set(this.simulateDecline());
        this.orderError.set(
          this.simulateDecline()
            ? 'The "Pretend the card is declined" box was ticked, so the payment was refused on purpose. Nothing was charged and your bag is kept.'
            : 'The payment was declined. Nothing was charged and your bag is kept.',
        );
      } else {
        this.orderError.set(friendlyError(e));
        // Something sold out meanwhile: show the bag as it is now.
        if (code === 'CART_PROBLEM' || code === 'CONFLICT') this.api.cart().then((c) => this.cart.set(c), () => undefined);
      }
    } finally {
      this.placing.set(false);
      // Make sure the message is seen.
      if (this.orderError()) setTimeout(() => document.getElementById('order-error')?.scrollIntoView({ behavior: 'smooth', block: 'center' }));
    }
  }
}
