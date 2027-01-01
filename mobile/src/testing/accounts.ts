import { json } from './fakeServer';

export const period = {
  number: 1,
  start: '2026-12-11',
  cutoff: '2027-01-08',
  paymentDue: '2027-02-02',
  confirmed: false,
  partial: false,
  calendarKnown: true,
};
export const banamex = {
  id: '0b7ad0b0-0000-4000-8000-000000000001',
  version: 1,
  archived: false,
  hasTransactions: false,
  spent: '0.00',
  bank: 'BANAMEX',
  alias: 'Clásica',
  cutoffDay: 10,
  paymentDays: 20,
  spendingLimit: '15000.00',
  startsOn: '2026-12-11',
  cards: [
    { id: '0b7ad0b0-0000-4000-8000-000000000011', ending: '111', type: 'PHYSICAL', active: true, hasTransactions: false },
    { id: '0b7ad0b0-0000-4000-8000-000000000012', ending: '222', type: 'VIRTUAL', alias: 'En línea', active: true, hasTransactions: false },
  ],
  currentPeriod: period,
};
export const banorte = {
  ...banamex,
  id: '0b7ad0b0-0000-4000-8000-000000000002',
  bank: 'BANORTE',
  alias: 'Oro',
  spendingLimit: undefined,
  notificationEnding: '4444',
  cards: [],
  currentPeriod: { ...period, start: '2026-12-23', partial: true, calendarKnown: false },
};
export const preview = {
  today: '2026-12-23',
  earliestStart: '2026-12-11',
  cutoff: '2027-01-08',
  paymentDue: '2027-02-02',
  calendarKnown: true,
};

/** The purchase of the tests, with a card of `banamex`. */
export const bought = {
  id: '0c7ad0b0-0000-4000-8000-000000000001',
  version: 1,
  type: 'PURCHASE',
  accountId: banamex.id,
  cardId: banamex.cards[0]!.id,
  amount: '142.50',
  merchant: 'Café Ejemplo',
  date: '2026-12-23',
  category: 'RESTAURANTS',
  status: 'CONFIRMED',
  periodNumber: 1,
  movedByHand: false,
};
export const openPeriod = { number: 1, start: '2026-12-11', cutoff: '2027-01-08', confirmed: false, open: true };

export const accounts = (...list: object[]) => json({ today: '2026-12-23', accounts: list });

/** The purchase that the last account used belongs to. */
export const accountsAfter = (lastUsed: { accountId: string; cardId?: string }, ...list: object[]) =>
  json({ today: '2026-12-23', lastUsed, accounts: list });

export const rejected = (status: number, type?: string) => json({ title: 'Error', status, type }, status);
