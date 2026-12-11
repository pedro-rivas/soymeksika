import { cert, getApps, initializeApp, type App } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";

/** Firestore database used by the game (Enterprise edition, northamerica-south1). */
export const DATABASE_ID = "soymeksika";

/** Running on Vercel (production or preview): real credentials only, never the emulators. */
const deployed = !!process.env.VERCEL;

/**
 * Server-only Firebase Admin app.
 *
 * On Vercel, set FIREBASE_SERVICE_ACCOUNT to the service-account key JSON (raw or base64) as a
 * secret environment variable; it is required there. Locally it falls back to the emulators
 * (FIRESTORE_EMULATOR_HOST / FIREBASE_AUTH_EMULATOR_HOST) or to Application Default Credentials.
 */
export function adminApp(): App {
  const existing = getApps()[0];
  if (existing) return existing;

  if (deployed && (process.env.FIREBASE_AUTH_EMULATOR_HOST || process.env.FIRESTORE_EMULATOR_HOST)) {
    // With the Auth emulator variable set, the Admin SDK would accept unsigned ID tokens.
    throw new Error("Emulator variables must not be set on a deployed server.");
  }

  const raw = process.env.FIREBASE_SERVICE_ACCOUNT?.trim();
  if (raw) {
    const account = parseServiceAccount(raw);
    return initializeApp({
      credential: cert({ projectId: account.project_id, clientEmail: account.client_email, privateKey: account.private_key }),
      projectId: account.project_id,
    });
  }
  if (deployed) throw new Error("FIREBASE_SERVICE_ACCOUNT is not set.");
  return initializeApp({ projectId: process.env.FIREBASE_PROJECT_ID ?? process.env.GCLOUD_PROJECT ?? "soy-meksika" });
}

type ServiceAccount = { project_id: string; client_email: string; private_key: string };

/** Never lets a parse error (which can quote the input, i.e. the private key) reach the logs. */
function parseServiceAccount(raw: string): ServiceAccount {
  try {
    const json = raw.startsWith("{") ? raw : Buffer.from(raw, "base64").toString("utf8");
    const account = JSON.parse(json) as Partial<ServiceAccount>;
    if (account.project_id && account.client_email && account.private_key) return account as ServiceAccount;
  } catch {
    // fall through to the generic error
  }
  throw new Error("FIREBASE_SERVICE_ACCOUNT is not a valid service-account key (JSON or base64 JSON).");
}

export const adminDb = () => getFirestore(adminApp(), DATABASE_ID);
export const adminAuth = () => getAuth(adminApp());
