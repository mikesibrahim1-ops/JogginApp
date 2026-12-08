/**
 * Joggin Buddy Link — server-side push (task 7.3, design §12).
 *
 * Sends an FCM *data* message to the affected party when a `links/{linkId}` document
 * changes, so notifications arrive even when the recipient's app is killed (the in-app
 * BuddyNotifier only fires while the process is alive and observing).
 *
 * The Android client (FirebaseMessagingService) turns these data messages into local
 * notifications via BuddyNotifier, matching the in-app copy. Data-only messages are
 * used (no `notification` block) so the client fully controls presentation on all
 * app states.
 *
 * Data model (see .kiro/specs/buddy-link/design.md §4):
 *   links/{linkId}:  a (requester appId), b (recipient appId), state
 *                    ('pending'|'accepted'|'declined'|'removed'), reqCount
 *   users/{appId}:   displayName   (fcmToken moved to users/{appId}/private/self, §3.6)
 *
 * `a`/`b` semantics: for a classic request `a = requester`, `b = recipient`. For an
 * invite accepted via the Accept/Ignore dialog (recipient-driven, "Option a"), the
 * recipient creates the link already accepted with `a = recipient-who-accepted` and
 * `b = sender`; there is no pending phase for that flow.
 *
 * Event → recipient → type:
 *   created pending                → b   → "request"   (honours ≤2 alerts/24h via reqCount)
 *   pending → accepted             → a   → "accepted"
 *   created accepted (invite flow) → b   → "accepted"  (sender notified; a = recipient)
 *   accepted → removed             → other party → "unlinked"
 *   re-request (reqCount bumped)   → b   → "request"   (while reqCount ≤ 2)
 */

const functions = require("firebase-functions/v1");
const admin = require("firebase-admin");

admin.initializeApp();

const REGION = "us-central1";
const REQUEST_ALERT_MAX_PER_24H = 2;

/**
 * Fetch a user's FCM token + display name; returns {token, name} or null token.
 * fcmToken now lives in the owner-only users/{appId}/private/self subdoc (design §3.6);
 * displayName stays on the public user doc. The admin SDK bypasses rules, so it reads
 * both. Forward-compatibility only (Blaze-gated, currently undeployed).
 */
async function lookupUser(appId) {
  if (!appId) return { token: null, name: "" };
  const userSnap = await admin.firestore().collection("users").doc(appId).get();
  const userData = userSnap.exists ? userSnap.data() : null;
  const privSnap = await admin.firestore()
    .collection("users").doc(appId).collection("private").doc("self").get();
  const privData = privSnap.exists ? privSnap.data() : null;
  return {
    token: privData && privData.fcmToken ? privData.fcmToken : null,
    name: (userData && userData.displayName) || "",
  };
}

/** Send a data-only FCM message. No-op if the target has no token. */
async function sendData(token, type, actorName, linkId) {
  if (!token) {
    functions.logger.info(`No FCM token for target — skipping ${type}`);
    return;
  }
  const message = {
    token,
    data: {
      type, // "request" | "accepted" | "unlinked"
      actorName: actorName || "",
      // Lets the phone apply its per-request alert cap on the push path too.
      ...(linkId ? { linkId } : {}),
    },
    android: { priority: "high" },
  };
  try {
    await admin.messaging().send(message);
    functions.logger.info(`Sent ${type} push`);
  } catch (e) {
    // A stale/unregistered token is expected occasionally; log and move on.
    functions.logger.warn(`FCM send failed (${type}): ${e && e.message}`);
  }
}

exports.onBuddyLinkWrite = functions
  .region(REGION)
  .firestore.document("links/{linkId}")
  .onWrite(async (change) => {
    const before = change.before.exists ? change.before.data() : null;
    const after = change.after.exists ? change.after.data() : null;
    if (!after) return null; // deleted — nothing to notify

    const a = after.a; // requester
    const b = after.b; // recipient
    const beforeState = before ? before.state : null;
    const afterState = after.state;

    // 1) New pending request → notify recipient b.
    if (!before && afterState === "pending") {
      const { name } = await lookupUser(a);
      const { token } = await lookupUser(b);
      return sendData(token, "request", name, change.after.id);
    }

    // 2) Re-request: still pending, reqCount bumped, within the 24h alert cap.
    if (
      before &&
      afterState === "pending" &&
      beforeState === "pending" &&
      typeof after.reqCount === "number" &&
      typeof before.reqCount === "number" &&
      after.reqCount > before.reqCount &&
      after.reqCount <= REQUEST_ALERT_MAX_PER_24H
    ) {
      const { name } = await lookupUser(a);
      const { token } = await lookupUser(b);
      return sendData(token, "request", name, change.after.id);
    }

    // 3) Accepted → notify the requester a.
    if (beforeState === "pending" && afterState === "accepted") {
      const { name } = await lookupUser(b);
      const { token } = await lookupUser(a);
      return sendData(token, "accepted", name);
    }

    // 3b) Invite accepted via the dialog: the recipient (a) created the link already
    //     "accepted", so notify the SENDER (b) that pairing completed.
    if (!before && afterState === "accepted") {
      const { name } = await lookupUser(a);
      const { token } = await lookupUser(b);
      return sendData(token, "accepted", name);
    }

    // 4) Unlinked (was accepted, now removed) → notify the OTHER party.
    //    We can't know which side initiated from the doc alone, so notify both; the
    //    initiator's own client already reflects the change and this is a harmless
    //    "stopped sharing" note. Kept simple for v1.
    if (beforeState === "accepted" && afterState === "removed") {
      const aInfo = await lookupUser(a);
      const bInfo = await lookupUser(b);
      await sendData(aInfo.token, "unlinked", bInfo.name);
      await sendData(bInfo.token, "unlinked", aInfo.name);
      return null;
    }

    return null;
  });

/**
 * Live Cheer (S1): relay a cross-device push when a buddy sends a cheer.
 *
 * Triggered on a new cheers/{recipientId}/inbox/{cheerId} doc. Reads the sender's App
 * ID from `data.from`, looks up the sender's display name and the recipient's FCM
 * token, then sends the same data-only "cheer" message the client's existing
 * BuddyFirebaseMessagingService branch already handles. Reuses the REGION, lookupUser,
 * and sendData helpers above — no new infrastructure.
 *
 * DEPLOY-GATED: this function is dormant until the user deploys it
 * (`firebase deploy --only functions`). No client code depends on the deploy; until
 * then cheers still arrive IN-APP (foreground) via observeCheers — only the
 * background/killed push is inactive.
 */
exports.onCheerWrite = functions
  .region(REGION)
  .firestore.document("cheers/{recipientId}/inbox/{cheerId}")
  .onCreate(async (snap, ctx) => {
    const data = snap.data() || {};
    const { name } = await lookupUser(data.from);
    const { token } = await lookupUser(ctx.params.recipientId);
    return sendData(token, "cheer", name);
  });
