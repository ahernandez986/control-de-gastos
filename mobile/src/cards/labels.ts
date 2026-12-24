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

/** VoiceOver reads each digit instead of a quantity. */
export const spokenEnding = (ending: string): string => `terminación ${ending.split('').join(' ')}`;
