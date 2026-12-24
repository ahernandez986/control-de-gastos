import type { Bank, CardType, CreditAccount, CreditAccountChanges, CreditCard, NewCreditAccount } from '../api/generated';
import { pesos } from './labels';

export const MAX_ACCOUNTS = 10;
export const MAX_CARDS = 20;
/** For an action that does not send what was written. */
export const UNSAVED = 'Los cambios que no guardaste se perderán.';

export const MAX_ALIAS = 30;

export interface CardForm {
  /** Only to tell the rows apart. */
  key: number;
  ending: string;
  type: CardType;
}

/** What the person writes, as text. */
export interface AccountForm {
  bank: Bank;
  alias: string;
  cutoffDay: string;
  paymentDays: string;
  limit: string;
  notificationEnding: string;
  cards: CardForm[];
}

/** The problem of each field. The ones of the cards are `card-` and their key. */
export type FormErrors = Partial<Record<string, string>>;

export const ALIAS_NOT_ALLOWED = 'Usa un nombre sin número de tarjeta ni vigencia.';

export const ENDING_DIGITS: Record<Bank, number> = { BANAMEX: 3, BANORTE: 4 };

export const newCard = (key: number): CardForm => ({ key, ending: '', type: 'PHYSICAL' });

export const EMPTY_FORM: AccountForm = {
  bank: 'BANAMEX',
  alias: '',
  cutoffDay: '',
  paymentDays: '20',
  limit: '',
  notificationEnding: '',
  cards: [newCard(0)],
};

/** Banamex needs a card, and Banorte does not. What was already written stays. */
export function withBank(form: AccountForm, bank: Bank): AccountForm {
  const written = form.cards.filter(({ ending }) => ending);
  return { ...form, bank, cards: bank === 'BANAMEX' && written.length === 0 ? [newCard(0)] : written };
}

/** "$15,000" becomes "15000.00". Null if it is not an amount greater than zero. */
export function parseLimit(text: string): string | null {
  const match = /^\$?\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?$/.exec(text.trim());
  const pesos = match?.[1]?.replace(/,/g, '').replace(/^0+(?=\d)/, '');
  if (!pesos || pesos.length > 10) {
    return null;
  }
  const amount = `${pesos}.${(match?.[2] ?? '').padEnd(2, '0')}`;
  return /[1-9]/.test(amount) ? amount : null;
}

/** The server repeats this check with every kind of digit. */
export function aliasIsAllowed(alias: string): boolean {
  const digits = alias.replace(/\D/g, '');
  const expiry =
    /(^|\D)((0?[1-9]|1[0-2])\s*[/.\-–—_|]+\s*(20)?\d{2}|(0[1-9]|1[0-2])\s+(20)?\d{2}|\d{2}(\s*[/.\-–—_|]+\s*|\s+)(0[1-9]|1[0-2]))(?!\d)/;
  return digits.length <= 4 && !expiry.test(alias);
}

const between = (text: string, min: number, max: number) =>
  /^\d{1,2}$/.test(text) && Number(text) >= min && Number(text) <= max;

export function validate(form: AccountForm): FormErrors {
  const errors: FormErrors = {};
  const digits = ENDING_DIGITS[form.bank];
  const isEnding = (text: string) => text.length === digits && /^\d+$/.test(text);
  if (!form.alias.trim()) {
    errors.alias = 'Escribe un nombre para reconocer la cuenta.';
  } else if (!aliasIsAllowed(form.alias)) {
    errors.alias = ALIAS_NOT_ALLOWED;
  }
  if (form.bank === 'BANORTE' && !isEnding(form.notificationEnding)) {
    errors.notificationEnding = 'Escribe los 4 dígitos que aparecen en la notificación.';
  }
  if (!between(form.cutoffDay, 1, 31)) {
    errors.cutoffDay = 'Escribe un día del 1 al 31.';
  }
  if (!between(form.paymentDays, 1, 60)) {
    errors.paymentDays = 'Escribe de 1 a 60 días.';
  }
  if (form.limit.trim() && !parseLimit(form.limit)) {
    errors.limit = 'Escribe un monto mayor a cero, como 15,000.00, o déjalo vacío.';
  }
  form.cards.forEach(({ key, ending }, index) => {
    if (!isEnding(ending)) {
      errors[`card-${key}`] = `Escribe los últimos ${digits} dígitos.`;
    } else if (form.cards.findIndex((other) => other.ending === ending) !== index) {
      errors[`card-${key}`] = 'Ya escribiste esta terminación.';
    }
  });
  return errors;
}

/** After a change: what was fixed goes away, and nothing new is marked until the person goes on. */
export function remainingErrors(errors: FormErrors, before: AccountForm, after: AccountForm): FormErrors {
  const current = validate(after);
  // The server can reject a name that this check accepts.
  if (after.alias === before.alias) {
    current.alias = errors.alias;
  }
  return Object.fromEntries(Object.entries(current).filter(([field, problem]) => problem && errors[field]));
}

/** Only for a form without errors. */
export function toRequest(form: AccountForm, requestId: string, startsOn: string): NewCreditAccount {
  const limit = parseLimit(form.limit);
  return {
    requestId,
    bank: form.bank,
    alias: form.alias.trim(),
    ...(form.bank === 'BANORTE' && { notificationEnding: form.notificationEnding }),
    cutoffDay: Number(form.cutoffDay),
    paymentDays: Number(form.paymentDays),
    ...(limit && { spendingLimit: limit }),
    startsOn,
    cards: form.cards.map(({ ending, type }) => ({ ending, type })),
  };
}

/** The current values of an account, without its cards, which have their own screen. */
export const formOf = (account: CreditAccount): AccountForm => ({
  bank: account.bank,
  alias: account.alias,
  cutoffDay: String(account.cutoffDay),
  paymentDays: String(account.paymentDays),
  limit: account.spendingLimit ? pesos(account.spendingLimit) : '',
  notificationEnding: account.notificationEnding ?? '',
  cards: [],
});

/** Only for a form without errors. */
export function toChanges(form: AccountForm, version: number): CreditAccountChanges {
  const { alias, notificationEnding, cutoffDay, paymentDays, spendingLimit } = toRequest(form, '', '');
  return {
    version,
    alias,
    ...(notificationEnding && { notificationEnding }),
    cutoffDay,
    paymentDays,
    ...(spendingLimit && { spendingLimit }),
  };
}

/** Whether the account already has those values, such as after a change whose answer was lost. */
export const hasValues = (account: CreditAccount, changes: CreditAccountChanges): boolean =>
  account.alias === changes.alias &&
  account.notificationEnding === changes.notificationEnding &&
  account.cutoffDay === changes.cutoffDay &&
  account.paymentDays === changes.paymentDays &&
  account.spendingLimit === changes.spendingLimit;

/** What the person writes about one card. */
export interface CardDetails {
  ending: string;
  type: CardType;
  alias: string;
}

export const EMPTY_CARD: CardDetails = { ending: '', type: 'PHYSICAL', alias: '' };

export const detailsOf = ({ ending, type, alias = '' }: CreditCard): CardDetails => ({ ending, type, alias });

/** @param editing the card that keeps its place, or undefined for a new one */
export function validateCard(details: CardDetails, account: CreditAccount, editing?: string): FormErrors {
  const errors: FormErrors = {};
  const digits = ENDING_DIGITS[account.bank];
  const same = account.cards.find(({ id, ending }) => ending === details.ending && id !== editing);
  if (details.ending.length !== digits || !/^\d+$/.test(details.ending)) {
    errors.ending = `Escribe los últimos ${digits} dígitos.`;
  } else if (same) {
    errors.ending = same.active
      ? 'Esta cuenta ya tiene una tarjeta con esa terminación.'
      : 'Esa tarjeta ya está en la cuenta, desactivada. Regresa y actívala.';
  }
  if (!aliasIsAllowed(details.alias)) {
    errors.alias = ALIAS_NOT_ALLOWED;
  }
  return errors;
}

/** Only for details without errors. */
export const toCard = ({ ending, type, alias }: CardDetails) => ({
  ending,
  type,
  ...(alias.trim() && { alias: alias.trim() }),
});

export const isSameCard = (card: CreditCard, details: CardDetails): boolean =>
  card.ending === details.ending && card.type === details.type && (card.alias ?? '') === details.alias.trim();

/** Banamex needs one to recognize its notifications. */
export const isLastActive = (account: CreditAccount, card: CreditCard): boolean =>
  account.bank === 'BANAMEX' && card.active && account.cards.filter(({ active }) => active).length === 1;
