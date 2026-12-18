import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { initializeApp } from 'firebase/app';
import {
  EmailAuthProvider,
  GoogleAuthProvider,
  browserLocalPersistence,
  browserSessionPersistence,
  confirmPasswordReset,
  createUserWithEmailAndPassword,
  deleteUser,
  getAuth,
  onAuthStateChanged,
  reauthenticateWithCredential,
  reauthenticateWithPopup,
  sendPasswordResetEmail,
  setPersistence,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
  updatePassword,
  updateProfile,
  verifyPasswordResetCode,
  type User as FirebaseUser,
} from 'firebase/auth';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { AmyUser, RegisterRequest } from './user.model';

/**
 * Where the visitor is in the login journey:
 *  - loading            we don't know yet (Firebase is starting)
 *  - signed-out         nobody is logged in
 *  - needs-registration logged in with Firebase, but no Amy account yet → choose a role
 *  - ready              logged in AND has an Amy account (profile is loaded)
 *  - error              logged in with Firebase, but the API refused or is offline
 */
export type AuthState = 'loading' | 'signed-out' | 'needs-registration' | 'ready' | 'error';

const firebaseApp = initializeApp(environment.firebase);
const firebaseAuth = getAuth(firebaseApp);

/**
 * The login "store": the one place that knows who is logged in.
 * Two layers, like in the backend:
 *   Firebase  → WHO you are (email, Google)
 *   Amy API   → WHAT you are (role, approval status)
 */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly http = inject(HttpClient);

  private readonly _state = signal<AuthState>('loading');
  private readonly _firebaseUser = signal<FirebaseUser | null>(null);
  private readonly _user = signal<AmyUser | null>(null);
  private readonly _problem = signal<string | null>(null);
  /** While signing up we create the Amy account ourselves, so the automatic check must wait. */
  private signingUp = false;

  readonly state = this._state.asReadonly();
  readonly firebaseUser = this._firebaseUser.asReadonly();
  readonly user = this._user.asReadonly();
  /** Why we are in the "error" state (API offline, account suspended…). */
  readonly problem = this._problem.asReadonly();
  readonly isLoggedIn = computed(() => this._state() === 'ready');
  /** Signed in with a client account (bag, orders, Studio, favorites, consultations are theirs). */
  readonly isClient = computed(() => this._state() === 'ready' && this._user()?.role === 'client');
  /**
   * Whether to show shopping buttons (bag, favorites, book…): to clients, and to visitors
   * (who are asked to sign in). Designers, ateliers and admins do not shop.
   */
  readonly canShop = computed(() => this._state() !== 'ready' || this._user()?.role === 'client');
  /** true when the person logs in with email + password (not Google), so they have a password to change. */
  readonly hasPassword = computed(
    () => this._firebaseUser()?.providerData.some((p) => p.providerId === 'password') ?? false,
  );

  /** Resolves once we know the first answer (logged in or not). Guards wait for it. */
  readonly ready: Promise<void>;

  constructor() {
    let markReady!: () => void;
    this.ready = new Promise((resolve) => (markReady = resolve));

    // Firebase remembers the login between visits; this fires on start and on every login/logout.
    onAuthStateChanged(firebaseAuth, async (fbUser) => {
      this._firebaseUser.set(fbUser);
      if (!fbUser) {
        this._user.set(null);
        this._state.set('signed-out');
      } else if (!this.signingUp) {
        await this.loadProfile();
      }
      markReady();
    });
  }

  /** The Firebase "ID card" sent to our API in the Authorization header. */
  async getIdToken(): Promise<string | null> {
    return firebaseAuth.currentUser ? firebaseAuth.currentUser.getIdToken() : null;
  }

  // ── Sign in ───────────────────────────────────────────────────────────────

  /** "Keep me signed in" ticked → remembered after closing the browser; otherwise only for this tab. */
  async signInWithEmail(email: string, password: string, keepSignedIn = true): Promise<void> {
    await setPersistence(firebaseAuth, keepSignedIn ? browserLocalPersistence : browserSessionPersistence);
    await signInWithEmailAndPassword(firebaseAuth, email, password);
    await this.waitUntilSettled();
  }

  async signInWithGoogle(): Promise<void> {
    await signInWithPopup(firebaseAuth, new GoogleAuthProvider());
    await this.waitUntilSettled();
  }

  sendPasswordReset(email: string): Promise<void> {
    return sendPasswordResetEmail(firebaseAuth, email);
  }

  /** Step 2 of "forgotten password": the email link carries a one-time code (oobCode). Returns the account email. */
  checkResetCode(code: string): Promise<string> {
    return verifyPasswordResetCode(firebaseAuth, code);
  }

  confirmNewPassword(code: string, newPassword: string): Promise<void> {
    return confirmPasswordReset(firebaseAuth, code, newPassword);
  }

  async signOut(): Promise<void> {
    await signOut(firebaseAuth);
  }

  // ── Sign up: Firebase login + Amy account in one go ──────────────────────

  async signUpWithEmail(email: string, password: string, request: RegisterRequest): Promise<AmyUser> {
    this.signingUp = true;
    try {
      const credential = await createUserWithEmailAndPassword(firebaseAuth, email, password);
      await updateProfile(credential.user, { displayName: request.name });
      return await this.register(request);
    } finally {
      this.signingUp = false;
    }
  }

  /** Google sign-up: if this Google account already has an Amy account, we just sign in. */
  async signUpWithGoogle(request: Omit<RegisterRequest, 'name'> & { name?: string }): Promise<AmyUser> {
    this.signingUp = true;
    try {
      const { user } = await signInWithPopup(firebaseAuth, new GoogleAuthProvider());
      this._firebaseUser.set(user);
      await this.loadProfile();
      if (this._state() === 'ready') return this._user()!;
      return await this.register({ ...request, name: request.name || user.displayName || 'Amy member' });
    } finally {
      this.signingUp = false;
    }
  }

  // ── Amy account (our API) ─────────────────────────────────────────────────

  /** Creates the Amy account with a role (POST /users/register). */
  async register(request: RegisterRequest): Promise<AmyUser> {
    const user = await firstValueFrom(this.http.post<AmyUser>(`${environment.apiUrl}/users/register`, request));
    this._user.set(user);
    this._state.set('ready');
    return user;
  }

  /** Asks the API "who am I?" and updates the state. */
  async loadProfile(): Promise<void> {
    this._problem.set(null);
    try {
      const user = await firstValueFrom(this.http.get<AmyUser>(`${environment.apiUrl}/users/me`));
      this._user.set(user);
      this._state.set('ready');
    } catch (error) {
      this._user.set(null);
      const apiError = (error as HttpErrorResponse).error?.error;
      if (apiError?.code === 'NOT_REGISTERED') {
        // Firebase knows you, Amy doesn't yet → choose a role.
        this._state.set('needs-registration');
      } else {
        // API offline, account suspended… → show why.
        this._problem.set(apiError?.message ?? 'The Amy server is not reachable. Is the API running?');
        this._state.set('error');
      }
    }
  }

  /** Replaces the user after another call returned a fresh copy (e.g. a document was added). */
  setUser(user: AmyUser): void {
    this._user.set(user);
  }

  /** Saves name / phone, or a designer's / atelier's public profile (PATCH /users/me). */
  async updateMe(changes: {
    name?: string;
    phone?: string;
    /** The profile photo or logo; null removes it. */
    avatarUrl?: string | null;
    designerProfile?: Partial<Omit<NonNullable<AmyUser['designerProfile']>, 'ratingAvg' | 'ratingCount' | 'portfolio'>>;
    atelierProfile?: Partial<Omit<NonNullable<AmyUser['atelierProfile']>, 'ratingAvg' | 'ratingCount'>>;
  }): Promise<AmyUser> {
    const user = await firstValueFrom(this.http.patch<AmyUser>(`${environment.apiUrl}/users/me`, changes));
    this._user.set(user);
    return user;
  }

  /** Firebase asks for the current password again before changing it (security). */
  async changePassword(currentPassword: string, newPassword: string): Promise<void> {
    const fbUser = firebaseAuth.currentUser;
    if (!fbUser?.email) throw new Error('Not signed in');
    await reauthenticateWithCredential(fbUser, EmailAuthProvider.credential(fbUser.email, currentPassword));
    await updatePassword(fbUser, newPassword);
  }

  /**
   * "Delete my account": confirm who you are (password, or Google's window), erase the Amy account
   * (DELETE /users/me — it refuses while an order or consultation is still open), then delete the
   * Firebase login so the email is free to use again.
   */
  async deleteAccount(currentPassword?: string): Promise<void> {
    const fbUser = firebaseAuth.currentUser;
    if (!fbUser) throw new Error('Not signed in');
    if (this.hasPassword()) {
      await reauthenticateWithCredential(fbUser, EmailAuthProvider.credential(fbUser.email ?? '', currentPassword ?? ''));
    } else {
      await reauthenticateWithPopup(fbUser, new GoogleAuthProvider());
    }
    await firstValueFrom(this.http.delete(`${environment.apiUrl}/users/me`));
    try {
      await deleteUser(fbUser);
    } catch {
      // The Amy account is already gone; at worst the login stays and leads to "choose your role".
      await signOut(firebaseAuth);
    }
  }

  /** After a login, wait until onAuthStateChanged has loaded the profile. */
  private async waitUntilSettled(): Promise<void> {
    for (let i = 0; i < 50 && (this._state() === 'loading' || this._state() === 'signed-out'); i++) {
      await new Promise((r) => setTimeout(r, 100));
    }
  }
}
