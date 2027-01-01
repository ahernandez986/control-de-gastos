import type { CreditAccount, PendingNotification, PendingNotificationList } from '../api/generated';
import type { PurchaseForm } from '../purchases/purchaseForm';
import { EMPTY_PURCHASE } from '../purchases/purchaseForm';
import { dayOf } from '../ui/dates';
import { pesos } from '../ui/money';

type Reason = PendingNotification['reason'];

/** What each reason is called, and what the person can do. */
export const REASONS: Record<Reason, { label: string; explanation: string }> = {
  UNKNOWN_CARD: {
    label: 'Tarjeta no registrada',
    explanation: 'Si es de débito, descártala. Si es de crédito, agrégala en Tarjetas y después complétala.',
  },
  SEVERAL_CARDS: {
    label: 'Varias tarjetas posibles',
    explanation: 'Más de una tarjeta tiene esta terminación. Elige cuál usaste.',
  },
  UNKNOWN_TEXT: {
    label: 'No se reconoció el texto',
    explanation: 'Revisa el mensaje y escribe los datos.',
  },
  NOT_READ: {
    label: 'No se pudo leer',
    explanation: 'Revisa el mensaje y escribe los datos.',
  },
  POSSIBLE_WITHDRAWAL: {
    label: 'Posible retiro de efectivo',
    explanation: 'Si fue una compra, complétala. Si fue un retiro, descártalo.',
  },
  ACCOUNT_ARCHIVED: {
    label: 'Cuenta archivada',
    explanation: 'Restaura la cuenta en Tarjetas para completarla.',
  },
  DATE_OUT_OF_RANGE: {
    label: 'Fecha fuera de tu cuenta',
    explanation: 'Es anterior al inicio de tu cuenta o posterior a hoy. Corrige la fecha o descártala.',
  },
  INVALID_DATA: {
    label: 'Datos por corregir',
    explanation: 'Revisa el comercio y el monto.',
  },
  DAILY_LIMIT_REACHED: {
    label: 'Máximo diario alcanzado',
    explanation: 'Ese día llegaste a 200 movimientos. Ya puedes completarla desde el día siguiente.',
  },
};

/** The message is only there for 30 days. */
const WITHOUT_TEXT = 'El mensaje ya se borró. Escribe los datos si los recuerdas, o descártala.';

export const explanationOf = ({ reason, text, merchant, amount }: PendingNotification): string =>
  !text && !merchant && !amount ? WITHOUT_TEXT : REASONS[reason].explanation;

/** "3 compras por revisar: $450.00 y 1 sin monto". */
export function pendingSummary({ count, withoutAmount, knownAmount }: PendingNotificationList): string {
  const title = count === 1 ? '1 compra por revisar' : `${count} compras por revisar`;
  if (withoutAmount === count) {
    return title;
  }
  return `${title}: ${pesos(knownAmount)}${withoutAmount > 0 ? ` y ${withoutAmount}\u00A0sin\u00A0monto` : ''}`;
}

/** The card in use with that ending, or null if there is none or several: the person chooses. */
function paymentOf(ending: string | undefined, accounts: CreditAccount[]): string | null {
  const found = accounts
    .filter(({ bank, archived }) => bank === 'BANAMEX' && !archived)
    .flatMap(({ id, cards }) => cards.filter((card) => card.active && card.ending === ending).map((card) => `${id}/${card.id}`));
  return found.length === 1 ? found[0]! : null;
}

/** What the form has when it opens. */
export function formOfPending(
  { amount = '', merchant = '', ending, operatedAt, receivedAt }: PendingNotification,
  accounts: CreditAccount[],
): PurchaseForm {
  const arrival = dayOf(new Date(receivedAt));
  const operation = operatedAt ? dayOf(new Date(operatedAt)) : arrival;
  return {
    ...EMPTY_PURCHASE,
    amount,
    merchant,
    payment: paymentOf(ending, accounts),
    // Nobody is notified of what has not happened, so a later day is a mistake of the bank.
    date: operation > arrival ? arrival : operation,
  };
}
