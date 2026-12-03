'use strict';

const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { initializeApp } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');

initializeApp();
const auth = getAuth();
const db = getFirestore();

function requireRole(request, allowed) {
  if (!request.auth) {
    throw new HttpsError('unauthenticated', 'Sign in to NN first.');
  }
  const role = request.auth.token.nnRole || 'user';
  if (!allowed.includes(role)) {
    throw new HttpsError('permission-denied', 'Your NN role cannot perform this action.');
  }
  return role;
}

function cleanTelegramId(value) {
  const id = String(value || '').trim();
  if (!/^\d{1,20}$/.test(id)) {
    throw new HttpsError('invalid-argument', 'Telegram user ID must contain digits only.');
  }
  return id;
}

function cleanUid(value) {
  const uid = String(value || '').trim();
  if (!/^[A-Za-z0-9:_-]{1,128}$/.test(uid)) {
    throw new HttpsError('invalid-argument', 'Invalid Firebase UID.');
  }
  return uid;
}

async function writeAudit(actorUid, action, target, details = {}) {
  await db.collection('nnAuditLog').add({
    actorUid,
    action,
    target,
    details,
    createdAt: FieldValue.serverTimestamp()
  });
}

/**
 * Owner can promote/demote admins. Admins can only demote ordinary users.
 * No client can call this without server-issued Firebase custom claims.
 */
exports.setNnRole = onCall(async (request) => {
  const actorRole = requireRole(request, ['owner', 'admin']);
  const actorUid = request.auth.uid;
  const targetUid = cleanUid(request.data && request.data.uid);
  const desiredRole = String(request.data && request.data.role || '');

  if (!['admin', 'user'].includes(desiredRole)) {
    throw new HttpsError('invalid-argument', 'Allowed roles are admin or user.');
  }
  if (targetUid === actorUid) {
    throw new HttpsError('failed-precondition', 'You cannot change your own role.');
  }

  const target = await auth.getUser(targetUid);
  const existingClaims = target.customClaims || {};
  const currentRole = existingClaims.nnRole || 'user';

  if (currentRole === 'owner') {
    throw new HttpsError('permission-denied', 'The Owner role is protected.');
  }
  if (actorRole === 'admin' && (desiredRole !== 'user' || currentRole !== 'admin')) {
    throw new HttpsError('permission-denied', 'Admins may only remove another admin role.');
  }

  await auth.setCustomUserClaims(targetUid, {
    ...existingClaims,
    nnRole: desiredRole
  });
  await db.collection('nnUserDirectory').doc(targetUid).set({
    role: desiredRole,
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });
  await writeAudit(actorUid, 'set-role', targetUid, { from: currentRole, to: desiredRole });

  return { ok: true, uid: targetUid, role: desiredRole };
});

/**
 * Publishes a visual profile marker. Only Owner/Admin can write it.
 * The record is not a phone number and does not touch Telegram account data.
 */
exports.setNnPublicProfile = onCall(async (request) => {
  const actorRole = requireRole(request, ['owner', 'admin']);
  const actorUid = request.auth.uid;
  const telegramUserId = cleanTelegramId(request.data && request.data.telegramUserId);
  const virtualNumber = String(request.data && request.data.virtualNumber || '').trim();

  if (!/^\+888 [0-9]{6}$/.test(virtualNumber)) {
    throw new HttpsError('invalid-argument', 'NN visual numbers must use the format +888 000000.');
  }
  if (virtualNumber === '+888 666999' && actorRole !== 'owner') {
    throw new HttpsError('permission-denied', 'The Owner visual number can only be published by the Owner.');
  }

  const ref = db.collection('nnPublicProfiles').doc(telegramUserId);
  const existing = await ref.get();
  if (existing.exists && existing.get('virtualNumber') !== virtualNumber && actorRole !== 'owner') {
    throw new HttpsError('permission-denied', 'Only the Owner can replace an existing virtual number.');
  }

  await ref.set({
    telegramUserId,
    virtualNumber,
    role: virtualNumber === '+888 666999' ? 'owner' : 'user',
    label: virtualNumber === '+888 666999' ? 'NN OWNER' : 'NN ID',
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });

  await writeAudit(actorUid, 'publish-visual-profile', telegramUserId, { virtualNumber });
  return { ok: true, telegramUserId, virtualNumber };
});

/** Returns the caller's server-controlled NN role. */
exports.getMyNnRole = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError('unauthenticated', 'Sign in to NN first.');
  }
  const user = await auth.getUser(request.auth.uid);
  return {
    uid: user.uid,
    role: (user.customClaims && user.customClaims.nnRole) || 'user'
  };
});
