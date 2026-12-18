import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi } from '../../core/shop/atelier.api';
import { DIARY_STEPS, Diary } from '../../core/shop/diary';
import { PhotoList } from '../../core/layout/photo-list/photo-list';
import { moodFor } from '../../core/shop/mood';
import { PricePipe, formatPrice } from '../../core/shop/price.pipe';
import { orderNumber, type DiaryStep, type OrderItem, type Sale } from '../../core/shop/shop.models';
import { atelierLinks, countToPrepare } from './atelier-links';
import { ITEM_LABELS, shortName } from './sale-rows';

/** One order, as its atelier sees it (OrderDetail mockup). Address: /atelier/orders/<order id> */
@Component({
  selector: 'app-sale-page',
  imports: [RouterLink, DatePipe, PricePipe, ReactiveFormsModule, SpaceShell, Diary, PhotoList],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sale-page.html',
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './sale-page.scss'],
})
export class SalePage {
  private readonly api = inject(AtelierApi);
  readonly id = input.required<string>();

  protected readonly sales = signal<Sale[] | null>(null);
  protected readonly sale = computed(() => this.sales()?.find((s) => s.orderId === this.id()) ?? null);
  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales() ?? [])));
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly labels = ITEM_LABELS;
  protected readonly shipping = inject(FormBuilder).nonNullable.group({ carrier: [''], trackingNumber: [''] });

  // The workshop diary: photos and words the client receives while the piece is made
  protected readonly diarySteps = DIARY_STEPS;
  protected readonly diary = inject(FormBuilder).nonNullable.group({ item: [''], step: ['started' as DiaryStep], note: [''] });
  protected readonly diaryPhoto = signal<string[]>([]);
  protected readonly diaryUploading = signal(false);
  protected readonly posting = signal(false);
  /** The pieces still in the workshop (a diary page can be added until delivery). */
  protected readonly inWorkshop = computed(() => (this.sale()?.items ?? []).filter((i) => i.status === 'pending' || i.status === 'shipped'));

  protected readonly number = computed(() => orderNumber({ _id: this.id() }));
  protected readonly total = computed(() => (this.sale()?.items ?? []).reduce((sum, i) => sum + i.priceCents * i.quantity, 0));
  /** Where the order stands for this atelier: the least advanced of its items. */
  protected readonly stage = computed(() => {
    const items = (this.sale()?.items ?? []).filter((i) => i.status !== 'cancelled');
    if (!items.length) return -1;
    return Math.min(...items.map((i) => ({ pending: 0, shipped: 1, delivered: 2, cancelled: -1 })[i.status]));
  });
  protected readonly steps = computed(() => {
    const s = this.sale();
    const items = s?.items ?? [];
    const first = (key: 'shippedAt' | 'deliveredAt') => items.map((i) => i[key]).filter(Boolean).sort()[0];
    return [
      { label: 'Confirmed', date: s?.createdAt, done: this.stage() >= 0 },
      { label: 'Shipped', date: first('shippedAt'), done: this.stage() >= 1 },
      { label: 'Delivered', date: first('deliveredAt'), done: this.stage() >= 2 },
    ];
  });
  protected readonly facts = computed(() => {
    const s = this.sale();
    if (!s) return [];
    const a = s.shippingAddress;
    return [
      { k: 'Client', v: shortName(s.customer?.name) },
      { k: 'Deliver to', v: [a.fullName, a.line1, a.line2, [a.postalCode, a.city].filter(Boolean).join(' '), a.country].filter(Boolean).join(', ') },
      { k: 'Phone', v: a.phone },
      ...(s.delivery
        ? [
            { k: 'Delivery', v: [s.delivery.methodLabel, s.delivery.slot !== 'any' ? s.delivery.slotLabel : ''].filter(Boolean).join(' · ') },
            ...(s.delivery.extras.length ? [{ k: 'To prepare', v: s.delivery.extras.map((x) => x.label).join(', ') }] : []),
            ...(s.delivery.giftMessage ? [{ k: 'Gift card', v: `“${s.delivery.giftMessage}”` }] : []),
          ]
        : []),
      { k: 'Payment', v: s.orderStatus === 'cancelled' ? 'Cancelled and refunded' : `Paid · ${formatPrice(this.total(), 'TND')}` },
      { k: 'Your payout', v: `${formatPrice(Math.round(this.total() * 0.85), 'TND')} after 15% commission` },
    ];
  });

  constructor() {
    effect(() => {
      this.id();
      void this.load();
    });
  }

  private async load(): Promise<void> {
    try {
      this.sales.set((await this.api.sales()).items);
      if (!this.diary.controls.item.value) this.diary.controls.step.setValue(this.nextStep(this.chosenItem()));
    } catch (e) {
      this.sales.set([]);
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  /** Suggests the next step after the last one posted for this piece. */
  protected nextStep(item: OrderItem | undefined): DiaryStep {
    const order: DiaryStep[] = ['started', 'making', 'finishing', 'ready'];
    const done = (item?.diary ?? []).map((e) => order.indexOf(e.step)).filter((i) => i >= 0);
    const next = done.length ? Math.max(...done) + 1 : 0;
    return order[next] ?? 'note';
  }

  protected chosenItem(): OrderItem | undefined {
    const list = this.inWorkshop();
    return list.find((i) => i._id === this.diary.controls.item.value) ?? list[0];
  }

  protected pickItem(id: string): void {
    this.diary.controls.item.setValue(id);
    this.diary.controls.step.setValue(this.nextStep(this.chosenItem()));
  }

  protected async postDiary(): Promise<void> {
    const item = this.chosenItem();
    const v = this.diary.getRawValue();
    if (!item) return;
    if (!v.note.trim() && !this.diaryPhoto().length) {
      this.message.set({ ok: false, text: 'Add a photo or a few words for the client.' });
      return;
    }
    this.posting.set(true);
    this.message.set(null);
    try {
      await this.api.addDiary(this.id(), item._id, { step: v.step, note: v.note.trim(), imageUrl: this.diaryPhoto()[0] });
      await this.load();
      this.diaryPhoto.set([]);
      this.diary.patchValue({ note: '', step: this.nextStep(this.inWorkshop().find((i) => i._id === item._id)) });
      this.message.set({ ok: true, text: 'Posted — the client just received it.' });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.posting.set(false);
    }
  }

  protected mood(item: OrderItem): string {
    return moodFor({ _id: item.product });
  }

  protected pending(): OrderItem[] {
    return (this.sale()?.items ?? []).filter((i) => i.status === 'pending');
  }

  protected shipped(): OrderItem[] {
    return (this.sale()?.items ?? []).filter((i) => i.status === 'shipped');
  }

  /** "Confirm shipment": every piece still to prepare leaves together. */
  protected async ship(): Promise<void> {
    await this.move(this.pending(), 'shipped', 'Shipment confirmed — the client has been told.');
  }

  protected async delivered(): Promise<void> {
    await this.move(this.shipped(), 'delivered', 'Marked as delivered. The client can now review the piece.');
  }

  private async move(items: OrderItem[], status: 'shipped' | 'delivered', done: string): Promise<void> {
    if (!items.length) return;
    const v = this.shipping.getRawValue();
    this.busy.set(true);
    this.message.set(null);
    try {
      for (const item of items) {
        await this.api.updateItem(this.id(), item._id, status, status === 'shipped' ? { carrier: v.carrier.trim() || undefined, trackingNumber: v.trackingNumber.trim() || undefined } : undefined);
      }
      await this.load();
      this.message.set({ ok: true, text: done });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }
}
