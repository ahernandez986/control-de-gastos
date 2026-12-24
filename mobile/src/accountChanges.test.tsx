import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, period, rejected } from './testing/accounts';
import { ROUTES, chooseInAlert, noContent, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const PATH = `/api/v1/credit-accounts/${banamex.id}`;
const EDIT = `PUT ${PATH}`;
const PREVIEW = `POST ${PATH}/preview`;
const ARCHIVE = `PUT ${PATH}/archived`;
const DELETE = `DELETE ${PATH}?version=1`;
const [physical, virtual] = banamex.cards as [(typeof banamex.cards)[0], (typeof banamex.cards)[0]];
const CHANGED = 'Esta cuenta cambió en otro dispositivo. Te mostramos los datos actuales; tu cambio no se guardó.';

const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const valueOf = async (label: string) => (await screen.findByLabelText(label)).props.value as string;

const serve = (routes: Parameters<typeof fakeServer>[0], account: object = banamex) =>
  fakeServer({ ...person, [ROUTES.accounts]: [accounts(account)], ...routes });

async function editAccount(name = 'Clásica') {
  await open('/cards');
  await press(`Editar la cuenta ${name}`);
}

describe('changes of an account', () => {
  let announce: jest.SpyInstance;

  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('edits the name and the limit without asking about the dates', async () => {
    const { to, answer } = serve({ [EDIT]: [json({ ...banamex, version: 2, alias: 'Nueva' })] });
    await editAccount();
    expect(await valueOf('Nombre de la cuenta')).toBe('Clásica');
    expect(await valueOf('Límite de gasto (opcional)')).toBe('$15,000.00');
    expect(screen.getByText(/desde el 11 dic 2026/)).toBeTruthy();
    await write('Nombre de la cuenta', ' Nueva ');
    await write('Límite de gasto (opcional)', '');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, alias: 'Nueva' }));
    await press('Guardar cambios');

    expect(await screen.findByText('Nueva')).toBeTruthy();
    expect(to(EDIT).map(({ body }) => body)).toEqual([{ version: 1, alias: 'Nueva', cutoffDay: 10, paymentDays: 20 }]);
    expect(announce).toHaveBeenCalledWith('Guardamos los cambios de tu cuenta.', { queue: true });
  });

  it('shows the new dates before saving another cutoff day', async () => {
    const { to } = serve({
      [PREVIEW]: [json({ ...period, cutoff: '2026-12-24', paymentDue: '2027-01-14' })],
      [EDIT]: [json({ ...banamex, version: 2 })],
    });
    await editAccount();
    await write('Día de corte', '25');
    await press('Guardar cambios');

    expect(await screen.findByText('Tu corte actual pasa del 8 ene 2027 al 24 dic 2026.')).toBeTruthy();
    expect(screen.getByText('Tu pago estimado pasa del 2 feb 2027 al 14 ene 2027.')).toBeTruthy();
    expect(screen.getByText('Los cortes anteriores no cambian.')).toBeTruthy();
    expect(to(PREVIEW)[0]!.body).toEqual({ cutoffDay: 25, paymentDays: 20 });
    expect(to(EDIT)).toHaveLength(0);
    await press('Regresar');
    expect(await valueOf('Día de corte')).toBe('25');
    await press('Guardar cambios');
    await screen.findByText('Tus fechas nuevas');
    await press('Guardar cambios');

    await waitFor(() => expect(to(EDIT)).toHaveLength(1));
    expect(to(EDIT)[0]!.body).toMatchObject({ cutoffDay: 25, spendingLimit: '15000.00' });
  });

  it('does not say that the cutoff moves if the old period already closed', async () => {
    serve({ [PREVIEW]: [json({ ...period, number: 2, cutoff: '2027-01-25' })] });
    await editAccount();
    await write('Días para pagar', '15');
    await press('Guardar cambios');

    expect(await screen.findByText('Tu corte actual es el 25 ene 2027.')).toBeTruthy();
  });

  it('keeps what was written if the dates do not arrive', async () => {
    const { to } = serve({ [PREVIEW]: [noAnswer] });
    await editAccount();
    await write('Día de corte', '25');
    await press('Guardar cambios');

    expect(await screen.findByText(/No pudimos calcular tus fechas nuevas/)).toBeTruthy();
    expect(await valueOf('Día de corte')).toBe('25');
    expect(to(EDIT)).toHaveLength(0);
  });

  it('marks what is wrong without sending it', async () => {
    const { to } = serve({});
    await editAccount();
    await write('Nombre de la cuenta', 'Oro 05/28');
    await press('Guardar cambios');

    expect((await screen.findAllByText(/sin número de tarjeta ni vigencia/)).length).toBeGreaterThan(0);
    expect(to(EDIT)).toHaveLength(0);
  });

  it('shows the current values when another device won', async () => {
    const { answer, to } = serve({ [EDIT]: [rejected(409, '/problems/account-changed')] });
    await editAccount();
    await write('Nombre de la cuenta', 'Mía');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, alias: 'Del otro' }));
    await press('Guardar cambios');

    expect(await screen.findByText(CHANGED)).toBeTruthy();
    expect(await valueOf('Nombre de la cuenta')).toBe('Del otro');
    answer(EDIT, json({ ...banamex, version: 3 }));
    await press('Guardar cambios');
    await waitFor(() => expect(to(EDIT)).toHaveLength(2));
    expect(to(EDIT)[1]!.body).toMatchObject({ version: 2, alias: 'Del otro' });
  });

  it('recognizes its own change when only the answer was lost', async () => {
    const { answer } = serve({ [EDIT]: [noAnswer, rejected(409, '/problems/account-changed')] });
    await editAccount();
    await write('Nombre de la cuenta', 'Nueva');
    await press('Guardar cambios');
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    expect(await valueOf('Nombre de la cuenta')).toBe('Nueva');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, alias: 'Nueva' }));
    await press('Guardar cambios');

    expect(await screen.findByRole('button', { name: 'Editar la cuenta Nueva' })).toBeTruthy();
    expect(screen.queryByText(CHANGED)).toBeNull();
  });

  it('sends one change however many times it is pressed', async () => {
    const waiting = delayed();
    const { to } = serve({ [EDIT]: [waiting.answer] });
    await editAccount();
    const button = await screen.findByRole('button', { name: 'Guardar cambios' });
    await act(async () => {
      button.props.onClick?.();
      button.props.onClick?.();
    });
    fireEvent.press(button);
    expect((await screen.findAllByRole('button', { name: 'Guardando…' }))[0]).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Regresar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Eliminar cuenta' })).toBeDisabled();

    await act(async () => waiting.send(json({ ...banamex, version: 2 })));
    expect(to(EDIT)).toHaveLength(1);
  });

  it('archives an account after asking, and restores it', async () => {
    const { answer, to } = serve({ [ARCHIVE]: [json({ ...banamex, version: 2, archived: true })] });
    await editAccount();
    await press('Archivar cuenta');
    expect(to(ARCHIVE)).toHaveLength(0);
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, archived: true }));
    await chooseInAlert('Archivar');

    expect(await screen.findByText('Archivadas')).toBeTruthy();
    expect(screen.getByText('No tienes cuentas activas.')).toBeTruthy();
    expect(screen.queryByText('Física •• 111')).toBeNull();
    await press('Clásica, Banamex, archivada');
    expect(await screen.findByText(/está archivada/)).toBeTruthy();
    expect(screen.queryByLabelText('Nombre de la cuenta')).toBeNull();
    answer(ROUTES.accounts, accounts({ ...banamex, version: 3 }));
    await press('Restaurar cuenta');

    expect(await screen.findByText('Física •• 111')).toBeTruthy();
    expect(to(ARCHIVE).map(({ body }) => body)).toEqual([
      { version: 1, archived: true },
      { version: 2, archived: false },
    ]);
  });

  it('deletes an account after asking', async () => {
    const { answer, to } = serve({ [DELETE]: [noContent] });
    await editAccount();
    await press('Eliminar cuenta');
    expect(jest.mocked(Alert.alert).mock.calls[0]![1]).toBe('Se borra con sus tarjetas y no se puede deshacer.');
    expect(to(DELETE)).toHaveLength(0);
    answer(ROUTES.accounts, accounts());
    await chooseInAlert('Eliminar');

    expect(await screen.findByText('Aún no tienes cuentas')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Eliminamos tu cuenta.', { queue: true });
  });

  it('does not fail when the deletion had already arrived', async () => {
    const { answer } = serve({ [DELETE]: [rejected(404)] });
    await editAccount();
    await press('Eliminar cuenta');
    answer(ROUTES.accounts, accounts(banorte));
    await chooseInAlert('Eliminar');

    expect(await screen.findByText('Oro')).toBeTruthy();
  });

  it('does not offer to delete what has transactions', async () => {
    serve({}, { ...banamex, hasTransactions: true, cards: [physical, { ...virtual, hasTransactions: true }] });
    await editAccount();
    expect(await screen.findByRole('button', { name: 'Archivar cuenta' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Eliminar cuenta' })).toBeNull();
    await press('Regresar');
    await press(/Virtual, terminación 2 2 2/);

    expect(await screen.findByText(/La terminación 222 no se puede cambiar/)).toBeTruthy();
    expect(screen.queryByLabelText('Terminación de la tarjeta')).toBeNull();
    expect(screen.getByRole('button', { name: 'Desactivar tarjeta' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Eliminar tarjeta' })).toBeNull();
  });

  it('learns that a transaction arrived before the deletion', async () => {
    const { answer } = serve({ [DELETE]: [rejected(409, '/problems/has-transactions')] });
    await editAccount();
    await press('Eliminar cuenta');
    answer(ROUTES.accounts, accounts({ ...banamex, hasTransactions: true }));
    await chooseInAlert('Eliminar');

    expect(await screen.findByText(/Ya tiene movimientos/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Eliminar cuenta' })).toBeNull();
  });

  it.each([
    ['Sin conexión con el servidor', noAnswer],
    ['Servidor no disponible', rejected(500)],
  ])('shows "%s" and retries', async (title, answer) => {
    const server = serve({});
    await open('/cards');
    await screen.findByText('Clásica');
    server.answer(ROUTES.accounts, answer);
    await press('Editar la cuenta Clásica');
    expect(await screen.findByText(title)).toBeTruthy();
    server.answer(ROUTES.accounts, accounts(banamex));
    await press('Reintentar');

    expect(await valueOf('Nombre de la cuenta')).toBe('Clásica');
  });

  it('says that the account no longer exists', async () => {
    const server = serve({});
    await open('/cards');
    await screen.findByText('Clásica');
    server.answer(ROUTES.accounts, accounts(banorte));
    await press('Editar la cuenta Clásica');
    expect(await screen.findByText('Esta cuenta ya no existe')).toBeTruthy();
    await press('Ver mis tarjetas');

    expect(await screen.findByText('Oro')).toBeTruthy();
  });

  it('can leave while the server wakes up', async () => {
    const waiting = delayed();
    const server = serve({});
    await open('/cards');
    await screen.findByText('Clásica');
    server.answer(ROUTES.accounts, waiting.answer);
    await press('Editar la cuenta Clásica');
    await screen.findByText('Conectando con el servidor…');
    server.answer(ROUTES.accounts, accounts(banamex));
    await press('Cancelar');

    expect(await screen.findByText('Física •• 111')).toBeTruthy();
  });

  it('says that an earlier attempt was saved when another one follows it', async () => {
    const { answer } = serve({ [EDIT]: [noAnswer, rejected(409, '/problems/account-changed')] });
    await editAccount();
    await write('Nombre de la cuenta', 'Primera');
    await press('Guardar cambios');
    await screen.findByText(/no sabemos si se guardó/);
    await write('Nombre de la cuenta', 'Segunda');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, alias: 'Primera' }));
    await press('Guardar cambios');

    expect(await screen.findByText(/Tu intento anterior sí se guardó, pero este no/)).toBeTruthy();
    expect(await valueOf('Nombre de la cuenta')).toBe('Primera');
  });

  it('leaves the form as it was if it cannot check what was saved', async () => {
    const { answer } = serve({ [EDIT]: [rejected(409, '/problems/account-changed')] });
    await editAccount();
    await write('Nombre de la cuenta', 'Nueva');
    answer(ROUTES.accounts, noAnswer);
    await press('Guardar cambios');
    expect(await screen.findByText(/No pudimos comprobar si tu cambio se guardó/)).toBeTruthy();
    expect(await valueOf('Nombre de la cuenta')).toBe('Nueva');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 2, alias: 'Nueva' }));
    await press('Guardar cambios');

    expect(await screen.findByRole('button', { name: 'Editar la cuenta Nueva' })).toBeTruthy();
  });

  it('warns that archiving loses what was not saved', async () => {
    serve({});
    await editAccount();
    await press('Archivar cuenta');
    expect(jest.mocked(Alert.alert).mock.calls.at(-1)![1]).not.toContain('se perderán');
    await write('Nombre de la cuenta', 'Nueva');
    await press('Archivar cuenta');

    expect(jest.mocked(Alert.alert).mock.calls.at(-1)![1]).toContain('Los cambios que no guardaste se perderán.');
  });

  it('says that the account no longer exists when its new dates are asked', async () => {
    const { answer } = serve({ [PREVIEW]: [rejected(404)] });
    await editAccount();
    await write('Día de corte', '25');
    answer(ROUTES.accounts, accounts(banorte));
    await press('Guardar cambios');

    expect(await screen.findByText('Esta cuenta ya no existe')).toBeTruthy();
  });

  it('explains a slow server while it saves', async () => {
    const waiting = delayed();
    serve({ [EDIT]: [waiting.answer] });
    await editAccount();
    await press('Guardar cambios');

    expect(await screen.findByText(/El servidor está iniciando/, {}, { timeout: 7_000 })).toBeTruthy();
    await act(async () => waiting.send(json({ ...banamex, version: 2 })));
  }, 15_000);

  it('returns to the name that the server did not accept', async () => {
    serve({ [PREVIEW]: [json(period)], [EDIT]: [rejected(400, '/problems/alias-not-allowed')] });
    await editAccount();
    await write('Día de corte', '25');
    await press('Guardar cambios');
    await screen.findByText('Tus fechas nuevas');
    await press('Guardar cambios');

    expect(await valueOf('Día de corte')).toBe('25');
    expect(screen.getAllByText(/sin número de tarjeta ni vigencia/)).toHaveLength(2);
  });
});
