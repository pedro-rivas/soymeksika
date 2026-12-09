import { cert, getApps, initializeApp, type App } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";

/** Firestore database used by the game (Enterprise edition, northamerica-south1). */
export const DATABASE_ID = "soymeksika";

/**
 * Server-only Firebase Admin app.
 *
 * On Vercel, set FIREBASE_SERVICE_ACCOUNT to the service-account key JSON (raw or base64) as a
 * secret environment variable. Locally it falls back to the emulators (FIRESTORE_EMULATOR_HOST /
 * FIREBASE_AUTH_EMULATOR_HOST) or to Application Default Credentials.
 */
export function adminApp(): App {
  const existing = getApps()[0];
  if (existing) return existing;

  const raw = process.env.FIREBASE_SERVICE_ACCOUNT?.trim();
  if (raw) {
    const json = raw.startsWith("{") ? raw : Buffer.from(raw, "base64").toString("utf8");
    const account = JSON.parse(json) as { project_id: string; client_email: string; private_key: string };
    return initializeApp({
      credential: cert({ projectId: account.project_id, clientEmail: account.client_email, privateKey: account.private_key }),
      projectId: account.project_id,
    });
  }
  return initializeApp({ projectId: process.env.FIREBASE_PROJECT_ID ?? process.env.GCLOUD_PROJECT ?? "soy-meksika" });
}

export const adminDb = () => getFirestore(adminApp(), DATABASE_ID);
export const adminAuth = () => getAuth(adminApp());
