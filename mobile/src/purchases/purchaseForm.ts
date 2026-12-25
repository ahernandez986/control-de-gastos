import type { Category, CreditAccount, CreditAccountList, CreditCard, NewTransaction, Transaction } from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import type { Option } from '../ui/Choice';
import { parseAmount } from '../ui/money';

export const MAX_MERCHANT = 60;

/** Up to 9,999,999.99. */
const AMOUNT_DIGITS = 7;

/** In some countries the keyboard only offers a comma, so "12,5" is 12.50. */
const readAmount = (text: string) =>
  parseAmount(text.replace(/^(\s*\$?\s*\d+),(\d{1,2}\s*)$/, '$1.$2'), AMOUNT_DIGITS);

/** The shortest card number. */
const CARD_NUMBER_DIGITS = 13;

/** What the person writes or chooses. Null while they keep the usual one. */
export interface PurchaseForm {
  amount: string;
  merchant: string;
  /** The value of one of the `paymentOptions`. */
  payment: string | null;
  date: string | null;
  category: Category | 'NONE';
}

export type PurchaseErrors = Partial<Record<'amount' | 'merchant', string>>;

export const EMPTY_PURCHASE: PurchaseForm = { amount: '', merchant: '', payment: null, date: null, category: 'NONE' };

export const MERCHANT_NOT_ALLOWED = 'Escribe el comercio sin números de tarjeta.';

const valueOf = (accountId: string, cardId?: string) => (cardId ? `${accountId}/${cardId}` : accountId);

/**
 * What a purchase can be made with: each card, and also the account alone in Banorte, which does not say
 * the card. The inactive ones go last, for purchases made before they were replaced.
 */
export function paymentOptions(accounts: CreditAccount[]): Option<string>[] {
  const open = accounts.filter(({ archived }) => !archived);
  const ofCard = (account: CreditAccount, card: CreditCard): Option<string> => {
    const inactive = card.active ? '' : ' (desactivada)';
    return {
      value: valueOf(account.id, card.id),
      label: `${account.alias} · ${cardName(card)}${inactive}`,
      spoken: `${account.alias}, ${spokenCard(card)}${inactive && ', desactivada'}`,
    };
  };
  const cards = (active: boolean) => (account: CreditAccount) =>
    account.cards.filter((card) => card.active === active).map((card) => ofCard(account, card));
  return [
    ...open.flatMap((account) => [
      ...(account.bank === 'BANORTE' ? [{ value: account.id, label: account.alias }] : []),
      ...cards(true)(account),
    ]),
    ...open.flatMap(cards(false)),
  ];
}

/** The last one used, or the first one of its account, or the first one of all. */
export function usualPayment({ accounts, lastUsed }: CreditAccountList): string | null {
  const active = paymentOptions(
    accounts.map((account) => ({ ...account, cards: account.cards.filter((card) => card.active) })),
  );
  const last = lastUsed && valueOf(lastUsed.accountId, lastUsed.cardId);
  return (
    active.find(({ value }) => value === last) ??
    active.find(({ value }) => lastUsed && accountOf(value) === lastUsed.accountId) ??
    active[0]
  )?.value ?? null;
}

export interface PurchaseChoices {
  payments: Option<string>[];
  /** Null until the person chooses one. */
  payment: string | null;
  today: string;
  /** The first day that the account accepts. */
  first: string;
  date: string;
  /** False if the account started after that date. */
  valid: boolean;
}

/** What the form offers, and what is chosen in it. `usual` is the card of someone who chose none. */
export function purchaseChoices(
  { accounts, today }: CreditAccountList,
  form: PurchaseForm,
  usual: string | null,
): PurchaseChoices {
  const payments = paymentOptions(accounts);
  // The chosen one may be gone after loading the accounts again. Then the person chooses, not the app.
  const payment =
    form.payment === null ? usual : (payments.find(({ value }) => value === form.payment)?.value ?? null);
  const account = accounts.find(({ id }) => payment !== null && id === accountOf(payment));
  const first = account?.startsOn ?? today;
  const date = form.date ?? today;
  // Another account may have started later.
  return { payments, payment, today, first, date, valid: !account || (date >= first && date <= today) };
}

/** A purchase that already exists, to edit it. */
export const formOf = ({ accountId, cardId, amount, merchant, date, category }: Transaction): PurchaseForm => ({
  amount,
  merchant,
  payment: valueOf(accountId, cardId),
  date,
  category: category ?? 'NONE',
});

export const accountOf = (payment: string): string => payment.split('/')[0]!;

export function validate({ amount, merchant }: PurchaseForm): PurchaseErrors {
  const errors: PurchaseErrors = {};
  if (!readAmount(amount)) {
    errors.amount = 'Escribe un monto de 0.01 a 9,999,999.99.';
  }
  if (!merchant.trim()) {
    errors.merchant = 'Escribe dónde compraste.';
  } else if (merchant.replace(/\D/g, '').length >= CARD_NUMBER_DIGITS) {
    // The server repeats this check with every kind of digit.
    errors.merchant = MERCHANT_NOT_ALLOWED;
  }
  return errors;
}

/** Only for a form without errors, with its card and its date. */
export const toRequest = (form: PurchaseForm, payment: string, date: string, requestId: string): NewTransaction => ({
  requestId,
  ...valuesOf(form, payment, date),
});

/** Every value of a purchase, which is what an edit sends. */
export function valuesOf(form: PurchaseForm, payment: string, date: string): Omit<NewTransaction, 'requestId'> {
  const [accountId, cardId] = payment.split('/');
  return {
    accountId: accountId!,
    ...(cardId && { cardId }),
    amount: readAmount(form.amount)!,
    merchant: form.merchant.trim(),
    date,
    ...(form.category !== 'NONE' && { category: form.category }),
  };
}
