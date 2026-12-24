import type { Category, CreditAccount, CreditAccountList, CreditCard, NewTransaction } from '../api/generated';
import { CARD_TYPES, spokenEnding } from '../cards/labels';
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
    const name = `${account.alias} · ${CARD_TYPES[card.type]}`;
    const inactive = card.active ? '' : ' (desactivada)';
    return {
      value: valueOf(account.id, card.id),
      label: `${name} •• ${card.ending}${inactive}`,
      spoken: `${account.alias}, ${CARD_TYPES[card.type]}, ${spokenEnding(card.ending)}${inactive && ', desactivada'}`,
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
export function toRequest(form: PurchaseForm, payment: string, date: string, requestId: string): NewTransaction {
  const [accountId, cardId] = payment.split('/');
  return {
    requestId,
    accountId: accountId!,
    ...(cardId && { cardId }),
    amount: readAmount(form.amount)!,
    merchant: form.merchant.trim(),
    date,
    ...(form.category !== 'NONE' && { category: form.category }),
  };
}
