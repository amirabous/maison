import {
  ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, computed, effect, inject, input, signal, viewChild,
} from '@angular/core';
import type { Product } from '../../core/shop/shop.models';
import type { PieceScene } from './piece-scene';

/**
 * The 3D view of a piece: drawn at its real size, turned with the mouse or a finger,
 * in daylight or in the evening with its lamps on.
 * three.js (≈600 KB) is downloaded only when this view comes near the screen.
 */
@Component({
  selector: 'app-piece-3d',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="p3" [class.is-evening]="evening()" [class.is-ready]="ready()">
      <canvas #canvas class="p3__canvas" [attr.aria-label]="'3D view of ' + product().name + ' — drag to turn it'" role="img"></canvas>
      @if (!ready()) {
        <div class="p3__loading">
          @if (failed()) { <span>3D is not available on this device.</span> } @else { <span class="p3__spin"></span><span>Building the piece in 3D…</span> }
        </div>
      }
      <div class="p3__top">
        <span class="p3__tag">3D · real size</span>
        @if (size()) { <span class="p3__size">{{ size() }}</span> }
      </div>
      <div class="p3__bar">
        <button type="button" class="p3__btn" [attr.aria-pressed]="evening()" (click)="evening.set(!evening())">
          <span aria-hidden="true">{{ evening() ? '☾' : '☀' }}</span>{{ evening() ? 'Evening' : 'Daylight' }}
        </button>
        <button type="button" class="p3__btn" (click)="reset()"><span aria-hidden="true">⟲</span>Reset view</button>
        <span class="p3__hint">Drag to turn · scroll or pinch to come closer</span>
      </div>
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    :host { display: block; }
    .p3 { position: relative; height: 100%; min-height: 420px; background: #ebe4d9; overflow: hidden; transition: background 1.2s;
      &.is-evening { background: #2a221c; } }
    .p3__canvas { display: block; width: 100%; height: 100%; min-height: inherit; cursor: grab; touch-action: none; opacity: 0; transition: opacity 1s t.$ease-lux;
      &:active { cursor: grabbing; } }
    .is-ready .p3__canvas { opacity: 1; }
    .p3__loading { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px;
      font-size: 11px; letter-spacing: 0.25em; text-transform: uppercase; color: t.$text-muted; }
    .p3__spin { width: 34px; height: 34px; border: 1px solid t.$line-strong; border-top-color: t.$gold; border-radius: 50%; animation: p3-spin 1s linear infinite; }
    @keyframes p3-spin { to { transform: rotate(360deg); } }
    .p3__top { position: absolute; top: 18px; left: 18px; right: 18px; display: flex; justify-content: space-between; gap: 12px; pointer-events: none; }
    .p3__tag, .p3__size { padding: 7px 12px; background: rgba(250, 247, 242, 0.82); backdrop-filter: blur(6px); font-size: 10px; letter-spacing: 0.25em; text-transform: uppercase; color: t.$ink; }
    .p3__bar { position: absolute; left: 18px; right: 18px; bottom: 18px; display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .p3__btn { display: inline-flex; align-items: center; gap: 8px; min-height: 38px; padding: 0 14px; border: 0; background: rgba(250, 247, 242, 0.88);
      backdrop-filter: blur(6px); font: inherit; font-size: 12px; letter-spacing: 0.08em; color: t.$ink; cursor: pointer;
      span { font-size: 14px; } &:hover { background: t.$bone; } &[aria-pressed='true'] { background: t.$gold; color: t.$night; } }
    .p3__hint { margin-left: auto; font-size: 11px; color: t.$text-muted; .is-evening & { color: rgba(236, 232, 225, 0.6); }
      @media (max-width: 600px) { display: none; } }
  `,
})
export class Piece3d {
  readonly product = input.required<Product>();

  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  protected readonly ready = signal(false);
  protected readonly failed = signal(false);
  protected readonly evening = signal(false);
  private scene: PieceScene | null = null;

  protected readonly size = computed(() => {
    const d = this.product().dimensionsCm;
    if (!d?.width && !d?.height) return '';
    return [d.width && `W ${d.width}`, d.depth && `D ${d.depth}`, d.height && `H ${d.height}`].filter(Boolean).join(' · ') + ' cm';
  });

  /** The main material's color: the piece's tone, or a warm neutral. */
  private readonly color = computed(() => TONE_HEX[this.product().color ?? ''] ?? '#cbb89c');

  constructor() {
    const destroyRef = inject(DestroyRef);
    const host = inject(ElementRef<HTMLElement>).nativeElement as HTMLElement;

    afterNextRender(() => {
      let started = false;
      let visible = false;
      const watch = new IntersectionObserver(
        ([entry]) => {
          visible = entry.isIntersecting;
          if (visible && !started) {
            started = true;
            void this.start();
          }
          this.scene?.setRunning(visible);
        },
        { rootMargin: '300px' },
      );
      watch.observe(host);
      const resize = new ResizeObserver(() => this.scene?.resize());
      resize.observe(host);
      destroyRef.onDestroy(() => {
        watch.disconnect();
        resize.disconnect();
        this.scene?.dispose();
        this.scene = null;
      });
    });

    effect(() => this.scene?.setEvening(this.evening()));
  }

  private async start(): Promise<void> {
    try {
      const { createPieceScene } = await import('./piece-scene');
      const p = this.product();
      this.scene = createPieceScene(
        this.canvas().nativeElement,
        {
          name: p.name,
          category: p.category.slug,
          material: p.material,
          width: p.dimensionsCm?.width,
          height: p.dimensionsCm?.height,
          depth: p.dimensionsCm?.depth,
          hex: this.color(),
        },
        () => this.ready.set(true),
      );
      this.scene.setEvening(this.evening());
      this.scene.setRunning(true);
    } catch {
      this.failed.set(true);
    }
  }

  protected reset(): void {
    this.scene?.resetView();
  }
}

/** Colors for the "Tone" names used in the shop filters. */
const TONE_HEX: Record<string, string> = {
  Bone: '#e8e0d0', Sand: '#d8c6a5', Ivory: '#ece4d4', Moss: '#5f6b4e', Sage: '#8a9a7b', Walnut: '#6b4a32',
  Chocolate: '#4a3026', Burgundy: '#6b2430', Brass: '#b89254', Oak: '#c49a6c', Cream: '#e6dccb', Ebony: '#2b2522',
  Terracotta: '#b5643f', Black: '#2b2522', White: '#f2efe9', Grey: '#9a948c',
};
