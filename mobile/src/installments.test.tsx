import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, bought, openPeriod, rejected } from './testing/accounts';
import { HOME, ROUTES, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const PATH = `/api/v1/transactions/${bought.id}`;
const READ = `GET ${PATH}`;
const SPREAD = `PUT ${PATH}/installment-plan`;
const single = (version: number) => `DELETE ${PATH}/installment-plan?version=${version}`;

const option = (months: number, amount: string, lastAmount: string, lastCutoff: string) => ({
  months,
  amount,
  lastAmount,
  firstCutoff: '2027-01-08',
  lastCutoff,
});
const options = [
  option(3, '333.33', '333.34', '2027-03-10'),
  option(6, '166.67', '166.65', '2027-06-10'),
  option(9, '111.11', '111.12', '2027-09-10'),
  option(12, '83.33', '83.37', '2027-12-10'),
  option(18, '55.56', '55.48', '2028-06-09'),
  option(24, '41.67', '41.59', '2028-12-08'),
];
const progress = { charged: 1, pending: '833.33', cancelled: 0 };

/** A purchase of $1,000.00, in a single payment without `installments`. */
const detail = (changes = {}, others = {}) =>
  json({
    transaction: { ...bought, amount: '1000.00', ...changes },
    period: openPeriod,
    refunds: [],
    refundable: '1000.00',
    changes: [],
    installmentOptions: options,
    ...('installments' in changes && { installmentProgress: progress }),
    ...others,
  });
const six = detail({ version: 2, installments: 6 });

const NAME = 'Fue a meses sin intereses';
/** Presses it, and checks how it was before. */
const toggle = async (on: boolean) => fireEvent.press(await screen.findByRole('switch', { name: NAME, checked: !on }));
const choose = async (months: number) =>
  fireEvent.press(await screen.findByRole('radio', { name: `Plazo: ${months} meses` }));
const chooseSix = async () => {
  await toggle(true);
  await choose(6);
};
const show = async () => open({ pathname: '/purchase', params: { id: bought.id } });

// The first test also loads the whole app.
jest.setTimeout(15_000);

describe('the months of a purchase', () => {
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
      [ROUTES.me]: [profile()],
      [ROUTES.notice]: [notice()],
      [ROUTES.accounts]: [accounts(banamex)],
      [READ]: [detail()],
      ...routes,
    });

  it('previews a term without another request, saves it and says what was saved', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { sent, to } = server({ [SPREAD]: [six] });
    await show();
    await toggle(true);
    // No term comes chosen, and the other actions would lose this one.
    expect(screen.queryByRole('radio', { checked: true })).toBeNull();
    expect(screen.getAllByRole('radio').map((term) => term.props.accessibilityLabel)).toEqual(
      [3, 6, 9, 12, 18, 24].map((months) => `Plazo: ${months} meses`),
    );
    expect(screen.getByText('Elige un plazo para ver cuánto contará en cada corte.')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Guardar meses' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: /Editar|Registrar|Borrar/ })).toBeNull();
    const before = sent.length;
    await choose(6);

    const text =
      '$166.67 por corte. 6 mensualidades. La última es de $166.65. Del corte del 8 ene 2027 al del 10 jun 2027 (fecha estimada).';
    expect(screen.getByLabelText(`Vista previa. ${text}`)).toBeTruthy();
    expect(announce).toHaveBeenCalledWith(text, { queue: true });
    expect(sent).toHaveLength(before);
    await press('Guardar meses');

    expect(await screen.findByText('La compra quedó a 6 meses: $166.67 por corte.')).toBeTruthy();
    expect(to(SPREAD).map(({ body }) => body)).toEqual([{ version: 1, months: 6 }]);
    expect(screen.queryByText('Vista previa')).toBeNull();
    expect(
      screen.getByText('Va 1 de 6 mensualidades. Después del corte actual faltan $833.33.'),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Editar compra' })).toBeTruthy();
  });

  it('does not mention the last installment when all are the same', async () => {
    server({ [READ]: [detail({}, { installmentOptions: [option(3, '333.33', '333.33', '2027-03-10')] })] });
    await show();
    await toggle(true);
    await choose(3);
    expect(screen.getByText('3 mensualidades.')).toBeTruthy();
  });

  it('changes the term, and has nothing to save with the one that it had', async () => {
    const { to } = server({ [READ]: [six], [SPREAD]: [detail({ version: 3, installments: 12 })] });
    await show();
    await choose(12);
    await choose(6);
    expect(screen.queryByRole('button', { name: 'Guardar meses' })).toBeNull();
    await choose(12);
    await press('Guardar meses');
    expect(await screen.findByText('La compra quedó a 12 meses: $83.33 por corte.')).toBeTruthy();
    expect(to(SPREAD)[0]!.body).toEqual({ version: 2, months: 12 });
  });

  it('goes back to a single payment', async () => {
    const { to } = server({ [READ]: [six], [single(2)]: [detail({ version: 3 })] });
    await show();
    await toggle(false);
    expect(
      screen.getByText('Los $1,000.00 contarán completos en el corte del 11 dic 2026 a 8 ene 2027.'),
    ).toBeTruthy();
    expect(to(single(2))).toEqual([]);
    await press('Volver a pago único');
    expect(await screen.findByText(/^La compra volvió a pago único\. Cuenta completa en el corte/)).toBeTruthy();
    expect(screen.getByRole('switch', { name: NAME, checked: false })).toBeTruthy();
  });

  it.each([
    [{ charged: 3, pending: '499.99', cancelled: 0 }, 'Van 3 de 6 mensualidades. Después del corte actual faltan $499.99.'],
    [{ charged: 0, pending: '1000.00', cancelled: 0 }, 'La primera cuenta en el siguiente corte.'],
    [{ charged: 6, pending: '0.00', cancelled: 0 }, 'Ya contaron las 6 mensualidades.'],
    [{ charged: 5, pending: '0.00', cancelled: 1 }, 'Se canceló 1 mensualidad'],
    [{ charged: 2, pending: '0.00', cancelled: 4 }, 'Se cancelaron 4 mensualidades'],
  ])('says how it goes with %j', async (installmentProgress, text) => {
    server({ [READ]: [detail({ installments: 6 }, { installmentProgress })] });
    await show();
    expect(await screen.findByText(text)).toBeTruthy();
    // What was cancelled will not be charged.
    expect(screen.queryAllByText(/por corte$/)).toHaveLength(installmentProgress.cancelled > 0 ? 0 : 1);
  });

  it.each([
    ['a refund', detail({ type: 'REFUND' }, { installmentOptions: undefined, refundable: undefined })],
    ['an amount too small for any term', detail({ amount: '0.02' }, { installmentOptions: [] })],
    ['a single payment that was refunded', detail({}, { refundable: '0.00' })],
  ])('does not offer it for %s', async (_, answer) => {
    server({ [READ]: [answer] });
    await show();
    await screen.findByText('Historial');
    expect(screen.queryByLabelText(NAME)).toBeNull();
  });

  it('lets the person correct the term of a purchase that was refunded, and says what counts', async () => {
    server({ [READ]: [detail({ installments: 6 }, { refundable: '0.00' })] });
    await show();
    await choose(3);
    expect(screen.getByText(/solo cuentan las mensualidades anteriores a la devolución/)).toBeTruthy();
    await toggle(false);
    expect(screen.getByText(/no podrás volver a ponerla a meses/)).toBeTruthy();
  });

  it('asks before losing a term, but not before losing nothing', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { to } = server();
    await show();
    await chooseSix();
    await press('Cancelar');
    expect(screen.getByRole('button', { name: 'Editar compra' })).toBeTruthy();
    await chooseSix();
    await press('Regresar');
    expect(alert.mock.calls[0]![0]).toBe('¿Descartar tus cambios?');
    await toggle(false);
    await toggle(true);
    await press('Regresar');
    expect(await screen.findByText(HOME)).toBeTruthy();
    expect(alert).toHaveBeenCalledTimes(1);
    expect(to(SPREAD)).toEqual([]);
  });

  it.each([
    ['no answer', noAnswer],
    ['a 502 of Render', problem(502)],
  ])('recognizes its own change after %s', async (_, lost) => {
    const { answer } = server({ [SPREAD]: [lost, rejected(409, '/problems/transaction-changed')] });
    await show();
    await chooseSix();
    await press('Guardar meses');
    expect(await screen.findByText(/no sabemos si se guardaron los meses/)).toBeTruthy();
    answer(READ, six);
    await press('Guardar meses');
    expect(await screen.findByText('La compra quedó a 6 meses: $166.67 por corte.')).toBeTruthy();
  });

  it('says that an earlier attempt was saved if the person chose another term', async () => {
    const { answer } = server({ [SPREAD]: [noAnswer, rejected(409, '/problems/transaction-changed')] });
    await show();
    await chooseSix();
    await press('Guardar meses');
    await screen.findByText(/no sabemos si se guardaron/);
    answer(READ, six);
    await choose(12);
    await press('Guardar meses');
    expect(await screen.findByText(/Tu intento anterior sí se guardó/)).toBeTruthy();
    expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 6 meses' })).toBeTruthy();
  });

  it('loads what the server has when the person gives up after losing the answer', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({ [SPREAD]: [noAnswer] });
    await show();
    await chooseSix();
    await press('Guardar meses');
    await screen.findByText(/no sabemos si se guardaron/);
    await press('Regresar');
    expect(alert.mock.calls[0]![0]).toBe('No sabemos si se guardaron los meses');
    answer(READ, six);
    await press('Cancelar');
    expect(await screen.findByText(/^Va 1 de 6 mensualidades/)).toBeTruthy();
    expect(screen.queryByText(/no sabemos si se guardaron/)).toBeNull();
  });

  it('does not hide that a lost change may be saved when the person undoes it', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({
      [SPREAD]: [noAnswer],
      [single(1)]: [rejected(409, '/problems/transaction-changed')],
    });
    await show();
    await chooseSix();
    await press('Guardar meses');
    await screen.findByText(/no sabemos si se guardaron/);
    await toggle(false);
    expect(screen.getByText(/no sabemos si se guardaron/)).toBeTruthy();
    await press('Regresar');
    expect(alert.mock.calls[0]![0]).toBe('No sabemos si se guardaron los meses');
    answer(READ, six);
    await press('Volver a pago único');
    expect(await screen.findByText(/Tu intento anterior sí se guardó/)).toBeTruthy();
    expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 6 meses' })).toBeTruthy();
  });

  it('recognizes that it already went back to a single payment', async () => {
    const { answer } = server({
      [READ]: [six],
      [single(2)]: [noAnswer, rejected(409, '/problems/transaction-changed')],
    });
    await show();
    await toggle(false);
    await press('Volver a pago único');
    await screen.findByText(/no sabemos si se guardaron/);
    answer(READ, detail({ version: 3 }));
    await press('Volver a pago único');
    expect(await screen.findByText(/^La compra volvió a pago único/)).toBeTruthy();
  });

  it('does not overwrite another phone after an error that is not a conflict', async () => {
    const { answer, to } = server({ [SPREAD]: [problem(429)] });
    await show();
    await chooseSix();
    answer(READ, detail({ version: 2, installments: 12 }));
    await press('Guardar meses');
    expect(await screen.findByText(/cambió en otro dispositivo.*los meses no se guardaron/)).toBeTruthy();
    expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 12 meses' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Guardar meses' })).toBeNull();
    expect(to(SPREAD)).toHaveLength(1);
  });

  describe('while the purchase loads again', () => {
    /** Comes back from a refund, whose screen made the detail old. */
    async function comeBack(answer: ReturnType<typeof server>['answer']) {
      const waiting = delayed();
      await press('Registrar devolución');
      await screen.findByRole('header', { name: 'Nueva devolución' });
      answer(READ, waiting.answer);
      await press('Regresar');
      await screen.findByRole('button', { name: 'Editar compra' });
      return waiting;
    }

    it('drops the choice if there is nothing left to spread', async () => {
      const { answer } = server();
      await show();
      const waiting = await comeBack(answer);
      await chooseSix();
      await act(async () => waiting.send(detail({}, { refundable: '0.00' })));
      expect(await screen.findByRole('button', { name: 'Editar compra' })).toBeTruthy();
      expect(screen.queryByRole('switch')).toBeNull();
    });

    it('drops the choice if another phone changed the purchase', async () => {
      const { answer } = server();
      await show();
      const waiting = await comeBack(answer);
      await chooseSix();
      await act(async () => waiting.send(detail({ version: 2, installments: 12 })));
      expect(await screen.findByText(/cambió en otro dispositivo/)).toBeTruthy();
      expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 12 meses' })).toBeTruthy();
    });

    it('does not go back to what was read before saving', async () => {
      const { answer } = server({ [SPREAD]: [six] });
      await show();
      const waiting = await comeBack(answer);
      await chooseSix();
      await press('Guardar meses');
      await screen.findByText(/^La compra quedó a 6 meses/);
      await act(async () => waiting.send(detail()));
      expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 6 meses' })).toBeTruthy();
    });
  });

  it('shows the current data after a change from another phone', async () => {
    const { answer, to } = server({ [SPREAD]: [rejected(409, '/problems/transaction-changed')] });
    await show();
    await chooseSix();
    answer(READ, detail({ version: 2, installments: 3 }));
    await press('Guardar meses');
    expect(await screen.findByText(/cambió en otro dispositivo.*los meses no se guardaron/)).toBeTruthy();
    expect(screen.getByRole('radio', { checked: true, name: 'Plazo: 3 meses' })).toBeTruthy();
    answer(SPREAD, detail({ version: 3, installments: 12 }));
    await choose(12);
    await press('Guardar meses');
    await waitFor(() => expect(to(SPREAD).at(-1)!.body).toEqual({ version: 2, months: 12 }));
  });

  it('keeps the choice when the server rejects it or its data cannot be read', async () => {
    const { answer } = server({ [SPREAD]: [problem(429)] });
    await show();
    await chooseSix();
    await press('Guardar meses');
    expect(await screen.findByText(/^No pudimos guardar los meses/)).toBeTruthy();
    answer(READ, noAnswer);
    await press('Guardar meses');
    expect(await screen.findByText(/No pudimos comprobar si tu cambio se guardó/)).toBeTruthy();
    expect(screen.getByText('Vista previa')).toBeTruthy();
  });

  it('says that the purchase is gone', async () => {
    const { answer } = server({ [SPREAD]: [rejected(404)] });
    await show();
    await chooseSix();
    answer(READ, rejected(404));
    await press('Guardar meses');
    expect(await screen.findByText('Este movimiento ya no existe')).toBeTruthy();
  });

  it('explains why an edit leaves the installments too small', async () => {
    server({ [READ]: [six], [`PUT ${PATH}`]: [rejected(409, '/problems/installments-too-small')] });
    await show();
    await press('Editar compra');
    await fireEvent.changeText(screen.getByLabelText('Monto en pesos'), '0.03');
    await press('Guardar cambios');
    expect(await screen.findByText(/menos de un centavo\. Cambia primero el plazo/)).toBeTruthy();
  });
});
