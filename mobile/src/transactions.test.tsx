import { act, fireEvent, screen } from 'expo-router/testing-library';
import { router } from 'expo-router';
import { useFonts } from 'expo-font';
import { AccessibilityInfo } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, accountsAfter, banamex, banorte, bought, openPeriod, period, rejected } from './testing/accounts';
import { ROUTES, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';
import { SLOW_MESSAGE } from './ui/useSlow';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const [physical, virtual] = banamex.cards;

const listOf = (account: { id: string }, filters = '') =>
  `GET /api/v1/transactions?accountId=${account.id}${filters}`;

const listed = (transactions: object[], changes = {}) =>
  json({
    today: '2026-12-23',
    period: openPeriod,
    spent: '8450.20',
    count: transactions.length,
    total: '8450.20',
    transactions,
    earlierInstallments: [],
    ...changes,
  });

const choose = async (name: string | RegExp) => fireEvent.press(await screen.findByRole('radio', { name }));

// The first test also loads the whole app.
jest.setTimeout(15_000);

describe('transactions', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('shows the purchases of the open period by day, with its total', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [
        listed([
          bought,
          { ...bought, id: 'b', merchant: 'Farmacia Luna', category: undefined, cardId: virtual!.id, date: '2026-12-22' },
          { ...bought, id: 'c', merchant: 'Tienda Azul', amount: '1250.00', category: 'HOME', date: '2026-12-14' },
        ]),
      ],
    });
    await open('/transactions');

    expect(await screen.findByText('$8,450.20')).toBeTruthy();
    expect(screen.getByText('3 movimientos')).toBeTruthy();
    expect(screen.getByText('11 dic 2026 a 8 ene 2027')).toBeTruthy();
    expect(screen.getByText('Corte actual, fecha estimada')).toBeTruthy();
    const days = ['Hoy', 'Ayer', 'Lunes 14 dic'];
    expect(days.map((name) => screen.getByRole('header', { name }))).toHaveLength(3);
    expect(screen.getByText('Restaurantes · Física •• 111')).toBeTruthy();
    expect(screen.getByText('Sin categoría · Virtual •• 222')).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Tienda Azul, $1,250.00, Hogar y servicios, Física, terminación 1 1 1' }),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: /^Cuenta/ })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Ver más' })).toBeNull();
  });

  it('goes to an earlier period and back', async () => {
    const third = { ...openPeriod, number: 3 };
    const second = { number: 2, start: '2026-11-11', cutoff: '2026-12-10', confirmed: true, open: false };
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts({ ...banamex, currentPeriod: { ...period, number: 3 } })],
      [listOf(banamex)]: [listed([bought], { period: third })],
      [listOf(banamex, '&period=2')]: [listed([], { period: second, spent: '0.00', total: '0.00' })],
      [listOf(banamex, '&period=1')]: [listed([], { period: { ...second, number: 1 } })],
    });
    await open('/transactions');
    await screen.findByText('Café Ejemplo');
    expect(screen.getByRole('button', { name: 'Corte siguiente' })).toBeDisabled();
    await press('Corte anterior');

    expect(await screen.findByText('11 nov a 10 dic 2026')).toBeTruthy();
    expect(screen.getByText('No hay movimientos en este corte.')).toBeTruthy();
    expect(screen.queryByText('Café Ejemplo')).toBeNull();
    await press('Corte siguiente');
    expect(await screen.findByText('Café Ejemplo')).toBeTruthy();
    // Without a number, so that it follows the open period.
    expect(to(listOf(banamex)).length).toBeGreaterThan(1);
    await press('Corte anterior');
    await screen.findByText('11 nov a 10 dic 2026');
    await press('Corte anterior');
    expect(await screen.findByRole('button', { name: 'Corte anterior' })).toBeDisabled();
  });

  it('filters by card and category, and keeps the total of the period in view', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [listed([bought])],
      [listOf(banamex, `&cardId=${virtual!.id}`)]: [listed([bought], { total: '634.00' })],
      [listOf(banamex, `&cardId=${virtual!.id}&category=NONE`)]: [listed([], { total: '0.00' })],
    });
    await open('/transactions');
    await press('Tarjeta: Todas las tarjetas');
    await choose('Tarjeta: Virtual, terminación 2 2 2');
    expect(await screen.findByText(/^\$634\.00/)).toHaveTextContent('$634.00 de $8,450.20');
    await press('Categoría: Todas las categorías');
    await choose('Categoría: Sin categoría');

    expect(await screen.findByText('Ningún movimiento coincide con los filtros.')).toBeTruthy();
    await press('Quitar filtros');
    expect(await screen.findByText('Café Ejemplo')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Quitar filtros' })).toBeNull();
  });

  it('opens on the last account used, and shows the archived ones last', async () => {
    const archived = { ...banamex, id: '0b7ad0b0-0000-4000-8000-000000000003', alias: 'Vieja', archived: true };
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accountsAfter({ accountId: banorte.id }, archived, banamex, banorte)],
      [listOf(banorte)]: [listed([])],
      [listOf(archived)]: [listed([{ ...bought, accountId: archived.id }])],
    });
    await open('/transactions');
    await press('Cuenta: Oro · Banorte');
    const names = screen.getAllByRole('radio', { name: /^Cuenta/ }).map((option) => option.props.accessibilityLabel);
    expect(names).toEqual([
      'Cuenta: Clásica · Banamex',
      'Cuenta: Oro · Banorte',
      'Cuenta: Vieja · Banamex (archivada)',
    ]);
    // Banorte has no cards, so there is nothing to filter by.
    expect(screen.queryByRole('button', { name: /^Tarjeta:/ })).toBeNull();
    await choose(/Vieja/);
    expect(await screen.findByText('Café Ejemplo')).toBeTruthy();
  });

  it('loads the next page after the first one', async () => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [listed([bought], { count: 2, nextCursor: 'next' })],
      [listOf(banamex, '&cursor=next')]: [noAnswer, listed([{ ...bought, id: 'b', merchant: 'Otra' }], { count: 2 })],
    });
    await open('/transactions');
    await press('Ver más');
    expect(await screen.findByText(/No pudimos cargar más movimientos/)).toBeTruthy();
    expect(screen.getByText('Café Ejemplo')).toBeTruthy();
    await press('Ver más');

    expect(await screen.findByText('Otra')).toBeTruthy();
    expect(screen.getByText('Café Ejemplo')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Ver más' })).toBeNull();
    expect(to(listOf(banamex, '&cursor=next'))).toHaveLength(2);
  });

  describe('with installments', () => {
    const planned = { ...bought, id: 'p', merchant: 'Tienda Azul', amount: '12000.00', category: 'HOME', installments: 12 };
    const earlier = (id: string, changes = {}) => ({
      number: 3,
      amount: '1000.00',
      purchase: { ...planned, id, date: '2026-10-16', counted: '1000.00', ...changes },
    });

    it('shows what counts in this period, the whole amount and the term', async () => {
      const refund = { ...bought, type: 'REFUND', category: undefined, date: '2026-12-22', amount: '12000.00' };
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts(banamex)],
        [listOf(banamex)]: [
          listed([
            { ...planned, counted: '1000.00' },
            { ...refund, id: 'r', merchant: 'Resta', counted: '-3000.00' },
            { ...refund, id: 's', merchant: 'Suma', counted: '500.00' },
            { ...refund, id: 'n', merchant: 'Nada', counted: '0.00' },
            { ...refund, id: 't', merchant: 'Entera', counted: '-12000.00' },
          ]),
        ],
      });
      await open('/transactions');

      expect(
        await screen.findByRole('button', {
          name: 'Tienda Azul, a 12 meses, cuenta $1,000.00 de $12,000.00, Hogar y servicios, Física, terminación 1 1 1',
        }),
      ).toBeTruthy();
      expect(screen.getByText('12 MSI')).toBeTruthy();
      expect(screen.getByText('$1,000.00')).toBeTruthy();
      expect(screen.getAllByText('de $12,000.00')).toHaveLength(4);
      expect(screen.getByText('−$3,000.00')).toBeTruthy();
      expect(
        screen.getByRole('button', { name: /^Resta, devolución de \$12,000\.00, resta \$3,000\.00 en su corte,/ }),
      ).toBeTruthy();
      expect(
        screen.getByRole('button', { name: /^Suma, devolución de \$12,000\.00, suma \$500\.00 en su corte,/ }),
      ).toBeTruthy();
      expect(screen.getByText('Suma en su corte')).toBeTruthy();
      expect(
        screen.getByRole('button', { name: /^Nada, devolución de \$12,000\.00, no cambia el total,/ }),
      ).toBeTruthy();
      expect(screen.getByRole('button', { name: /^Entera, devolución de \$12,000\.00, Física/ })).toBeTruthy();
      expect(screen.queryByText('Mensualidades de compras anteriores')).toBeNull();
    });

    it('lists the ones of earlier purchases apart, and opens their purchase', async () => {
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts(banamex)],
        [listOf(banamex)]: [
          listed([bought], { earlierInstallments: ['e1', 'e2', 'e3', 'e4'].map((id) => earlier(id, { merchant: id })) }),
        ],
        'GET /api/v1/transactions/e4': [problem(404)],
      });
      await open('/transactions');

      expect(await screen.findByText('1 movimiento y 4 mensualidades anteriores')).toBeTruthy();
      expect(screen.getByRole('header', { name: 'Mensualidades de compras anteriores' })).toBeTruthy();
      expect(screen.getAllByText('Mensualidad 3 de 12')).toHaveLength(3);
      expect(screen.queryByText('e4')).toBeNull();
      await press('Ver más mensualidades de compras anteriores');
      await press('e4, mensualidad 3 de 12, $1,000.00 de $12,000.00, Hogar y servicios, 16 oct 2026, Física, terminación 1 1 1');
      expect(await screen.findByText('Este movimiento ya no existe')).toBeTruthy();
    });

    it('keeps them after loading another page, which does not bring them', async () => {
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts(banamex)],
        [listOf(banamex)]: [listed([bought], { count: 2, nextCursor: 'next', earlierInstallments: [earlier('e')] })],
        [listOf(banamex, '&cursor=next')]: [listed([{ ...bought, id: 'b', merchant: 'Otra' }], { count: 2 })],
      });
      await open('/transactions');
      await press('Ver más');
      expect(await screen.findByText('Otra')).toBeTruthy();
      expect(screen.getByText('Mensualidad 3 de 12')).toBeTruthy();
      expect(screen.getByText('2 movimientos y 1 mensualidad anterior')).toBeTruthy();
    });

    it('counts them with a filter, next to the total of the period', async () => {
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts(banamex)],
        [listOf(banamex)]: [listed([bought], { earlierInstallments: [earlier('e'), earlier('f')] })],
        [listOf(banamex, '&category=HOME')]: [listed([], { total: '1000.00', earlierInstallments: [earlier('e')] })],
        [listOf(banamex, '&category=TRAVEL')]: [listed([], { total: '0.00' })],
      });
      await open('/transactions');
      await press('Categoría: Todas las categorías');
      await choose('Categoría: Hogar y servicios');
      expect(await screen.findByLabelText('1 mensualidad anterior, $1,000.00 de $8,450.20')).toBeTruthy();
      await press('Categoría: Hogar y servicios');
      await choose('Categoría: Viajes');
      expect(await screen.findByText('Ningún movimiento coincide con los filtros.')).toBeTruthy();
      expect(screen.queryByText('Mensualidades de compras anteriores')).toBeNull();
    });

    it('does not say that a period is empty when it only has earlier ones', async () => {
      fakeServer({
        ...person,
        [ROUTES.accounts]: [accounts(banamex)],
        [listOf(banamex)]: [listed([], { earlierInstallments: [earlier('e')] })],
      });
      await open('/transactions');
      expect(await screen.findByText('1 mensualidad anterior')).toBeTruthy();
      expect(screen.queryByText('No hay movimientos en este corte.')).toBeNull();
    });
  });

  it('ignores the answer of a filter that is no longer chosen', async () => {
    const waiting = delayed();
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [listed([bought])],
      [listOf(banamex, `&cardId=${physical!.id}`)]: [waiting.answer],
      [listOf(banamex, `&cardId=${virtual!.id}`)]: [listed([{ ...bought, merchant: 'Con la virtual' }])],
    });
    await open('/transactions');
    await press('Tarjeta: Todas las tarjetas');
    await choose(/Física/);
    expect(await screen.findByText('Actualizando tus movimientos…')).toBeTruthy();
    expect(screen.queryByText('Café Ejemplo')).toBeNull();
    await press(/^Tarjeta: Física/);
    await choose(/Virtual/);
    await screen.findByText('Con la virtual');
    await act(async () => waiting.send(listed([{ ...bought, merchant: 'Con la física' }])));

    expect(screen.getByText('Con la virtual')).toBeTruthy();
    expect(screen.queryByText('Con la física')).toBeNull();
  });

  it.each([
    ['no answer', noAnswer, /Sin conexión con el servidor/],
    ['an error', problem(500), /Servidor no disponible/],
    ['an unknown account', rejected(404), /Servidor no disponible/],
  ])('says that it could not load after %s, and retries', async (_, failure, text) => {
    const { answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [failure],
    });
    await open('/transactions');
    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.queryByText('No hay movimientos en este corte.')).toBeNull();
    answer(listOf(banamex), listed([bought]));
    await press('Reintentar');
    expect(await screen.findByText('Café Ejemplo')).toBeTruthy();
    expect(screen.queryByText(text)).toBeNull();
  });

  it('shows the state of the accounts: loading, without network and none', async () => {
    const waiting = delayed();
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [accounts()] });
    await open();
    await screen.findByText('Agrega tu tarjeta para empezar');
    answer(ROUTES.accounts, waiting.answer);
    await fireEvent.press(screen.getByLabelText('Movimientos, pestaña 2 de 4'));
    expect((await screen.findAllByText('Conectando con el servidor…')).length).toBeGreaterThan(0);
    await act(async () => waiting.send(problem(500)));
    expect(await screen.findByText('Servidor no disponible')).toBeTruthy();
    answer(ROUTES.accounts, accounts());
    await press('Reintentar');
    await press('Agregar mi tarjeta');
    expect(await screen.findByLabelText('Nombre de la cuenta')).toBeTruthy();
  });

  it('lets the person leave a period that does not load', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts({ ...banamex, currentPeriod: { ...period, number: 2 } })],
      [listOf(banamex)]: [listed([bought], { period: { ...openPeriod, number: 2 } })],
      [listOf(banamex, '&period=1')]: [noAnswer],
    });
    await open('/transactions');
    await screen.findByText('Café Ejemplo');
    await press('Corte anterior');
    expect(await screen.findByText('Corte sin cargar')).toBeTruthy();
    await press('Corte siguiente');
    expect(await screen.findByText('Café Ejemplo')).toBeTruthy();
  });

  it('keeps an old list with a warning when it cannot be updated', async () => {
    const { answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [listed([bought])],
    });
    await open('/transactions');
    await screen.findByText('Café Ejemplo');
    answer(listOf(banamex), noAnswer);
    await act(async () => router.navigate('/settings'));
    await act(async () => router.navigate('/transactions'));
    expect(await screen.findByText(/No pudimos actualizar tus movimientos/)).toBeTruthy();
    expect(screen.getByText('Café Ejemplo')).toBeTruthy();
  });

  it('says that the server is slow, and announces the result', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const waiting = delayed();
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)], [listOf(banamex)]: [waiting.answer] });
    jest.useFakeTimers({ doNotFake: ['queueMicrotask', 'setImmediate'] });
    await open('/transactions');
    await act(async () => jest.advanceTimersByTime(6000));
    jest.useRealTimers();
    expect(await screen.findByText(SLOW_MESSAGE)).toBeTruthy();
    await act(async () => waiting.send(listed([bought])));
    await screen.findByText('Café Ejemplo');
    expect(announce).toHaveBeenCalledWith('1 movimiento, $8,450.20', { queue: true });
  });

  it('keeps the same total as Inicio', async () => {
    const account = { ...banamex, spent: '142.50', currentPeriod: period };
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(account)],
      [listOf(banamex)]: [listed([bought], { spent: '142.50', total: '142.50' })],
    });
    await open();
    expect(await screen.findByText('$142.50')).toBeTruthy();
    await fireEvent.press(screen.getByLabelText('Movimientos, pestaña 2 de 4'));
    expect(await screen.findByText('1 movimiento')).toBeTruthy();
    expect(screen.getAllByText('$142.50')).toHaveLength(2);
  });

  it('shows a cancelled purchase crossed out, without its months', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [listOf(banamex)]: [listed([{ ...bought, status: 'CANCELLED', installments: 3 }])],
    });
    await open('/transactions');

    expect(
      await screen.findByRole('button', {
        name: 'Café Ejemplo, compra cancelada de $142.50, no suma, Física, terminación 1 1 1',
      }),
    ).toBeTruthy();
    expect(screen.getByText('Cancelada · no suma · Física •• 111')).toBeTruthy();
    expect(screen.getByText('$142.50')).toHaveStyle({ textDecorationLine: 'line-through' });
    expect(screen.queryByText('3 MSI')).toBeNull();
  });
});
