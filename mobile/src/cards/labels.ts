import type { Bank, CardType } from '../api/generated';

export const BANKS: Record<Bank, string> = { BANAMEX: 'Banamex', BANORTE: 'Banorte' };

export const CARD_TYPES: Record<CardType, string> = {
  PHYSICAL: 'Física',
  VIRTUAL: 'Virtual',
  ADDITIONAL: 'Adicional',
};

export interface CardName {
  type: CardType;
  ending: string;
}

/** "Física •• 111". The dots stay in the same line as the number. */
export const cardName = ({ type, ending }: CardName): string => `${CARD_TYPES[type]} ••\u00A0${ending}`;

/** The same for VoiceOver. */
export const spokenCard = ({ type, ending }: CardName): string => `${CARD_TYPES[type]}, ${spokenEnding(ending)}`;

/** For a choice between all of them. */
export const options = <T extends string>(labels: Record<T, string>) =>
  (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }));

/** VoiceOver reads each digit instead of a quantity. */
export const spokenEnding = (ending: string): string => `terminación ${ending.split('').join(' ')}`;
