import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiStatusBadge } from '../../system/api-status-badge';

/** Dark footer from the home mockup: link columns and the giant AMY wordmark. */
@Component({
  selector: 'app-footer',
  imports: [ApiStatusBadge, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <footer class="footer grain">
      <div class="footer__top">
        <div class="footer__intro">
          <span class="ornament" aria-hidden="true"></span>
          <p class="display footer__lead">Furniture from independent ateliers, and the designers who bring rooms <span class="italic">to life.</span></p>
        </div>
        <div class="footer__cols">
          @for (col of columns; track col.title) {
            <div class="footer__col">
              <span class="eyebrow">{{ col.title }}</span>
              @for (link of col.links; track link.label) {
                <a [routerLink]="link.path" [queryParams]="link.query">{{ link.label }}</a>
              }
            </div>
          }
        </div>
      </div>
      <div class="footer__word" aria-hidden="true">
        <span class="display">AMY</span>
        <span class="footer__tag">Maison de design · Est. 2026</span>
      </div>
      <div class="footer__bottom">
        <span>© {{ year }} Amy. All rights reserved.</span>
        <app-api-status-badge />
        <span>Privacy · Terms</span>
      </div>
    </footer>
  `,
  styles: `
    @use 'tokens' as t;
    .footer {
      display: flex; flex-direction: column; gap: t.$space-8;
      padding: t.$space-9 t.$gutter-phone t.$space-5;
      background:
        radial-gradient(ellipse 60% 50% at 50% 100%, rgba(201, 167, 122, 0.08), transparent 70%),
        t.$night;
      color: t.$bone;
      border-top: 1px solid t.$gold-faint;
      @include t.tablet-up { padding-inline: t.$gutter-desktop; }
      > * { position: relative; z-index: 2; }
    }
    .footer__top { display: flex; flex-wrap: wrap; gap: t.$space-7; justify-content: space-between; }
    .footer__intro { flex: 1 1 380px; max-width: 520px; display: flex; flex-direction: column; gap: t.$space-5; }
    .footer__lead { font-size: clamp(28px, 2.6vw, 36px); line-height: 1.22; }
    .footer__cols { display: flex; flex-wrap: wrap; gap: t.$space-7; }
    .footer__col {
      display: flex; flex-direction: column; gap: 16px; min-width: 150px;
      .eyebrow { margin-bottom: 6px; font-size: 10px; }
      a {
        align-self: flex-start;
        font-size: 14px; text-decoration: none; color: rgba(236, 232, 225, 0.78);
        background: linear-gradient(t.$gold, t.$gold) left bottom / 0 1px no-repeat;
        transition: color 0.4s, background-size 0.5s t.$ease-lux;
      }
      a:hover { color: #fff; background-size: 100% 1px; }
    }
    .footer__word {
      display: flex; flex-direction: column; align-items: center; gap: t.$space-4;
      padding-top: t.$space-7;
      border-top: 1px solid rgba(236, 232, 225, 0.1);
      .display {
        padding-left: 0.12em;
        font-size: clamp(88px, 19vw, 300px); line-height: 0.8; letter-spacing: 0.12em;
        background: linear-gradient(180deg, rgba(236, 232, 225, 0.95) 0%, rgba(201, 167, 122, 0.55) 55%, rgba(236, 232, 225, 0.04) 100%);
        -webkit-background-clip: text; background-clip: text; color: transparent;
      }
    }
    .footer__tag { font-size: 10px; letter-spacing: 0.5em; text-transform: uppercase; color: t.$gold; padding-left: 0.5em; }
    .footer__bottom {
      display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: t.$space-3;
      padding-top: t.$space-4; border-top: 1px solid rgba(236, 232, 225, 0.08);
      font-size: 11px; letter-spacing: 0.08em; color: rgba(236, 232, 225, 0.5);
    }
  `,
})
export class Footer {
  protected readonly year = new Date().getFullYear();

  protected readonly columns = [
    {
      title: 'Amy',
      links: [
        { label: 'Collections', path: '/shop' },
        { label: 'Designers', path: '/designers' },
        { label: 'Studio', path: '/studio' },
        { label: 'Discover', path: '/discover' },
        { label: 'The craft map', path: '/map' },
      ],
    },
    {
      title: 'Professionals',
      links: [
        { label: 'Join as a designer', path: '/signup', query: { role: 'designer' } },
        { label: 'Sell your pieces', path: '/signup', query: { role: 'atelier' } },
      ],
    },
    {
      title: 'Client care',
      links: [
        { label: 'Delivery', path: '/delivery' },
        { label: 'Returns', path: '/returns' },
        { label: 'Contact', path: '/contact' },
      ],
    },
  ] as { title: string; links: { label: string; path: string; query?: Record<string, string> }[] }[];
}
