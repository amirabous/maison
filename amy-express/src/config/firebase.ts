import { initializeApp, getApps } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { env } from "./env.js";

// What we keep from a checked Firebase login token.
export interface FirebaseIdentity {
  uid: string;
  email?: string;
  name?: string;
  emailVerified: boolean;
}

export type TokenVerifier = (idToken: string) => Promise<FirebaseIdentity>;

// Checking a login token only needs the project ID: firebase-admin downloads
// Google's public keys and checks the signature. No secret key file is needed for this.
const firebaseVerifier: TokenVerifier = async (idToken) => {
  if (getApps().length === 0) {
    initializeApp({ projectId: env.firebaseProjectId });
  }
  const decoded = await getAuth().verifyIdToken(idToken);
  return {
    uid: decoded.uid,
    email: decoded.email,
    name: decoded.name as string | undefined,
    emailVerified: decoded.email_verified ?? false,
  };
};

let verifier: TokenVerifier = firebaseVerifier;

export function verifyIdToken(idToken: string): Promise<FirebaseIdentity> {
  return verifier(idToken);
}

// Tests swap in a fake verifier so they don't need real Google accounts.
export function setTokenVerifier(fake: TokenVerifier | null): void {
  verifier = fake ?? firebaseVerifier;
}
