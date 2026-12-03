#!/usr/bin/env node
/**
 * One-time owner setup. Run locally with a Firebase service account that has
 * permission to manage Firebase Authentication and Cloud Firestore.
 *
 * Usage:
 *   GOOGLE_APPLICATION_CREDENTIALS=/path/service-account.json \
 *   node scripts/bootstrap-owner.mjs <firebase-uid> <telegram-user-id>
 *
 * Do not commit the service-account JSON file.
 */
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';

const [firebaseUid, telegramUserId] = process.argv.slice(2);
if (!firebaseUid || !telegramUserId || !/^\d{1,20}$/.test(telegramUserId)) {
  console.error('Usage: node scripts/bootstrap-owner.mjs <firebase-uid> <telegram-user-id>');
  process.exit(1);
}

initializeApp({ credential: applicationDefault() });
const auth = getAuth();
const db = getFirestore();
const owner = await auth.getUser(firebaseUid);

await auth.setCustomUserClaims(firebaseUid, {
  ...(owner.customClaims || {}),
  nnRole: 'owner'
});

await db.collection('nnUserDirectory').doc(firebaseUid).set({
  role: 'owner',
  updatedAt: FieldValue.serverTimestamp()
}, { merge: true });

await db.collection('nnPublicProfiles').doc(telegramUserId).set({
  telegramUserId,
  virtualNumber: '+888 666999',
  role: 'owner',
  label: 'NN OWNER',
  updatedAt: FieldValue.serverTimestamp()
}, { merge: true });

await db.collection('nnAuditLog').add({
  actorUid: 'bootstrap',
  action: 'bootstrap-owner',
  target: firebaseUid,
  details: { telegramUserId, virtualNumber: '+888 666999' },
  createdAt: FieldValue.serverTimestamp()
});

console.log('NN Owner configured.');
console.log('Firebase UID:', firebaseUid);
console.log('Telegram user ID:', telegramUserId);
console.log('NN visual number: +888 666999 (display-only; not a phone number).');
