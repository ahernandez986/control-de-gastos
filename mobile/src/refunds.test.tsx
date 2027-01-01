import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, bought, openPeriod, rejected } from './testing/accounts';
import { ROUTES, chooseInAlert, noContent, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, fakeServer, json, noAnswer } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const [physical, virtual] = banamex.cards;
const TODAY = '2026-12-23';
const purchase = { ...bought, amount: '500.00', date: '2026-12-22' };
const refund = {
  ...bought,
  id: '0c7ad0b0-0000-4000-8000-000000000002',
  type: 'REFUND',
  purchaseId: purchase.id,
  amount: '200.00',
};
const linked = ({ id, amount, merchant, date }: typeof bought) => ({ id, amount, merchant, date });
const at = (id: string) => `/api/v1/transactions/${id}`;
const READ = `GET ${at(purchase.id)}`;
const READ_REFUND = `GET ${at(refund.id)}`;
const EDIT_REFUND = `PUT ${at(refund.id)}`;

const ofPurchase = (refunds: (typeof bought)[] = [], refundable = '500.00', changes = {}) =>
  json({
    transaction: { ...purchase, ...changes },
    period: openPeriod,
    refunds: refunds.map(linked),
    refundable,
    changes: [],
  });
const ofRefund = (changes = {}, original: object | undefined = linked(purchase)) =>
  json({
    transaction: { ...refund, ...changes },
    period: openPeriod,
    ...(original && { purchase: original }),
    refunds: [],
    changes: [],
  });

const show = async (id = purchase.id) => open({ pathname: '/purchase', params: { id } });
const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const choose = async (name: string | RegExp) => fireEvent.press(await screen.findByRole('radio', { name }));
const field = (label: string) => screen.getByLabelText(label).props.value as string;

// The first test also loads the whole app.
jest.setTimeout(15_000);

describe('refunds', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  const server = (routes: Parameters<typeof fakeServer>[0] = {}) =>
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex, banorte)],
      [READ]: [ofPurchase()],
      [READ_REFUND]: [ofRefund()],
      ...routes,
    });

  it('records one from its purchase, which then shows it', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { answer, to } = server({ [ROUTES.createPurchase]: [json(refund, 201)] });
    await show();
    await press('Registrar devolución');

    expect(await screen.findByRole('header', { name: 'Nueva devolución' })).toBeTruthy();
    expect(screen.getByText('Quedan $500.00 por devolver de esta compra.')).toBeTruthy();
    expect(field('Comercio')).toBe('Café Ejemplo');
    expect(field('Monto en pesos')).toBe('');
    expect(screen.getByText('Fecha de la devolución: 23 dic 2026')).toBeTruthy();
    // The purchase was yesterday, and it has the category.
    expect(screen.queryByRole('radio', { name: 'Fecha: Otra fecha' })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Categoría/ })).toBeNull();
    await press(/^Tarjeta: Clásica, Física/);
    expect(screen.queryByRole('radio', { name: /Oro/ })).toBeNull();
    await choose(/Clásica, Virtual/);
    await write('Monto en pesos', '200');
    answer(READ, ofPurchase([refund], '300.00'));
    await press('Guardar devolución');

    expect(await screen.findByRole('button', { name: 'Café Ejemplo, devolución de $200.00, 23 dic 2026' })).toBeTruthy();
    expect(await screen.findByText('Tu devolución se guardó.')).toBeTruthy();
    expect(screen.getByText('−$200.00')).toBeTruthy();
    expect(screen.getByText('Quedan $300.00 por devolver de esta compra.')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Tu devolución se guardó.', expect.anything());
    expect(to(ROUTES.createPurchase).map(({ body }) => body)).toEqual([
      {
        requestId: expect.stringMatching(/^[0-9a-f-]{36}$/),
        type: 'REFUND',
        purchaseId: purchase.id,
        accountId: banamex.id,
        cardId: virtual!.id,
        amount: '200.00',
        merchant: 'Café Ejemplo',
        date: TODAY,
      },
    ]);
  });

  it('says that the refund was saved even if its purchase cannot be updated', async () => {
    const { answer } = server({ [ROUTES.createPurchase]: [json(refund, 201)] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    answer(READ, noAnswer);
    await press('Guardar devolución');
    expect(await screen.findByText(/^Tu devolución se guardó\. No pudimos actualizar estos datos/)).toBeTruthy();
  });

  it('asks for the card again when its purchase moved to another account', async () => {
    const { answer } = server({ [ROUTES.createPurchase]: [rejected(400)] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    answer(READ, ofPurchase([], '500.00', { accountId: banorte.id, cardId: undefined }));
    await press('Guardar devolución');
    expect(await screen.findByText(/^La compra cambió en otro dispositivo/)).toBeTruthy();
    await press('Tarjeta: Elige una tarjeta');
    expect(screen.getByRole('radio', { name: 'Tarjeta: Oro' })).toBeTruthy();
    expect(screen.queryByRole('radio', { name: /Clásica/ })).toBeNull();
  });

  it('does not suggest another account if the one of its purchase was archived', async () => {
    server({ [ROUTES.createPurchase]: [rejected(409, '/problems/account-archived')] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    await press('Guardar devolución');
    expect(await screen.findByText(/^Esta cuenta está archivada\. Restáurala/)).toBeTruthy();
  });

  it('offers nothing once another phone refunded everything', async () => {
    const { answer } = server({ [ROUTES.createPurchase]: [rejected(409, '/problems/refund-exceeds-purchase')] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    answer(READ, ofPurchase([refund], '0.00'));
    await press('Guardar devolución');
    expect(await screen.findByText('Ya se devolvió completa.')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Guardar devolución' })).toBeDisabled();
  });

  it('explains a refund that exceeds its purchase, with what is left now', async () => {
    const { answer } = server({ [ROUTES.createPurchase]: [rejected(409, '/problems/refund-exceeds-purchase')] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '400');
    // Another phone recorded one meanwhile.
    answer(READ, ofPurchase([refund], '300.00'));
    await press('Guardar devolución');

    expect(await screen.findByText('Las devoluciones no pueden sumar más que la compra.')).toBeTruthy();
    expect(await screen.findByText('Quedan $300.00 por devolver de esta compra.')).toBeTruthy();
    expect(field('Monto en pesos')).toBe('400');
  });

  it('sends the same refund again after losing the answer, and asks before leaving', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { to } = server({ [ROUTES.createPurchase]: [noAnswer, json(refund)] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    await press('Guardar devolución');
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    await press('Regresar');
    expect(alert.mock.calls[0]!.slice(0, 2)).toEqual([
      'No sabemos si se guardó',
      'Si sales, revisa las devoluciones de la compra antes de registrarla otra vez: podría duplicarse.',
    ]);
    await press('Guardar devolución');
    expect(await screen.findByRole('button', { name: 'Editar compra' })).toBeTruthy();
    const [first, second] = to(ROUTES.createPurchase).map(({ body }) => body);
    expect(second).toEqual(first);
  });

  it('says which refund had already arrived', async () => {
    server({ [ROUTES.createPurchase]: [noAnswer, rejected(409, '/problems/transaction-already-created')] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '200');
    await press('Guardar devolución');
    await screen.findByText(/no sabemos si se guardó/);
    await write('Monto en pesos', '100');
    await press('Guardar devolución');
    expect(await screen.findByText('Esta devolución ya se había guardado')).toBeTruthy();
    expect(screen.getByText(/\$200\.00 en Café Ejemplo/)).toBeTruthy();
    await press('Ver mi corte');
    expect(await screen.findByText('Tu corte actual')).toBeTruthy();
  });

  it('does not offer another refund when nothing is left, nor in an archived account', async () => {
    const { answer } = server({ [READ]: [ofPurchase([refund], '0.00')] });
    await show();
    expect(await screen.findByText('Ya se devolvió completa.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Registrar devolución' })).toBeNull();
    await press('Regresar');
    answer(READ, ofPurchase());
    answer(ROUTES.accounts, accounts({ ...banamex, archived: true }));
    await show();
    expect(
      await screen.findByText('Restaura esta cuenta en Tarjetas para registrar una devolución.'),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Registrar devolución' })).toBeNull();
  });

  it('does not ask to delete a purchase with refunds', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    server({ [READ]: [ofPurchase([refund], '300.00')] });
    await show();
    await press('Borrar compra');
    expect(
      await screen.findByText('Esta compra tiene devoluciones. Bórralas antes de borrarla o cambiarla de cuenta.'),
    ).toBeTruthy();
    expect(alert).not.toHaveBeenCalled();
  });

  it('forgets that explanation when the refunds are gone', async () => {
    const { answer } = server({ [READ]: [ofPurchase([refund], '300.00')] });
    await show();
    await screen.findByRole('button', { name: 'Borrar compra' });
    // Another phone deleted it.
    answer(READ, ofPurchase());
    await press('Borrar compra');
    expect(await screen.findByRole('button', { name: 'Registrar devolución' })).toBeTruthy();
    await act(async () => {});
    expect(screen.queryByText(/Esta compra tiene devoluciones/)).toBeNull();
    expect(screen.queryByRole('header', { name: 'Devoluciones' })).toBeNull();
  });

  it('learns from the server that another phone recorded a refund', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({
      [`DELETE ${at(purchase.id)}?version=1`]: [rejected(409, '/problems/purchase-has-refunds')],
    });
    await show();
    await press('Borrar compra');
    answer(READ, ofPurchase([refund], '300.00'));
    await chooseInAlert('Borrar');
    expect(await screen.findByText(/Esta compra tiene devoluciones/)).toBeTruthy();
    expect(await screen.findByRole('header', { name: 'Devoluciones' })).toBeTruthy();
  });

  it.each([
    ['/problems/refund-exceeds-purchase', 'Las devoluciones no pueden sumar más que la compra.'],
    ['/problems/refund-before-purchase', 'La devolución no puede ser anterior a su compra.'],
    ['/problems/purchase-has-refunds', /^Esta compra tiene devoluciones/],
  ])('explains %s when editing its purchase', async (type, text) => {
    server({ [READ]: [ofPurchase([refund], '300.00')], [`PUT ${at(purchase.id)}`]: [rejected(409, type)] });
    await show();
    await press('Editar compra');
    await write('Monto en pesos', '100');
    await press('Guardar cambios');
    expect(await screen.findByText(text)).toBeTruthy();
    expect(field('Monto en pesos')).toBe('100');
  });

  it('shows a refund with its purchase, and edits it without its category', async () => {
    const { to } = server({ [EDIT_REFUND]: [ofRefund({ version: 2, amount: '150.00' })] });
    await show(refund.id);
    expect(await screen.findByRole('header', { name: 'Café Ejemplo, devolución de $200.00' })).toBeTruthy();
    expect(screen.getByLabelText('Categoría: Restaurantes')).toBeTruthy();
    expect(screen.getByText('Esta devolución no ha cambiado.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Registrar devolución' })).toBeNull();
    await press('Editar devolución');
    expect(screen.queryByRole('button', { name: /^Categoría/ })).toBeNull();
    // Without changes nothing is sent.
    await press('Guardar cambios');
    await press('Editar devolución');
    await write('Monto en pesos', '150');
    await press('Guardar cambios');

    expect(await screen.findByText('Tu cambio se guardó.')).toBeTruthy();
    expect(to(EDIT_REFUND).map(({ body }) => body)).toEqual([
      {
        version: 1,
        accountId: banamex.id,
        cardId: physical!.id,
        amount: '150.00',
        merchant: 'Café Ejemplo',
        date: TODAY,
      },
    ]);
    await press('Café Ejemplo, $500.00, 22 dic 2026');
    expect(await screen.findByRole('header', { name: 'Café Ejemplo, $500.00' })).toBeTruthy();
  });

  it('deletes a refund after confirming', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to } = server({ [`DELETE ${at(refund.id)}?version=1`]: [noContent] });
    await show(refund.id);
    await press('Borrar devolución');
    expect(alert.mock.calls[0]![0]).toBe('¿Borrar esta devolución?');
    await chooseInAlert('Borrar');
    expect(await screen.findByText('Tu corte actual')).toBeTruthy();
    expect(to(`DELETE ${at(refund.id)}?version=1`)).toHaveLength(1);
    expect(announce).toHaveBeenCalledWith('La devolución se borró.', { queue: true });
  });

  it('records one without a purchase from the add button, and tells the balance in favor', async () => {
    const alone = { ...refund, purchaseId: undefined, category: 'TRAVEL' };
    const { answer, to } = server({ [ROUTES.createPurchase]: [json(alone, 201)] });
    await open('/new-purchase');
    await write('Monto en pesos', '200');
    await write('Comercio', 'Café Ejemplo');
    await choose('Tipo de movimiento: Devolución');
    expect(screen.getByRole('header', { name: 'Nueva devolución' })).toBeTruthy();
    expect(field('Monto en pesos')).toBe('200');
    await press(/^Categoría \(opcional\)/);
    await choose('Categoría (opcional): Viajes');
    answer(ROUTES.accounts, accounts({ ...banamex, spent: '-1250.00' }, banorte));
    await press('Guardar devolución');

    expect(await screen.findByText('Tu devolución se guardó.')).toBeTruthy();
    expect(await screen.findByText('Saldo a favor del corte')).toBeTruthy();
    expect(screen.getByText('$1,250.00')).toBeTruthy();
    expect(to(ROUTES.createPurchase)[0]!.body).toMatchObject({ type: 'REFUND', category: 'TRAVEL' });
    expect(to(ROUTES.createPurchase)[0]!.body).not.toHaveProperty('purchaseId');
    await act(async () => {});
  });

  it('says that a refund of an earlier period does not change this one', async () => {
    const earlier = { ...refund, purchaseId: undefined, periodNumber: 1 };
    const later = { ...banamex, currentPeriod: { ...banamex.currentPeriod, number: 2 } };
    server({ [ROUTES.accounts]: [accounts(later)], [ROUTES.createPurchase]: [json(earlier, 201)] });
    await open('/new-purchase');
    await choose('Tipo de movimiento: Devolución');
    await write('Monto en pesos', '200');
    await write('Comercio', 'Café Ejemplo');
    await press('Guardar devolución');
    expect(
      await screen.findByText('Tu devolución se guardó en un corte anterior, así que no resta al actual.'),
    ).toBeTruthy();
  });

  it('says that a refund alone has no purchase', async () => {
    server({
      [READ_REFUND]: [
        json({
          transaction: { ...refund, purchaseId: undefined },
          period: openPeriod,
          refunds: [],
          changes: [],
        }),
      ],
    });
    await show(refund.id);
    expect(await screen.findByText('Esta devolución no está ligada a una compra.')).toBeTruthy();
    await press('Editar devolución');
    expect(await screen.findByRole('button', { name: 'Categoría (opcional): Restaurantes' })).toBeTruthy();
  });

  it('lists refunds with their sign, and a total in favor with words', async () => {
    const LIST = `GET /api/v1/transactions?accountId=${banamex.id}`;
    const page = { earlierInstallments: [], today: TODAY, period: openPeriod, spent: '-57.50', total: '-57.50', count: 2 };
    server({
      [ROUTES.accounts]: [accounts({ ...banamex, spent: '-57.50' })],
      [LIST]: [json({ ...page, transactions: [refund, bought] })],
      [`${LIST}&category=TRAVEL`]: [json({ ...page, total: '-200.00', count: 1, transactions: [refund] })],
    });
    await open('/transactions');
    expect(
      await screen.findByRole('button', {
        name: 'Café Ejemplo, devolución de $200.00, Física, terminación 1 1 1',
      }),
    ).toBeTruthy();
    expect(screen.getByText('−$200.00')).toBeTruthy();
    expect(screen.getByText('Devolución · Física •• 111')).toBeTruthy();
    expect(screen.getByLabelText('2 movimientos, Saldo a favor: $57.50')).toBeTruthy();
    await press(/^Categoría/);
    await choose('Categoría: Viajes');
    expect(await screen.findByLabelText('1 movimiento, menos $200.00 de menos $57.50')).toBeTruthy();
  });

  it('explains that the bank has just cancelled the purchase', async () => {
    const { answer } = server({ [ROUTES.createPurchase]: [rejected(409, '/problems/purchase-cancelled')] });
    await show();
    await press('Registrar devolución');
    await write('Monto en pesos', '10');
    answer(READ, json({ transaction: { ...bought, status: 'CANCELLED' }, period: openPeriod, refunds: [], changes: [] }));
    await press('Guardar devolución');

    await waitFor(() => expect(screen.getByRole('button', { name: 'Guardar devolución' })).toBeDisabled());
    // Writing hides the message, but not the reason of the disabled button.
    await write('Monto en pesos', '11');
    expect(screen.getByText('Tu banco canceló esta compra, así que no admite devoluciones.')).toBeTruthy();
    expect(screen.queryByText('Ya se devolvió completa.')).toBeNull();
  });
});
