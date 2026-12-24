import type { Bank, CardType } from '../api/generated';

export const BANKS: Record<Bank, string> = { BANAMEX: 'Banamex', BANORTE: 'Banorte' };

export const CARD_TYPES: Record<CardType, string> = {
  PHYSICAL: 'Física',
  VIRTUAL: 'Virtual',
  ADDITIONAL: 'Adicional',
};

/** For a choice between all of them. */
export const options = <T extends string>(labels: Record<T, string>) =>
  (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }));

/** "$15,000.00". The amount is text from the API, and never becomes a number. */
export const pesos = (amount: string): string => `$${amount.replace(/\B(?=(\d{3})+\.)/g, ',')}`;

/** VoiceOver reads each digit instead of a quantity. */
export const spokenEnding = (ending: string): string => `terminación ${ending.split('').join(' ')}`;
