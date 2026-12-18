import { Pipe, PipeTransform } from '@angular/core';

const numbers = new Intl.NumberFormat('en-US', { minimumFractionDigits: 0, maximumFractionDigits: 2 });

/** Money is stored in cents: {{ 248000 | price: 'TND' }} → "2 480 TND". */
export function formatPrice(cents: number, currency = 'TND'): string {
  return `${numbers.format(cents / 100).replace(/,/g, ' ')} ${currency}`;
}

@Pipe({ name: 'price' })
export class PricePipe implements PipeTransform {
  transform(cents: number | null | undefined, currency = 'TND'): string {
    return cents == null ? '' : formatPrice(cents, currency);
  }
}
