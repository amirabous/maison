import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { friendlyError } from '../../core/auth/auth-errors';
import type { AmyUser, UserStatus } from '../../core/auth/user.model';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import type { VerificationDocument } from '../../core/auth/user.model';
import { documentKindLabel, VerificationApi } from '../../core/auth/verification.api';
import { AdminApi, type AdminStats, type DecisionKind, type UserAction } from '../../core/shop/admin.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { adminLinks, ROLE_LABELS, USER_STATUS } from './admin-links';

type Tab = 'pending' | 'active' | 'rejected';

/** Approvals mockup: designers and ateliers asking to join Amy. */
@Component({
  selector: 'app-approvals-page',
  imports: [DatePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <h1 class="display title">Appli<span class="italic">cations</span></h1>

      <div class="tabs" role="tablist">
        @for (t of tabs; track t.id) {
          <button type="button" class="tab" role="tab" [class.is-on]="tab() === t.id" [attr.aria-selected]="tab() === t.id"
                  (click)="open(t.id)">{{ t.label }}{{ t.id === 'pending' && stats() ? ' · ' + stats()!.pendingApprovals : '' }}</button>
        }
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }

      @if (people() === null) {
        <p class="empty">Loading…</p>
      } @else {
        <div class="split">
          <div class="list">
            @for (u of people(); track u.id) {
              <button type="button" class="list__item" [class.is-on]="chosen()?.id === u.id" (click)="pick(u)">
                <span class="list__top"><span>{{ displayName(u) }}</span><span class="small muted">{{ age(u) }}</span></span>
                <span class="small muted">{{ roles[u.role] }} · {{ city(u) || 'city not given' }}</span>
                @if (u.status === 'pending') {
                  <span class="small" [class.gold]="!!u.verification?.infoRequest">{{ stage(u) }}</span>
                }
              </button>
            } @empty {
              <p class="empty">{{ tab() === 'pending' ? 'No one is waiting. All caught up.' : 'Nobody in this list.' }}</p>
            }
          </div>

          @if (chosen(); as u) {
            <article class="detail">
              <div class="head">
                <div class="head__titles">
                  <span class="label">{{ roles[u.role] }} · applied {{ u.createdAt | date: 'd MMMM y' }}</span>
                  <h2 class="display subtitle">{{ displayName(u) }}</h2>
                  @if (displayName(u) !== u.name) { <span class="small muted">{{ u.name }}</span> }
                </div>
                <span class="badge" [attr.data-tone]="status[u.status].tone">{{ status[u.status].label }}</span>
              </div>

              <dl class="facts">
                @for (f of facts(u); track f.k) {
                  <div><dt class="label">{{ f.k }}</dt><dd>{{ f.v }}</dd></div>
                }
              </dl>

              <div class="note">
                <span class="label">In their words</span>
                <p>{{ about(u) || 'They did not write anything yet.' }}</p>
              </div>

              <div class="note">
                <span class="label">Checks</span>
                <ul class="checks">
                  @for (c of checks(u); track c.label) {
                    <li><span [class.ok]="c.ok" [class.gold]="!c.ok" aria-hidden="true">{{ c.ok ? '✓' : '○' }}</span>
                      <span>{{ c.label }}<span class="visually-hidden">: {{ c.ok ? 'yes' : 'missing' }}</span></span></li>
                  }
                </ul>
              </div>

              <div class="note">
                <span class="label">Documents · {{ u.verification?.documents?.length ?? 0 }}</span>
                @if (u.verification?.documents?.length) {
                  <ul class="docs">
                    @for (d of u.verification!.documents; track d._id) {
                      <li>
                        <span class="docs__name"><span>{{ d.name }}</span><span class="small muted">{{ kindLabel(d.kind) }} · {{ d.uploadedAt | date: 'd MMM y' }}</span></span>
                        <button type="button" class="link" (click)="openDoc(d)">Open</button>
                      </li>
                    }
                  </ul>
                } @else {
                  <p class="small muted">No documents sent yet.</p>
                }
                @if (u.verification?.infoRequest) {
                  <p class="small gold">You asked on {{ u.verification?.infoRequestedAt | date: 'd MMM' }}: “{{ u.verification?.infoRequest }}” — waiting for their answer.</p>
                } @else if (u.verification?.submittedAt) {
                  <p class="small muted">Sent for review on {{ u.verification?.submittedAt | date: 'd MMM, HH:mm' }}.</p>
                }
              </div>

              @if (u.status === 'rejected' && u.rejectionReason) {
                <div class="note"><span class="label">Reason given</span><p>{{ u.rejectionReason }}</p></div>
              }

              @if (u.status === 'pending' || u.status === 'rejected') {
                <div class="compose">
                  <span class="label">Decision</span>
                  <div class="chips" role="group" aria-label="Decision">
                    @for (d of decisions(u); track d.kind) {
                      <button type="button" class="chip" [class.is-on]="decision() === d.kind" [attr.aria-pressed]="decision() === d.kind"
                              (click)="choose(u, d.kind)">{{ d.label }}</button>
                    }
                  </div>

                  @if (decision(); as kind) {
                    <label class="field">
                      <span class="label">Message to {{ u.name }} (sent in their notices and by email)</span>
                      <textarea class="field__input" rows="8" maxlength="1000" [value]="reason()" [disabled]="drafting()"
                                (input)="reason.set($any($event.target).value)"></textarea>
                    </label>
                    <p class="small muted">
                      @if (drafting()) { Writing a draft… }
                      @else if (draftIsAi()) { ✦ Drafted with Gemini — read it and change anything before sending. }
                      @else if (aiAvailable() === false) { Ready-made text. Add a free GEMINI_API_KEY to .env to get AI drafts. }
                      @else { Ready-made text (the AI did not answer). }
                    </p>
                    <div class="compose__ai">
                      <label class="visually-hidden" for="ai-notes">Notes for the AI</label>
                      <input id="ai-notes" class="field__input" maxlength="500" [value]="notes()" (input)="notes.set($any($event.target).value)"
                             placeholder="Notes for the AI, e.g. “the ID photo is blurry”" />
                      <button type="button" class="b b--ghost" [disabled]="drafting()" (click)="draft(u, kind)">Rewrite</button>
                    </div>
                  }
                </div>
              }

              @if (message(); as m) {
                <p class="notice" [class.notice--error]="!m.ok" role="status">{{ m.text }}</p>
              }

              <div class="head__buttons">
                @if (decision(); as kind) {
                  @if (u.status === 'pending' || u.status === 'rejected') {
                    <button type="button" class="b" [class.b--danger]="kind === 'reject'" [disabled]="busy() || drafting() || !reason().trim()"
                            (click)="act(u, kind)">{{ sendLabel[kind] }}</button>
                  }
                }
                @if (u.status === 'active') {
                  <button type="button" class="b b--danger" [disabled]="busy()" (click)="act(u, 'suspend')">Suspend</button>
                }
              </div>
            </article>
          }
        </div>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class ApprovalsPage {
  private readonly api = inject(AdminApi);
  protected readonly roles = ROLE_LABELS;
  protected readonly status = USER_STATUS;
  protected readonly tabs: { id: Tab; label: string }[] = [
    { id: 'pending', label: 'Waiting' },
    { id: 'active', label: 'Approved' },
    { id: 'rejected', label: 'Rejected' },
  ];
  protected readonly tab = signal<Tab>('pending');
  protected readonly people = signal<AmyUser[] | null>(null);
  private readonly chosenId = signal<string | null>(null);
  protected readonly chosen = computed<AmyUser | null>(() => {
    const list = this.people() ?? [];
    return list.find((u) => u.id === this.chosenId()) ?? list[0] ?? null;
  });
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));
  protected readonly reason = signal('');
  private readonly verification = inject(VerificationApi);
  protected readonly kindLabel = documentKindLabel;
  protected readonly decision = signal<DecisionKind | null>(null);
  protected readonly notes = signal('');
  protected readonly drafting = signal(false);
  protected readonly draftIsAi = signal(false);
  protected readonly aiAvailable = signal<boolean | null>(null);
  protected readonly sendLabel: Record<DecisionKind, string> = {
    approve: 'Approve and send',
    request_info: 'Ask and send',
    reject: 'Reject and send',
  };
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  constructor() {
    this.open('pending');
    this.loadStats();
  }

  private loadStats(): void {
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
  }

  protected async open(tab: Tab): Promise<void> {
    this.tab.set(tab);
    this.people.set(null);
    this.message.set(null);
    this.error.set(null);
    try {
      this.people.set(tab === 'pending' ? await this.api.approvals() : await this.professionals(tab));
    } catch (e) {
      this.people.set([]);
      this.error.set(friendlyError(e));
    }
  }

  /** Approved or rejected designers and ateliers. */
  private async professionals(status: UserStatus): Promise<AmyUser[]> {
    const [designers, ateliers] = await Promise.all([
      this.api.users({ role: 'designer', status, limit: 100 }),
      this.api.users({ role: 'atelier', status, limit: 100 }),
    ]);
    return [...designers.items, ...ateliers.items].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  }

  protected pick(u: AmyUser): void {
    this.chosenId.set(u.id);
    this.resetComposer();
    this.message.set(null);
  }

  private resetComposer(): void {
    this.decision.set(null);
    this.reason.set('');
    this.notes.set('');
    this.draftIsAi.set(false);
  }

  protected decisions(u: AmyUser): { kind: DecisionKind; label: string }[] {
    return u.status === 'rejected'
      ? [{ kind: 'approve', label: 'Approve after all' }]
      : [
          { kind: 'approve', label: 'Approve' },
          { kind: 'request_info', label: 'Ask for more' },
          { kind: 'reject', label: 'Reject' },
        ];
  }

  protected stage(u: AmyUser): string {
    const v = u.verification;
    if (v?.infoRequest) return 'Waiting for their answer';
    if (v?.submittedAt) return `${v.documents.length} document(s) to check`;
    return 'No documents sent yet';
  }

  /** Choosing a decision asks Gemini for a first draft of the message. */
  protected choose(u: AmyUser, kind: DecisionKind): void {
    this.decision.set(kind);
    void this.draft(u, kind);
  }

  protected async draft(u: AmyUser, kind: DecisionKind): Promise<void> {
    this.drafting.set(true);
    try {
      const d = await this.api.draftMessage(u.id, kind, this.notes().trim());
      if (this.decision() !== kind) return; // the admin already picked another decision
      this.reason.set(d.text);
      this.draftIsAi.set(d.ai);
      this.aiAvailable.set(d.aiAvailable);
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.drafting.set(false);
    }
  }

  protected async openDoc(d: VerificationDocument): Promise<void> {
    try {
      await this.verification.open(d.file);
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }

  protected async act(u: AmyUser, action: UserAction): Promise<void> {
    this.busy.set(true);
    this.message.set(null);
    try {
      const updated = await this.api.userAction(u.id, action, action === 'suspend' ? undefined : this.reason().trim() || undefined);
      // It leaves this list (e.g. from "Waiting" to "Approved").
      // It leaves this list (e.g. from "Waiting" to "Approved"), or stays with fresh data ("Ask for more").
      this.people.update((list) =>
        (list ?? []).flatMap((p) => (p.id !== u.id ? [p] : updated.status === this.tab() ? [updated] : [])),
      );
      const done: Record<UserAction, string> = {
        approve: 'approved — they can use their space now',
        reject: 'rejected',
        request_info: 'asked for more — the application waits for their answer',
        suspend: 'suspended',
        reactivate: 'active again',
      };
      this.message.set({ ok: true, text: `${this.displayName(u)} is ${done[action]}.` });
      this.resetComposer();
      this.loadStats();
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  protected displayName(u: AmyUser): string {
    return (u.role === 'atelier' ? u.atelierProfile?.shopName : u.designerProfile?.studioName) || u.name;
  }

  protected city(u: AmyUser): string {
    return (u.role === 'atelier' ? u.atelierProfile?.city : u.designerProfile?.city) ?? '';
  }

  protected about(u: AmyUser): string {
    return (u.role === 'atelier' ? u.atelierProfile?.description : u.designerProfile?.bio) ?? '';
  }

  protected age(u: AmyUser): string {
    const days = Math.floor((Date.now() - new Date(u.createdAt).getTime()) / 86_400_000);
    return days < 1 ? 'today' : days === 1 ? '1 day' : `${days} days`;
  }

  protected facts(u: AmyUser): { k: string; v: string }[] {
    const price = new PricePipe();
    const list = [
      { k: 'Email', v: u.email },
      { k: 'Phone', v: u.phone || '—' },
      { k: 'City', v: this.city(u) || '—' },
    ];
    if (u.role === 'designer') {
      const d = u.designerProfile;
      list.push(
        { k: 'Styles', v: d?.specialties?.join(', ') || '—' },
        { k: 'Hourly rate', v: d?.hourlyRateCents ? price.transform(d.hourlyRateCents) : '—' },
        { k: 'Practice', v: d?.yearsOfPractice ? `${d.yearsOfPractice} years` : '—' },
      );
    } else {
      const a = u.atelierProfile;
      list.push(
        { k: 'Founded', v: a?.foundedYear ? String(a.foundedYear) : '—' },
        { k: 'Craftspeople', v: a?.craftspeople ? String(a.craftspeople) : '—' },
        { k: 'Ships to', v: a?.shipsTo || '—' },
      );
    }
    return list;
  }

  protected checks(u: AmyUser): { label: string; ok: boolean }[] {
    const common = [
      { label: 'Name of the studio or workshop', ok: this.displayName(u) !== u.name },
      { label: 'City given', ok: !!this.city(u) },
      { label: 'A description of their work', ok: this.about(u).length >= 40 },
      { label: 'A phone number', ok: !!u.phone },
    ];
    if (u.role === 'designer') {
      common.push(
        { label: 'At least one style chosen', ok: (u.designerProfile?.specialties?.length ?? 0) > 0 },
        { label: 'Portfolio has a project', ok: (u.designerProfile?.portfolio?.length ?? 0) > 0 },
      );
    }
    return common;
  }
}
