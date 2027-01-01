import type { CreditAccount, PendingNotification, PendingNotificationList } from '../api/generated';
import type { PurchaseForm } from '../purchases/purchaseForm';
import { EMPTY_PURCHASE } from '../purchases/purchaseForm';
import { dayOf } from '../ui/dates';
import { pesos } from '../ui/money';

type Reason = PendingNotification['reason'];

/** Banorte sends the ending of the account, not of a card. */
const UNKNOWN_ENDING =
  'Si es de débito, descártala. Si es de crédito, revisa en Tarjetas la terminación de tu cuenta y después complétala.';
const OLD_CANCELLATION =
  'Su fecha no es de los últimos 7 días. Si la compra ya suma en tu gasto, complétala como devolución. Si no, descártala.';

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
  MISSING_TIME: {
    label: 'Falta la hora',
    explanation: 'El mensaje llegó sin la hora. Revisa que la compra no esté ya en Movimientos.',
  },
  PURCHASE_NOT_FOUND: {
    label: 'Cancelación sin compra',
    explanation:
      'No encontramos la compra. Si está por revisar o no la registraste, descarta la cancelación. Si ya suma en tu gasto, complétala como devolución.',
  },
  SEVERAL_PURCHASES: {
    label: 'Varias compras iguales',
    explanation: 'No sabemos cuál canceló tu banco. Complétala como devolución.',
  },
  PURCHASE_WITH_REFUNDS: {
    label: 'Compra con devoluciones',
    explanation: 'Esa compra ya tiene devoluciones. Si falta dinero por devolver, complétala. Si no, descártala.',
  },
};

/** The message is only there for 30 days. */
const WITHOUT_TEXT = 'El mensaje ya se borró. Escribe los datos si los recuerdas, o descártala.';

/** Whether the bank says that it cancelled a purchase, which is not spending. */
export const isCancellation = ({ type }: PendingNotification): boolean => type === 'REFUND';

export function explanationOf(notification: PendingNotification): string {
  const { source, reason, text, merchant, amount } = notification;
  if (!text && !merchant && !amount) {
    return WITHOUT_TEXT;
  }
  if (reason === 'UNKNOWN_CARD' && source === 'BANORTE_APP') {
    return UNKNOWN_ENDING;
  }
  return reason === 'DATE_OUT_OF_RANGE' && isCancellation(notification) ? OLD_CANCELLATION : REASONS[reason].explanation;
}

/** "3 compras por revisar: $450.00 y 1 sin monto". */
export function pendingSummary({ count, withoutAmount, knownAmount, notifications }: PendingNotificationList): string {
  const mixed = notifications.some(isCancellation);
  const noun = mixed ? (count === 1 ? 'notificación' : 'notificaciones') : count === 1 ? 'compra' : 'compras';
  const title = `${count} ${noun} por revisar`;
  if (knownAmount === '0.00') {
    return title;
  }
  return `${title}: ${pesos(knownAmount)}${mixed ? ' en compras' : ''}${withoutAmount > 0 ? ` y ${withoutAmount}\u00A0sin\u00A0monto` : ''}`;
}

/** The card in use with that ending, or the account in Banorte. Null if there is none or several: the person chooses. */
function paymentOf({ source, ending }: PendingNotification, accounts: CreditAccount[]): string | null {
  const open = accounts.filter(({ archived }) => !archived);
  const found =
    source === 'BANORTE_APP'
      ? open.filter(({ bank, notificationEnding }) => bank === 'BANORTE' && notificationEnding === ending).map(({ id }) => id)
      : open
          .filter(({ bank }) => bank === 'BANAMEX')
          .flatMap(({ id, cards }) => cards.filter((card) => card.active && card.ending === ending).map((card) => `${id}/${card.id}`));
  return found.length === 1 ? found[0]! : null;
}

/** What the form has when it opens. */
export function formOfPending(notification: PendingNotification, accounts: CreditAccount[]): PurchaseForm {
  const { amount = '', merchant = '', operatedAt, receivedAt } = notification;
  const arrival = dayOf(new Date(receivedAt));
  const operation = operatedAt ? dayOf(new Date(operatedAt)) : arrival;
  return {
    ...EMPTY_PURCHASE,
    amount,
    merchant,
    payment: paymentOf(notification, accounts),
    // Nobody is notified of what has not happened, so a later day is a mistake of the bank.
    date: operation > arrival ? arrival : operation,
  };
}
