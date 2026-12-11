import { adminAuth, adminDb } from "../../../lib/firebase-admin";
import { deleteAccount } from "../../../lib/account/delete";
import { authenticate, errorResponse } from "../../../lib/rounds/http";

export const maxDuration = 60;

/**
 * DELETE (Authorization: Bearer <Firebase ID token>) → { deleted: true }
 * Deletes the signed-in player's account and data; see lib/account/delete.ts.
 */
export async function DELETE(request: Request) {
  const who = await authenticate(request);
  if (who instanceof Response) return who;
  try {
    await deleteAccount(adminDb(), adminAuth(), who.uid);
    return Response.json({ deleted: true });
  } catch (e) {
    return errorResponse(e, "account delete");
  }
}
