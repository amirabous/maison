import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthStore } from './auth.store';
import type { AmyUser, DocumentKind } from './user.model';

export const DOCUMENT_KINDS: { value: DocumentKind; label: string; hint: string }[] = [
  { value: 'id', label: 'Identity document', hint: 'ID card or passport' },
  { value: 'business', label: 'Business registration', hint: 'Registre de commerce, patente or tax number' },
  { value: 'work', label: 'Photos of your work', hint: 'Finished rooms or pieces' },
  { value: 'other', label: 'Something else', hint: 'Diploma, press, certificate…' },
];

export const documentKindLabel = (kind: DocumentKind) => DOCUMENT_KINDS.find((k) => k.value === kind)?.label ?? kind;

/** PDF or photos, up to 8 MB (the API checks this too). */
export const DOCUMENT_ACCEPT = 'application/pdf,image/jpeg,image/png,image/webp';
export const MAX_DOCUMENT_BYTES = 8 * 1024 * 1024;

/** The proof a designer or atelier sends with their application. */
@Injectable({ providedIn: 'root' })
export class VerificationApi {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthStore);
  private readonly api = environment.apiUrl;

  async upload(file: File, kind: DocumentKind): Promise<AmyUser> {
    const form = new FormData();
    form.append('kind', kind);
    form.append('file', file);
    return this.keep(this.http.post<AmyUser>(`${this.api}/users/me/verification/documents`, form));
  }

  remove(documentId: string): Promise<AmyUser> {
    return this.keep(this.http.delete<AmyUser>(`${this.api}/users/me/verification/documents/${documentId}`));
  }

  /** "Send for review": tells the admins the application is ready (again). */
  submit(message?: string): Promise<AmyUser> {
    return this.keep(this.http.post<AmyUser>(`${this.api}/users/me/verification/submit`, message ? { message } : {}));
  }

  /**
   * Opens a document in a new tab. Documents are private, so we download them with the login token
   * and show the downloaded copy (a normal link would not carry the token).
   */
  async open(fileId: string): Promise<void> {
    const tab = window.open('', '_blank'); // open now, while the click still counts (pop-up blockers)
    const blob = await firstValueFrom(this.http.get(`${this.api}/files/${fileId}`, { responseType: 'blob' }));
    const url = URL.createObjectURL(blob);
    if (tab) tab.location.href = url;
    else window.location.href = url;
    setTimeout(() => URL.revokeObjectURL(url), 60_000);
  }

  private async keep(call: ReturnType<HttpClient['get']> | ReturnType<HttpClient['post']>): Promise<AmyUser> {
    const user = (await firstValueFrom(call)) as AmyUser;
    this.auth.setUser(user);
    return user;
  }
}
