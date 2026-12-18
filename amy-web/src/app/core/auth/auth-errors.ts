import { HttpErrorResponse } from '@angular/common/http';
import { FirebaseError } from 'firebase/app';

// Firebase and our API speak in codes; people need sentences.
const FIREBASE_MESSAGES: Record<string, string> = {
  'auth/invalid-email': 'This email address does not look right.',
  'auth/invalid-credential': 'Wrong email or password.',
  'auth/wrong-password': 'Wrong email or password.',
  'auth/user-not-found': 'Wrong email or password.',
  'auth/email-already-in-use': 'An account already exists with this email. Try signing in.',
  'auth/weak-password': 'Choose a stronger password (at least 6 characters).',
  'auth/too-many-requests': 'Too many attempts. Please wait a moment and try again.',
  'auth/popup-closed-by-user': 'The Google window was closed before finishing.',
  'auth/network-request-failed': 'No internet connection.',
  'auth/requires-recent-login': 'For your security, please sign in again before changing this.',
  'auth/expired-action-code': 'This link has expired. Ask for a new one below.',
  'auth/invalid-action-code': 'This link was already used or is not valid. Ask for a new one below.',
  'auth/user-mismatch': 'Please choose the same Google account you are signed in with.',
  'auth/popup-blocked': 'Your browser blocked the Google window. Allow pop-ups for this site and try again.',
};

export function friendlyError(error: unknown): string {
  if (error instanceof FirebaseError) {
    return FIREBASE_MESSAGES[error.code] ?? 'Something went wrong. Please try again.';
  }
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0 || error.status >= 502) return 'The Amy server is not reachable. Is the API running?';
    return error.error?.error?.message ?? 'Something went wrong. Please try again.';
  }
  return 'Something went wrong. Please try again.';
}
