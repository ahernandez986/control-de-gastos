import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { router } from 'expo-router';
import { AccessibilityInfo, Alert, Dimensions, StyleSheet } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { formOfPending, explanationOf, pendingSummary } from './pending/pending';
import { accounts, accountsAfter, banamex, banorte, rejected } from './testing/accounts';
import { ROUTES, chooseInAlert, noContent, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const [physical, virtual] = banamex.cards;
const unknownCard = {
  id: '0d7ad0b0-0000-4000-8000-000000000001',
  source: 'BANAMEX_APP',
  type: 'PURCHASE',
  reason: 'UNKNOWN_CARD',
  ending: '999',
  merchant: 'TIENDA AZUL',
  amount: '150.00',
  operatedAt: '2026-12-22T17:10:20Z',
  receivedAt: '2026-12-22T17:10:30Z',
} as const;
const unknownText = {
  id: '0d7ad0b0-0000-4000-8000-000000000002',
  source: 'BANAMEX_APP',
  type: 'PURCHASE',
  reason: 'UNKNOWN_TEXT',
  text: 'Cargo raro por $80.00 en TIENDA ROJA',
  // 23 December in Mexico City, and already 24 in UTC.
  receivedAt: '2026-12-24T05:30:00Z',
} as const;
const cancellation = {
  ...unknownCard,
  id: '0d7ad0b0-0000-4000-8000-000000000003',
  type: 'REFUND',
  reason: 'PURCHASE_NOT_FOUND',
  ending: '111',
} as const;
type Item = Parameters<typeof formOfPending>[0];
const waiting = (...notifications: object[]) => {
  const amounts = notifications.map((one) => ((one as Item).type === 'REFUND' ? 0 : Number((one as Item).amount ?? 0)));
  return json({
    count: notifications.length,
    withoutAmount: notifications.filter((one) => !(one as Item).amount).length,
    knownAmount: amounts.reduce((sum, amount) => sum + amount, 0).toFixed(2),
    notifications,
  });
};
const nothing = waiting();
const review = ({ id }: { id: string }) => `POST /api/v1/ingestions/${id}/review`;
const done = { [ROUTES.accounts]: [accounts(banamex, banorte)] };
const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);

describe('pending', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  describe('in Inicio', () => {
    it.each([
      [1, 0, '150.00', '1 compra por revisar: $150.00'],
      [2, 0, '1450.00', '2 compras por revisar: $1,450.00'],
      [3, 1, '450.00', '3 compras por revisar: $450.00 y 1\u00A0sin\u00A0monto'],
      [1, 1, '0.00', '1 compra por revisar'],
      [2, 2, '0.00', '2 compras por revisar'],
    ])('tells %i with %i without an amount', (count, withoutAmount, knownAmount, text) => {
      expect(pendingSummary({ count, withoutAmount, knownAmount, notifications: [] })).toBe(text);
    });

    it('does not call a cancellation a purchase, nor add it', () => {
      const summary = (count: number, withoutAmount: number, knownAmount: string) =>
        pendingSummary({ count, withoutAmount, knownAmount, notifications: [cancellation] });
      expect(summary(1, 0, '0.00')).toBe('1 notificación por revisar');
      expect(summary(3, 1, '450.00')).toBe('3 notificaciones por revisar: $450.00 en compras y 1\u00A0sin\u00A0monto');
    });

    it('shows them with any account and never in its spending', async () => {
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts({ ...banamex, spent: '35.00' }, banorte)],
        [ROUTES.pending]: [waiting(unknownCard, unknownText)],
      });
      await open();
      expect(await screen.findByText('2 compras por revisar: $150.00 y 1 sin monto')).toBeTruthy();
      expect(screen.getByText('$35.00')).toBeTruthy();
      await press('Cuenta: Clásica · Banamex');
      await act(async () => screen.getByRole('radio', { name: /Oro/ }).props.onClick());
      expect(screen.getByText('2 compras por revisar: $150.00 y 1 sin monto')).toBeTruthy();
      await press('Revisar lo pendiente');
      expect(await screen.findByText('No se suman a tu gasto hasta que las completes.')).toBeTruthy();
    });

    it('shows them without accounts too', async () => {
      fakeServer({ ...person, [ROUTES.pending]: [waiting(unknownCard)] });
      await open();
      expect(await screen.findByText('1 compra por revisar: $150.00')).toBeTruthy();
      expect(screen.getByText('Agrega tu tarjeta para empezar')).toBeTruthy();
    });

    it('tells only once that Inicio could not be updated', async () => {
      const { answer, to } = fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(unknownCard)] });
      await open();
      await screen.findByText('1 compra por revisar: $150.00');
      answer(ROUTES.pending, noAnswer);
      answer(ROUTES.accounts, noAnswer);
      await act(async () => router.navigate('/settings'));
      await act(async () => router.navigate('/'));
      await waitFor(() => expect(screen.getAllByRole('button', { name: /^Reintentar/ })).toHaveLength(1));
      const before = to(ROUTES.pending).length;
      await press('Reintentar');
      await waitFor(() => expect(to(ROUTES.pending)).toHaveLength(before + 1));
    });

    it('says nothing when nothing waits', async () => {
      const { to } = fakeServer({ ...person, ...done });
      await open();
      await screen.findByText('Gasto del corte');
      await waitFor(() => expect(to(ROUTES.pending)).toHaveLength(1));
      expect(screen.queryByText(/por revisar/)).toBeNull();
    });

    it('keeps the spending when they cannot be checked, and retries', async () => {
      const { answer } = fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts({ ...banamex, spent: '35.00' })],
        [ROUTES.pending]: [problem(500)],
      });
      await open();
      expect(await screen.findByText('No pudimos comprobar si tienes compras por revisar.')).toBeTruthy();
      expect(screen.getByText('$35.00')).toBeTruthy();
      answer(ROUTES.pending, waiting(unknownCard));
      const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
      announce.mockClear();
      await press('Reintentar las compras por revisar');
      expect(await screen.findByText('1 compra por revisar: $150.00')).toBeTruthy();
      expect(announce.mock.calls.map(([text]) => text)).toEqual([
        'Comprobando tus compras por revisar…',
        '1 compra por revisar: $150.00',
      ]);
      expect(screen.queryByText(/No pudimos/)).toBeNull();
    });

    it('keeps the last known ones when they cannot be updated', async () => {
      const { answer } = fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(unknownCard)] });
      await open();
      await screen.findByText('1 compra por revisar: $150.00');
      answer(ROUTES.pending, noAnswer);
      await act(async () => router.navigate('/settings'));
      await act(async () => router.navigate('/'));
      expect(await screen.findByText('No pudimos actualizar tus compras por revisar.')).toBeTruthy();
      expect(screen.getByText('1 compra por revisar: $150.00')).toBeTruthy();
    });
  });

  describe('the list', () => {
    it('shows the reason, what was recognized and the message only when it comes', async () => {
      jest.spyOn(Date, 'now').mockReturnValue(Date.parse('2026-12-24T05:40:00Z'));
      fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(unknownText, unknownCard)] });
      storeSession();
      await open('/pending');
      expect(await screen.findByRole('header', { name: 'Tarjeta no registrada' })).toBeTruthy();
      expect(screen.getByText('TIENDA AZUL')).toBeTruthy();
      expect(screen.getByText('$150.00')).toBeTruthy();
      expect(screen.getByLabelText('TIENDA AZUL, $150.00, Ayer 11:10, Banamex, terminación 9 9 9')).toBeTruthy();
      expect(screen.getByText(/Si es de débito, descártala/)).toBeTruthy();
      expect(screen.getByRole('header', { name: 'No se reconoció el texto' })).toBeTruthy();
      expect(screen.getByLabelText('Llegó: Hoy 23:30, Banamex')).toBeTruthy();
      expect(screen.getAllByText('Mensaje del banco')).toHaveLength(1);
      expect(screen.getByText('Cargo raro por $80.00 en TIENDA ROJA')).toBeTruthy();
    });

    it.each([
      [1, 'row'],
      [2, 'column'],
    ])('with letters of %s× puts the merchant and the amount in a %s', async (fontScale, direction) => {
      const window = Dimensions.get('window');
      await act(async () => Dimensions.set({ window: { ...window, fontScale } }));
      fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(unknownCard)] });
      await open('/pending');
      const amount = await screen.findByText('$150.00');
      expect(StyleSheet.flatten(amount.parent!.props.style).flexDirection).toBe(direction);
      await act(async () => Dimensions.set({ window }));
    });

    it('says that it is a cancellation, and of which bank', async () => {
      const fromBanorte = { ...unknownCard, source: 'BANORTE_APP', reason: 'MISSING_TIME', ending: '4444', operatedAt: undefined };
      fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(cancellation, fromBanorte)] });
      await open('/pending');

      expect(await screen.findByText('No cambian tu gasto hasta que las completes.')).toBeTruthy();
      expect(screen.getByText('Cancelación sin compra')).toBeTruthy();
      expect(screen.getByLabelText(/^TIENDA AZUL, \$150\.00, cancelación, .*Banamex, terminación 1 1 1$/)).toBeTruthy();
      expect(screen.getByText(/^Cancelación · .*Banamex/)).toBeTruthy();
      expect(screen.getByText('Falta la hora')).toBeTruthy();
      expect(screen.getByLabelText(/^TIENDA AZUL, \$150\.00, Llegó: .*Banorte, terminación 4 4 4 4$/)).toBeTruthy();
    });

    it('explains the ending of Banorte and an old cancellation with their own words', () => {
      const explanation = (changes: object) => explanationOf({ ...unknownCard, ...changes } as Item);
      expect(explanation({ source: 'BANORTE_APP' })).toMatch(/terminación de tu cuenta/);
      expect(explanation({})).toMatch(/agrégala en Tarjetas/);
      expect(explanation({ type: 'REFUND', reason: 'DATE_OUT_OF_RANGE' })).toMatch(/complétala como devolución/);
      expect(explanation({ reason: 'DATE_OUT_OF_RANGE' })).toMatch(/Corrige la fecha/);
    });

    it('explains one whose message was already deleted', async () => {
      const { text: _, ...old } = unknownText;
      fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(old)] });
      await open('/pending');
      expect(await screen.findByText(/El mensaje ya se borró/)).toBeTruthy();
      expect(screen.queryByText('Mensaje del banco')).toBeNull();
      expect(screen.getByRole('button', { name: /^Completar/ })).toBeTruthy();
    });

    it('says how many there are when not all of them fit', async () => {
      fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [json({ count: 120, withoutAmount: 0, knownAmount: '18000.00', notifications: [unknownCard] })],
      });
      await open('/pending');
      expect(await screen.findByText('Aquí están las 1 más recientes de 120.')).toBeTruthy();
    });

    it('keeps the list while it retries, and tells the result', async () => {
      const { answer } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(unknownCard, unknownText)],
        [review(unknownCard)]: [noContent],
      });
      await open('/pending');
      await press(/^Completar: TIENDA AZUL/);
      await screen.findByText('Completar compra');
      answer(ROUTES.pending, noAnswer);
      await press('Regresar');
      expect(await screen.findByText(/^No pudimos actualizar la lista/)).toBeTruthy();
      const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
      announce.mockClear();
      const late = delayed();
      answer(ROUTES.pending, late.answer);
      await press('Reintentar');
      expect(screen.getByRole('button', { name: 'Actualizando…' })).toBeDisabled();
      expect(screen.getByText('TIENDA AZUL')).toBeTruthy();
      await act(async () => late.send(nothing));
      expect(await screen.findByText('No tienes compras por revisar')).toBeTruthy();
      expect(announce.mock.calls.map(([text]) => text)).toEqual(['Actualizando…', 'Lista actualizada.']);
    });

    it('has an empty state', async () => {
      fakeServer({ ...person, ...done });
      await open('/pending');
      expect(await screen.findByText('No tienes compras por revisar')).toBeTruthy();
    });

    it.each([
      ['Sin conexión con el servidor', noAnswer],
      ['Servidor no disponible', problem(500)],
    ])('shows "%s" and retries', async (title, failure) => {
      const { answer } = fakeServer({ ...person, ...done, [ROUTES.pending]: [nothing, failure] });
      await open('/pending');
      expect(await screen.findByText(title)).toBeTruthy();
      answer(ROUTES.pending, waiting(unknownCard));
      await press('Reintentar');
      expect(await screen.findByText('TIENDA AZUL')).toBeTruthy();
    });
  });

  describe('discarding', () => {
    const discard = () => press(/^Descartar: TIENDA AZUL/);

    it('asks first, and then it no longer waits', async () => {
      const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
      const { to, answer } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(unknownCard, unknownText)],
        [review(unknownCard)]: [noContent],
      });
      await open('/pending');
      await discard();
      expect(jest.mocked(Alert.alert).mock.calls[0]!.slice(0, 2)).toEqual([
        '¿Descartar esta notificación?',
        'No se registrará ni se sumará a tu gasto. No se puede deshacer.',
      ]);
      await chooseInAlert('Cancelar');
      expect(to(review(unknownCard))).toHaveLength(0);

      answer(ROUTES.pending, waiting(unknownText));
      await chooseInAlert('Descartar');

      expect(await screen.findByText('La notificación se descartó.')).toBeTruthy();
      expect(announce).toHaveBeenCalledWith('La notificación se descartó.', { queue: true });
      expect(screen.queryByText('TIENDA AZUL')).toBeNull();
      expect(screen.getByText('No se reconoció el texto')).toBeTruthy();
      expect(to(review(unknownCard)).map(({ body }) => body)).toEqual([{ action: 'DISCARD' }]);
    });

    it.each([
      ['it was resolved on another phone', rejected(409, '/problems/notification-already-reviewed'), /ya se había completado/, true],
      ['it is too old', rejected(404), /ya se había completado/, true],
      ['there is no answer', noAnswer, /no sabemos si se descartó/, false],
      ['the server fails', problem(500), /no pudo descartarla/, false],
    ])('tells when %s', async (_, failure, text, gone) => {
      const { answer } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(unknownCard)],
        [review(unknownCard)]: [failure],
      });
      await open('/pending');
      await discard();
      if (gone) {
        answer(ROUTES.pending, nothing);
      }
      await chooseInAlert('Descartar');
      expect(await screen.findByText(text)).toBeTruthy();
      expect(screen.queryByText('TIENDA AZUL') === null).toBe(gone);
    });

    it('does one at a time', async () => {
      const answer = delayed();
      const { to } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(unknownCard, unknownText)],
        [review(unknownCard)]: [answer.answer],
      });
      await open('/pending');
      await discard();
      await chooseInAlert('Descartar');
      await chooseInAlert('Descartar');
      expect(screen.getByRole('button', { name: /^Descartando: TIENDA AZUL/ })).toBeDisabled();
      expect(screen.getByRole('button', { name: /^Completar: No se reconoció/ })).toBeDisabled();
      await act(async () => answer.send(noContent));
      expect(to(review(unknownCard))).toHaveLength(1);
    });
  });

  describe('completing', () => {
    const start = async (routes: Parameters<typeof fakeServer>[0] = {}) => {
      const server = fakeServer({
        ...person,
        [ROUTES.accounts]: [accountsAfter({ accountId: banamex.id, cardId: physical!.id }, banamex, banorte)],
        [ROUTES.pending]: [waiting(unknownCard)],
        [review(unknownCard)]: [noContent],
        ...routes,
      });
      await open('/pending');
      await press(/^Completar: TIENDA AZUL/);
      await screen.findByText('Completar compra');
      return server;
    };
    const chooseCard = async () => {
      await press(/^Tarjeta: /);
      await fireEvent.press(await screen.findByRole('radio', { name: 'Tarjeta: Clásica, Virtual, terminación 2 2 2' }));
    };

    it('opens the form with what is known, and returns to the list', async () => {
      const { to, answer } = await start();
      expect(screen.getByLabelText('Monto en pesos').props.value).toBe('150.00');
      expect(screen.getByLabelText('Comercio').props.value).toBe('TIENDA AZUL');
      expect(screen.getByLabelText('Banamex, terminación 9 9 9')).toBeTruthy();
      // The day of the purchase is chosen before the card.
      expect(screen.getByRole('radio', { name: 'Fecha: Ayer' })).toBeChecked();
      // Not the last one used: the notification is of a card that the app does not know.
      expect(screen.getByRole('button', { name: 'Tarjeta: Elige una tarjeta' })).toBeTruthy();
      expect(screen.getByRole('button', { name: 'Guardar compra' })).toBeDisabled();
      await chooseCard();
      await write('Comercio', 'Tienda Azul');
      answer(ROUTES.pending, nothing);
      await press('Guardar compra');

      expect(await screen.findByText('Tu compra se guardó.')).toBeTruthy();
      expect(screen.getByText('No tienes compras por revisar')).toBeTruthy();
      expect(to(review(unknownCard)).map(({ body }) => body)).toEqual([
        {
          action: 'COMPLETE',
          transaction: {
            type: 'PURCHASE',
            accountId: banamex.id,
            cardId: virtual!.id,
            amount: '150.00',
            merchant: 'Tienda Azul',
            date: '2026-12-22',
          },
        },
      ]);
      // Back to Inicio, and not to the form.
      await press('Regresar');
      expect(await screen.findByText('Gasto del corte')).toBeTruthy();
    });

    it('tells the last thing that happened, even if the list cannot be updated', async () => {
      const { answer } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(unknownCard, unknownText)],
        [review(unknownCard)]: [noContent],
        [review(unknownText)]: [problem(500)],
      });
      await open('/pending');
      await press(/^Descartar: No se reconoció/);
      await chooseInAlert('Descartar');
      await screen.findByText(/no pudo descartarla/);
      await press(/^Completar: TIENDA AZUL/);
      await screen.findByText('Completar compra');
      await chooseCard();
      answer(ROUTES.pending, noAnswer);
      await press('Guardar compra');
      expect(await screen.findByText(/^Tu compra se guardó\. No pudimos actualizar la lista/)).toBeTruthy();
      expect(screen.queryByText(/no pudo descartarla/)).toBeNull();
    });

    it('opens a cancellation as a refund of its card', async () => {
      const { to } = fakeServer({
        ...person,
        ...done,
        [ROUTES.pending]: [waiting(cancellation)],
        [review(cancellation)]: [noContent],
      });
      await open('/pending');
      await press(/^Completar: TIENDA AZUL/);
      expect(await screen.findByText('Completar devolución')).toBeTruthy();
      await press('Guardar devolución');

      expect(await screen.findByText('Tu devolución se guardó.')).toBeTruthy();
      expect(to(review(cancellation))[0]!.body).toMatchObject({
        transaction: { type: 'REFUND', cardId: physical!.id, amount: '150.00', date: '2026-12-22' },
      });
    });

    it('can record a refund of an earlier period', async () => {
      const closed = { ...banamex, startsOn: '2026-11-01', currentPeriod: { ...banamex.currentPeriod, start: '2026-12-23' } };
      const { to } = await start({ [ROUTES.accounts]: [accounts(closed)] });
      await fireEvent.press(screen.getByRole('radio', { name: 'Tipo de movimiento: Devolución' }));
      expect(screen.getByText('Completar devolución')).toBeTruthy();
      await chooseCard();
      await press('Guardar devolución');
      expect(await screen.findByText(/Tu devolución se guardó en un corte anterior/)).toBeTruthy();
      expect(to(review(unknownCard))[0]!.body).toMatchObject({ transaction: { type: 'REFUND' } });
    });

    it('shows the message while the person writes', async () => {
      fakeServer({ ...person, ...done, [ROUTES.pending]: [waiting(unknownText)] });
      await open('/pending');
      await press(/^Completar: No se reconoció el texto/);
      await screen.findByText('Completar compra');
      expect(screen.getByText('Cargo raro por $80.00 en TIENDA ROJA')).toBeTruthy();
      expect(screen.getByText('Fecha de la compra: 23 dic 2026')).toBeTruthy();
    });

    it('sends the same again after an attempt without an answer', async () => {
      const { to } = await start({ [review(unknownCard)]: [noAnswer, noContent] });
      await chooseCard();
      await press('Guardar compra');
      expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
      await press('Guardar compra');
      expect(await screen.findByText('Tu compra se guardó.')).toBeTruthy();
      const [first, second] = to(review(unknownCard));
      expect(second!.body).toEqual(first!.body);
    });

    it('leaves without a warning after an attempt without an answer: the list tells what happened', async () => {
      const { answer } = await start({ [review(unknownCard)]: [noAnswer] });
      await chooseCard();
      await press('Guardar compra');
      await screen.findByText(/no sabemos si se guardó/);
      answer(ROUTES.pending, nothing);
      await press('Regresar');
      expect(await screen.findByText('No tienes compras por revisar')).toBeTruthy();
      expect(Alert.alert).not.toHaveBeenCalled();
    });

    it('tells when another phone was first', async () => {
      await start({ [review(unknownCard)]: [rejected(409, '/problems/notification-already-reviewed')] });
      await chooseCard();
      await press('Guardar compra');
      expect(await screen.findByText(/Lo que escribiste ahora no se guardó/)).toBeTruthy();
      await press('Regresar');
      expect(await screen.findByText('Por revisar')).toBeTruthy();
    });

    it.each([
      [404, undefined, /la notificación ya no está por revisar/],
      [409, '/problems/account-archived', /Esa cuenta está archivada/],
      [409, '/problems/transaction-date-out-of-range', /Esa fecha no se puede usar/],
      [409, '/problems/daily-limit-reached', /200 movimientos hoy/],
    ])('keeps what the person wrote after %i %s', async (status, type, text) => {
      await start({ [review(unknownCard)]: [rejected(status, type)] });
      await chooseCard();
      await write('Comercio', 'Otra tienda');
      await press('Guardar compra');
      expect(await screen.findByText(text)).toBeTruthy();
      expect(screen.getByLabelText('Comercio').props.value).toBe('Otra tienda');
    });

    it('does not open one that no longer waits', async () => {
      fakeServer({ ...person, ...done });
      await open();
      await screen.findByText('Gasto del corte');
      await act(async () => router.push({ pathname: '/complete-pending', params: { id: unknownCard.id } }));
      expect(await screen.findByText('Esta notificación ya no está por revisar')).toBeTruthy();
    });

    it('asks for a card first when there is none', async () => {
      fakeServer({ ...person, [ROUTES.pending]: [waiting(unknownCard)] });
      await open('/pending');
      await press(/^Completar: TIENDA AZUL/);
      await press('Agregar mi tarjeta');
      expect(await screen.findByLabelText('Nombre de la cuenta')).toBeTruthy();
    });
  });

  describe('what the form starts with', () => {
    const known = banamex as unknown as Parameters<typeof formOfPending>[1][number];
    const other = { ...known, id: 'other' };
    const of = (changes: Partial<Item>) => ({ ...unknownCard, ...changes }) as Item;

    it('chooses the card only if it is the only one in use with that ending', () => {
      const payment = `${banamex.id}/${physical!.id}`;
      const inactive = { ...other, cards: other.cards.map((card) => ({ ...card, active: false })) };
      const withEnding = of({ ending: '111' });
      expect(formOfPending(withEnding, [known]).payment).toBe(payment);
      expect(formOfPending(withEnding, [known, { ...other, archived: true }]).payment).toBe(payment);
      expect(formOfPending(withEnding, [known, inactive]).payment).toBe(payment);
      expect(formOfPending(withEnding, [known, { ...other, bank: 'BANORTE' }]).payment).toBe(payment);
      expect(formOfPending(withEnding, [known, other]).payment).toBeNull();
      expect(formOfPending(of({ ending: undefined }), [known]).payment).toBeNull();
    });

    it('chooses the account of Banorte with that ending, without a card', () => {
      const account = banorte as unknown as typeof known;
      const withEnding = of({ source: 'BANORTE_APP', ending: '4444' });
      expect(formOfPending(withEnding, [known, account]).payment).toBe(banorte.id);
      expect(formOfPending(withEnding, [account, { ...account, id: 'other', archived: true }]).payment).toBe(banorte.id);
      expect(formOfPending(withEnding, [account, { ...account, id: 'other' }]).payment).toBeNull();
      expect(formOfPending({ ...withEnding, ending: '5555' }, [account]).payment).toBeNull();
      expect(formOfPending({ ...withEnding, source: 'BANAMEX_APP' }, [account]).payment).toBeNull();
    });

    it('uses the day of the bank, or the one of its arrival', () => {
      expect(formOfPending(of({ operatedAt: '2026-12-20T05:59:59Z' }), []).date).toBe('2026-12-19');
      expect(formOfPending(of({ operatedAt: undefined }), []).date).toBe('2026-12-22');
      expect(formOfPending(of({ operatedAt: '2027-06-01T12:00:00Z' }), []).date).toBe('2026-12-22');
    });
  });
});
