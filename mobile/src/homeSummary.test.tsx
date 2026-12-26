import { act, screen } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { router } from 'expo-router';
import { AccessibilityInfo, StyleSheet } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, bought, openPeriod, period } from './testing/accounts';
import { ROUTES, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem, summaryOf } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const SUMMARY = summaryOf(banamex.id);
const second = { ...period, number: 2, start: '2026-12-11', cutoff: '2027-01-08' };
const first = { ...period, start: '2026-11-11', cutoff: '2026-12-10', paymentDue: '2026-12-30' };
const spent = { ...banamex, spent: '8450.20', currentPeriod: second };
const nothing = {
  today: '2026-12-23',
  daysToCutoff: 16,
  period: second,
  spent: '8450.20',
  byCard: [],
  topCategories: [],
  latest: [],
  nearCutoff: { count: 0, transactions: [] },
  pendingPayments: [],
};
const payment = { period: first, spent: '3200.00', daysToPayment: 7 };

const start = (summary: object, account: object = spent) =>
  fakeServer({ ...person, [ROUTES.accounts]: [accounts(account)], [SUMMARY]: [json({ ...nothing, ...summary })] });
/** Until the summary is there. */
const shown = () => screen.findByText('En 16 días · 8 ene 2027');

describe('summary of the home', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('shows the limit, the cards, the categories and the last transactions', async () => {
    const refund = { ...bought, id: '0c7ad0b0-0000-4000-8000-000000000002', type: 'REFUND', amount: '20.00', date: '2026-12-22' };
    start({
      limit: { amount: '15000.00', percent: 56, difference: '6549.80', state: 'UNDER' },
      byCard: [
        { cardId: banamex.cards[0]!.id, spent: '8500.20' },
        { cardId: banamex.cards[1]!.id, spent: '-50.00' },
      ],
      topCategories: [{ category: 'GROCERIES', spent: '5000.00', percent: 59 }, { spent: '3450.20', percent: 41 }],
      latest: [bought, refund],
    });
    await open();

    expect(await screen.findByLabelText('56% de tu límite de $15,000.00')).toBeTruthy();
    expect(screen.getByText('En 16 días · 8 ene 2027')).toBeTruthy();
    expect(screen.queryByText(/Cerca de tu límite|Tu corte estimado es/)).toBeNull();
    // VoiceOver may skip a sign.
    expect(screen.getByLabelText('Física, terminación 1 1 1, $8,500.20')).toBeTruthy();
    expect(screen.getByLabelText('Virtual, terminación 2 2 2, menos $50.00')).toBeTruthy();
    expect(screen.getByLabelText('Supermercado, $5,000.00')).toBeTruthy();
    expect(screen.getByLabelText('Sin categoría, $3,450.20')).toBeTruthy();
    expect(screen.getByText('Hoy · Física •• 111')).toBeTruthy();
    expect(screen.getByText('Ayer · Devolución · Física •• 111')).toBeTruthy();
    expect(screen.getByRole('button', { name: /devolución de \$20\.00, Ayer/ })).toBeTruthy();
    expect(screen.queryByText(/Actualizando|No pudimos/)).toBeNull();
  });

  it.each([
    [{ percent: 79, difference: '3000.01', state: 'UNDER' }, null],
    [{ percent: 80, difference: '3000.00', state: 'NEAR' }, 'Cerca de tu límite: te quedan $3,000.00.'],
    [{ percent: 100, difference: '0.00', state: 'REACHED' }, 'Llegaste a tu límite de $15,000.00.'],
    [{ percent: 100, difference: '1.50', state: 'EXCEEDED' }, 'Superaste tu límite por $1.50.'],
  ])('warns about the limit: %j', async (limit, text) => {
    start({ limit: { amount: '15000.00', ...limit } });
    await open();
    await shown();
    if (text) {
      expect(screen.getByText(text)).toBeTruthy();
    } else {
      expect(screen.queryByText(/tu límite (por|de \$)|Cerca/)).toBeNull();
    }
  });

  it('says nothing about a limit that the account does not have', async () => {
    start({});
    await open();
    await shown();
    expect(screen.queryByText(/límite de|de tu límite|Límite \$/)).toBeNull();
  });

  it.each([
    [4, 'En 4 días', null],
    [3, 'En 3 días', 'Tu corte estimado es en 3 días.'],
    [1, 'Mañana', 'Tu corte estimado es mañana.'],
    [0, 'Hoy', 'Tu corte estimado es hoy.'],
  ])('warns %i days before the cutoff', async (daysToCutoff, until, text) => {
    start({ daysToCutoff });
    await open();
    expect(await screen.findByText(`${until} · 8 ene 2027`)).toBeTruthy();
    if (text) {
      expect(screen.getByText(text)).toBeTruthy();
    } else {
      expect(screen.queryByText(/Tu corte estimado es/)).toBeNull();
    }
  });

  it('shows the previous payment, and hides its reminder until the app closes', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    start({ pendingPayments: [{ ...payment, daysToPayment: 3 }] });
    await open();

    expect(await screen.findByText('Pago del corte anterior')).toBeTruthy();
    expect(screen.getByText('$3,200.00 registrados')).toBeTruthy();
    expect(screen.getByText('Fecha límite estimada: 30 dic 2026')).toBeTruthy();
    expect(screen.getByText('Tu pago vence en 3 días. Si ya pagaste, ignora este aviso.')).toBeTruthy();

    await press('Ocultar el aviso de pago del corte anterior');
    expect(screen.queryByText(/Tu pago vence/)).toBeNull();
    expect(announce).toHaveBeenCalledWith('Aviso de pago oculto.', { queue: true });
    await act(async () => router.navigate('/settings'));
    await act(async () => router.navigate('/'));
    await shown();
    expect(screen.getByText('$3,200.00 registrados')).toBeTruthy();
    expect(screen.queryByText(/Tu pago vence/)).toBeNull();
  });

  it.each([
    ['is far', { ...payment, daysToPayment: 4 }, '$3,200.00 registrados'],
    ['has nothing recorded', { ...payment, spent: '0.00', daysToPayment: 0 }, '$0.00 registrados'],
    ['is in favor', { ...payment, spent: '-50.00', daysToPayment: 0 }, 'Saldo a favor: $50.00'],
  ])('does not remind of a payment that %s', async (_, pending, text) => {
    start({ pendingPayments: [pending] });
    await open();
    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.queryByText(/Tu pago vence/)).toBeNull();
  });

  it('tells two payments apart', async () => {
    const third = { ...second, number: 3 };
    start(
      {
        period: third,
        pendingPayments: [
          { ...payment, daysToPayment: 0 },
          { period: { ...first, number: 2, cutoff: '2026-12-21' }, spent: '10.00', daysToPayment: 1 },
        ],
      },
      { ...spent, currentPeriod: third },
    );
    await open();
    expect(await screen.findByText('Pago del corte del 10 dic 2026')).toBeTruthy();
    expect(screen.getByText('Pago del corte anterior')).toBeTruthy();
    await press('Ocultar el aviso de pago del corte del 10 dic 2026');
    expect(screen.queryByText(/vence hoy/)).toBeNull();
    expect(screen.getByText(/vence mañana/)).toBeTruthy();
  });

  it('tells which ones could move to the next period', async () => {
    start({ nearCutoff: { count: 12, transactions: [bought] } });
    await open();
    expect(await screen.findByText('12 movimientos podrían pasar al siguiente corte')).toBeTruthy();
    expect(screen.getByText('El banco puede cargarlos días después.')).toBeTruthy();
    expect(screen.getByText('Café Ejemplo')).toBeTruthy();
    expect(screen.getByText('Aquí están los 1 más recientes.')).toBeTruthy();
  });

  it('opens a transaction, and all the ones of that account', async () => {
    const list = (accountId: string) => `GET /api/v1/transactions?accountId=${accountId}`;
    const empty = json({ today: '2026-12-23', period: openPeriod, spent: '0.00', count: 0, total: '0.00', transactions: [] });
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banorte, spent)],
      [SUMMARY]: [json({ ...nothing, latest: [bought] })],
      [list(banamex.id)]: [empty],
      [list(banorte.id)]: [empty],
      [`GET /api/v1/transactions/${bought.id}`]: [problem(404)],
    });
    await open();
    // Movimientos already has its own account.
    await act(async () => router.navigate('/transactions'));
    await screen.findByText('No hay movimientos en este corte.');
    expect(to(list(banorte.id))).toHaveLength(1);
    await act(async () => router.navigate('/'));

    await press('Cuenta: Oro · Banorte');
    await act(async () => screen.getByRole('radio', { name: /Clásica/ }).props.onClick());
    await press('Ver todos los movimientos');
    expect(await screen.findByRole('button', { name: 'Cuenta: Clásica · Banamex' })).toBeTruthy();
    expect(to(list(banamex.id))).toHaveLength(1);

    await act(async () => router.navigate({ pathname: '/', params: { accountId: banamex.id } }));
    await press(/^Café Ejemplo/);
    expect(to(`GET /api/v1/transactions/${bought.id}`)).toHaveLength(1);
  });

  it.each([noAnswer, problem(500)])('keeps the spending if the summary fails, and retries', async (failure) => {
    const { answer } = start({});
    answer(SUMMARY, failure);
    await open();
    expect(await screen.findByText(/No pudimos cargar el detalle de tu corte/)).toBeTruthy();
    expect(screen.getByText('$8,450.20')).toBeTruthy();
    answer(SUMMARY, json(nothing));
    await press('Reintentar');
    expect(await shown()).toBeTruthy();
    expect(screen.queryByText(/No pudimos/)).toBeNull();
  });

  it('never shows a summary of another total', async () => {
    const { answer } = start({
      limit: { amount: '15000.00', percent: 80, difference: '3000.00', state: 'NEAR' },
    });
    await open();
    await screen.findByText(/te quedan/);
    answer(ROUTES.accounts, accounts({ ...spent, spent: '9000.00' }));
    answer(SUMMARY, noAnswer);
    await act(async () => router.navigate('/settings'));
    await act(async () => router.navigate('/'));
    expect(await screen.findByText('$9,000.00')).toBeTruthy();
    expect(await screen.findByText(/No pudimos cargar el detalle/)).toBeTruthy();
    expect(screen.queryByText(/te quedan/)).toBeNull();
  });

  it('ignores the late summary of another account', async () => {
    const waiting = delayed();
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(spent, banorte)],
      [SUMMARY]: [waiting.answer],
    });
    await open();
    await press('Cuenta: Clásica · Banamex');
    await act(async () => screen.getByRole('radio', { name: /Oro/ }).props.onClick());
    expect(await screen.findByText('$0.00')).toBeTruthy();
    await act(async () => waiting.send(json({ ...nothing, latest: [bought] })));
    expect(screen.queryByText('Café Ejemplo')).toBeNull();
    expect(screen.queryByText(/No pudimos/)).toBeNull();
  });

  it('explains a slow server while the spending is already there', async () => {
    const waiting = delayed();
    const { answer } = start({});
    answer(SUMMARY, waiting.answer);
    await open();
    await screen.findByText('$8,450.20');
    expect(screen.getByText('Actualizando tu gasto…')).toBeTruthy();
    expect(await screen.findByText(/El servidor está iniciando/, {}, { timeout: 7_000 })).toBeTruthy();
    await act(async () => waiting.send(json(nothing)));
    expect(await shown()).toBeTruthy();
    expect(screen.queryByText(/El servidor está iniciando/)).toBeNull();
  }, 15_000);

  it('gives 44 points to the link', async () => {
    start({ latest: [bought] });
    await open();
    const link = await screen.findByRole('button', { name: 'Ver todos los movimientos' });
    expect(StyleSheet.flatten(link.props.style)).toMatchObject({ minHeight: 44 });
  });
});
