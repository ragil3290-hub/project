const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const path = require('node:path');
const { createRequire } = require('node:module');
const rulesUnit = require('@firebase/rules-unit-testing');
const { initializeTestEnvironment, assertSucceeds, assertFails } = rulesUnit;
const rulesRequire = createRequire(require.resolve('@firebase/rules-unit-testing'));
const {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  serverTimestamp
} = rulesRequire('firebase/firestore');

const PROJECT_ID = 'gen-lang-client-0658129728';
const RULES_PATH = path.join(__dirname, 'firestore.rules');

let testEnv;

function validReceipt(ownerId, overrides = {}) {
  return {
    ownerId,
    invoiceNumber: 'INV-20261221-001',
    date: '2026-12-21',
    customerName: 'Budi Santoso',
    customerPhone: '081234567890',
    device: {
      deviceType: 'Laptop Asus',
      serialNumber: 'SN12345',
      complaint: 'Tidak mau menyala',
      accessories: 'Charger'
    },
    items: [
      { id: 'item-1', name: 'Cek & Servis Mainboard', category: 'SERVIS', qty: 1, unitPrice: 150000 }
    ],
    amountPaid: 150000,
    paymentMethod: 'TUNAI',
    paymentStatus: 'LUNAS',
    notes: 'Garansi 1 minggu',
    clientUpdatedAt: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validExpense(ownerId, overrides = {}) {
  return {
    ownerId,
    date: '2026-12-21',
    title: 'Beli pasta thermal',
    category: 'SPAREPART',
    amount: 45000,
    notes: 'Stok bengkel',
    clientCreatedAt: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validStore(ownerId, overrides = {}) {
  return {
    ownerId,
    name: 'Huda Instink Comp',
    tagline: 'Servis Laptop, Komputer & Printer',
    address: 'Dsn. Jati RT.001 RW.002 Ngampel Ngusikan Jombang',
    whatsapp: '081359296780',
    bankName: 'BCA',
    bankAccountNumber: '1234567890',
    bankAccountHolder: 'Huda Instink Comp',
    warrantyNote: 'Garansi sesuai nota.',
    githubRepo: 'ragil3290-hub/project',
    clientUpdatedAt: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(RULES_PATH, 'utf8')
    }
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

describe('Nota Servis Firestore Security Rules', () => {
  it('denies all unauthenticated reads and writes', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(anonDb, 'users/alice/receipts/r1')));
    await assertFails(getDocs(collection(anonDb, 'users/alice/receipts')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/receipts/r1'), validReceipt('alice')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/expenses/e1'), validExpense('alice')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/settings/store'), validStore('alice')));
  });

  it('denies cross-user access (bob cannot read/write alice data)', async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'users/alice/receipts/r1'), validReceipt('alice'));
      await setDoc(doc(db, 'users/alice/expenses/e1'), validExpense('alice'));
      await setDoc(doc(db, 'users/alice/settings/store'), validStore('alice'));
    });

    const bobDb = testEnv.authenticatedContext('bob').firestore();
    await assertFails(getDoc(doc(bobDb, 'users/alice/receipts/r1')));
    await assertFails(getDocs(collection(bobDb, 'users/alice/receipts')));
    await assertFails(updateDoc(doc(bobDb, 'users/alice/receipts/r1'), { customerName: 'Hacked' }));
    await assertFails(deleteDoc(doc(bobDb, 'users/alice/receipts/r1')));
    await assertFails(getDoc(doc(bobDb, 'users/alice/expenses/e1')));
    await assertFails(getDoc(doc(bobDb, 'users/alice/settings/store')));
  });

  it('allows owner CRUD on receipts and enforces schema & immutability', async () => {
    const aliceDb = testEnv.authenticatedContext('alice').firestore();
    const ref = doc(aliceDb, 'users/alice/receipts/rcp_001');

    await assertSucceeds(setDoc(ref, validReceipt('alice')));
    await assertSucceeds(getDoc(ref));
    await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/receipts')));

    // Valid update (preserving ownerId & createdAt)
    await assertSucceeds(updateDoc(ref, {
      customerName: 'Budi Updated',
      paymentStatus: 'DP',
      clientUpdatedAt: Date.now() + 1000,
      updatedAt: serverTimestamp()
    }));

    // Invalid update: tampering ownerId
    await assertFails(updateDoc(ref, {
      ownerId: 'bob',
      updatedAt: serverTimestamp()
    }));

    // Invalid update: tampering createdAt
    await assertFails(updateDoc(ref, {
      createdAt: new Date(0),
      updatedAt: serverTimestamp()
    }));

    // Invalid create: extra unknown field
    await assertFails(setDoc(
      doc(aliceDb, 'users/alice/receipts/rcp_bad_extra'),
      validReceipt('alice', { injected: true })
    ));

    // Invalid create: bad paymentMethod enum
    await assertFails(setDoc(
      doc(aliceDb, 'users/alice/receipts/rcp_bad_enum'),
      validReceipt('alice', { paymentMethod: 'CRYPTO' })
    ));

    // Invalid create: negative amountPaid
    await assertFails(setDoc(
      doc(aliceDb, 'users/alice/receipts/rcp_bad_amt'),
      validReceipt('alice', { amountPaid: -5 })
    ));

    await assertSucceeds(deleteDoc(ref));
  });

  it('allows owner CRUD on expenses and rejects invalid amount/category', async () => {
    const aliceDb = testEnv.authenticatedContext('alice').firestore();
    const ref = doc(aliceDb, 'users/alice/expenses/exp_001');

    await assertSucceeds(setDoc(ref, validExpense('alice')));
    await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/expenses')));
    await assertSucceeds(updateDoc(ref, {
      title: 'Pasta thermal MX-4',
      amount: 60000,
      updatedAt: serverTimestamp()
    }));

    await assertFails(setDoc(
      doc(aliceDb, 'users/alice/expenses/exp_zero'),
      validExpense('alice', { amount: 0 })
    ));
    await assertFails(setDoc(
      doc(aliceDb, 'users/alice/expenses/exp_bad_cat'),
      validExpense('alice', { category: 'LIBURAN' })
    ));

    await assertSucceeds(deleteDoc(ref));
  });

  it('allows owner store setting only at settings/store', async () => {
    const aliceDb = testEnv.authenticatedContext('alice').firestore();
    const ref = doc(aliceDb, 'users/alice/settings/store');

    await assertSucceeds(setDoc(ref, validStore('alice')));
    await assertSucceeds(getDoc(ref));
    await assertSucceeds(updateDoc(ref, {
      name: 'Toko Baru',
      clientUpdatedAt: Date.now() + 500,
      updatedAt: serverTimestamp()
    }));

    await assertFails(setDoc(doc(aliceDb, 'users/alice/settings/other'), validStore('alice')));
  });

  it('denies arbitrary root paths', async () => {
    const aliceDb = testEnv.authenticatedContext('alice').firestore();
    await assertFails(getDoc(doc(aliceDb, 'public/anything')));
    await assertFails(setDoc(doc(aliceDb, 'admin/config'), { flag: true }));
  });
});
