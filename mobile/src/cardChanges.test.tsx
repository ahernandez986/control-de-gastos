import { fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, rejected } from './testing/accounts';
import { ROUTES, chooseInAlert, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, fakeServer, json, noAnswer } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const PATH = `/api/v1/credit-accounts/${banamex.id}`;
const ADD_CARD = `POST ${PATH}/cards`;
const [physical, virtual] = banamex.cards as [(typeof banamex.cards)[0], (typeof banamex.cards)[0]];
const CARD = `PUT ${PATH}/cards/${virtual.id}`;
const DELETE_CARD = `DELETE ${PATH}/cards/${virtual.id}?version=1`;
const CHANGED = 'Esta cuenta cambió en otro dispositivo. Te mostramos los datos actuales; tu cambio no se guardó.';

const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const valueOf = async (label: string) => (await screen.findByLabelText(label)).props.value as string;

const serve = (routes: Parameters<typeof fakeServer>[0], account: object = banamex) =>
  fakeServer({ ...person, [ROUTES.accounts]: [accounts(account)], ...routes });

async function editCard(name: RegExp = /Virtual, terminación 2 2 2/) {
  await open('/cards');
  await press(name);
}

describe('changes of a card', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('adds a card', async () => {
    const { to } = serve({ [ADD_CARD]: [json({ ...banamex, version: 2 }, 201)] });
    await open('/cards');
    await press('Agregar tarjeta a la cuenta Clásica');
    await write('Terminación de la tarjeta', '111');
    await press('Agregar tarjeta');
    expect((await screen.findAllByText(/ya tiene una tarjeta con esa terminación/)).length).toBeGreaterThan(0);
    await write('Terminación de la tarjeta', '333');
    fireEvent.press(screen.getByRole('radio', { name: 'Tipo: Adicional' }));
    await write('Nombre de la tarjeta (opcional)', ' De mamá ');
    await press('Agregar tarjeta');

    await waitFor(() => expect(to(ADD_CARD)).toHaveLength(1));
    expect(to(ADD_CARD)[0]!.body).toEqual({ version: 1, ending: '333', type: 'ADDITIONAL', alias: 'De mamá' });
    expect(await screen.findByText('Límite de gasto: $15,000.00')).toBeTruthy();
  });

  it('keeps the new card when the account changed meanwhile', async () => {
    const { answer, to } = serve({ [ADD_CARD]: [rejected(409, '/problems/account-changed')] });
    await open('/cards');
    await press('Agregar tarjeta a la cuenta Clásica');
    await write('Terminación de la tarjeta', '333');
    answer(ROUTES.accounts, accounts({ ...banamex, version: 5 }));
    await press('Agregar tarjeta');
    expect(await screen.findByText(CHANGED)).toBeTruthy();
    expect(await valueOf('Terminación de la tarjeta')).toBe('333');
    answer(ADD_CARD, json({ ...banamex, version: 6 }, 201));
    await press('Agregar tarjeta');

    await waitFor(() => expect(to(ADD_CARD)).toHaveLength(2));
    expect(to(ADD_CARD)[1]!.body).toMatchObject({ version: 5 });
  });

  it('replaces a card', async () => {
    const { to } = serve({ [ADD_CARD]: [json({ ...banamex, version: 2 }, 201)] });
    await editCard();
    await press('Reemplazar por otra tarjeta');
    expect(await screen.findByText('La tarjeta anterior se desactiva y conserva su historial.')).toBeTruthy();
    expect(await valueOf('Terminación de la tarjeta')).toBe('');
    await write('Terminación de la tarjeta', '333');
    await press('Reemplazar tarjeta');

    await waitFor(() => expect(to(ADD_CARD)).toHaveLength(1));
    expect(to(ADD_CARD)[0]!.body).toEqual({
      version: 1,
      ending: '333',
      type: 'VIRTUAL',
      alias: 'En línea',
      replaces: virtual.id,
    });
  });

  it('edits, deactivates and deletes a card', async () => {
    const { to } = serve({
      [CARD]: [json({ ...banamex, version: 2 })],
      [DELETE_CARD]: [json({ ...banamex, version: 2 })],
    });
    await editCard();
    await write('Nombre de la tarjeta (opcional)', '');
    await press('Guardar cambios');
    await press(/Virtual, terminación 2 2 2/);
    await press('Desactivar tarjeta');
    await press(/Virtual, terminación 2 2 2/);
    await press('Eliminar tarjeta');
    expect(to(DELETE_CARD)).toHaveLength(0);
    await chooseInAlert('Eliminar');

    await waitFor(() => expect(to(DELETE_CARD)).toHaveLength(1));
    expect(to(CARD).map(({ body }) => body)).toEqual([
      { version: 1, ending: '222', type: 'VIRTUAL', active: true },
      { version: 1, ending: '222', type: 'VIRTUAL', alias: 'En línea', active: false },
    ]);
  });

  it('shows an inactive card and activates it', async () => {
    const { to } = serve(
      { [CARD]: [json({ ...banamex, version: 2 })] },
      {
        ...banamex,
        cards: [physical, { ...virtual, active: false }],
      },
    );
    await open('/cards');
    expect(await screen.findByText('Desactivada')).toBeTruthy();
    await press('Virtual, terminación 2 2 2, En línea, desactivada');
    expect(await screen.findByText('Esta tarjeta está desactivada.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Reemplazar por otra tarjeta' })).toBeNull();
    await press('Activar tarjeta');

    await waitFor(() => expect(to(CARD)).toHaveLength(1));
    expect(to(CARD)[0]!.body).toMatchObject({ active: true });
  });

  it('protects the last active card of Banamex', async () => {
    serve({}, { ...banamex, cards: [physical, { ...virtual, active: false }] });
    await editCard(/Física, terminación 1 1 1/);

    expect(await screen.findByText(/Es la única tarjeta activa/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Desactivar tarjeta' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Eliminar tarjeta' })).toBeNull();
    expect(screen.getByRole('button', { name: 'Reemplazar por otra tarjeta' })).toBeTruthy();
  });

  it.each([
    ['/problems/card-limit-reached', /ya tiene 20 tarjetas/],
    ['/problems/card-ending-taken', /ya tiene una tarjeta con esa terminación/],
    ['/problems/other', /no pudo guardar el cambio/],
  ])('explains %s', async (type, text) => {
    serve({ [ADD_CARD]: [rejected(409, type)] });
    await open('/cards');
    await press('Agregar tarjeta a la cuenta Clásica');
    await write('Terminación de la tarjeta', '333');
    await press('Agregar tarjeta');

    expect(await screen.findByText(text)).toBeTruthy();
    expect(await valueOf('Terminación de la tarjeta')).toBe('333');
  });

  it.each([
    ['adds', { ...banamex, cards: [...banamex.cards, { ...physical, id: 'new', ending: '333' }] }],
    [
      'replaces',
      { ...banamex, cards: [physical, { ...virtual, active: false }, { ...virtual, id: 'new', ending: '333' }] },
    ],
    ['edits', { ...banamex, cards: [physical, { ...virtual, ending: '333' }] }],
    ['deletes', { ...banamex, cards: [physical] }],
  ])('recognizes that it %s a card when only the answer was lost', async (action, saved) => {
    const changed = rejected(409, '/problems/account-changed');
    const { answer } = serve({
      [ADD_CARD]: [noAnswer, changed],
      [CARD]: [noAnswer, changed],
      [DELETE_CARD]: [noAnswer, changed],
    });
    if (action === 'adds') {
      await open('/cards');
      await press('Agregar tarjeta a la cuenta Clásica');
    } else {
      await editCard();
    }
    if (action === 'replaces') {
      await press('Reemplazar por otra tarjeta');
    }
    if (action !== 'deletes') {
      await write('Terminación de la tarjeta', '333');
    }
    const send = async () => {
      await press(
        { adds: 'Agregar tarjeta', replaces: 'Reemplazar tarjeta', edits: 'Guardar cambios' }[action] ??
          'Eliminar tarjeta',
      );
      if (action === 'deletes') {
        await chooseInAlert('Eliminar');
      }
    };
    await send();
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    answer(ROUTES.accounts, accounts({ ...saved, version: 2 }));
    await send();

    expect(await screen.findByText('Límite de gasto: $15,000.00')).toBeTruthy();
    expect(screen.queryByText(CHANGED)).toBeNull();
  });

  it('returns to the real ending when a transaction arrived first', async () => {
    const { answer, to } = serve({ [CARD]: [rejected(409, '/problems/has-transactions')] });
    await editCard();
    await write('Terminación de la tarjeta', '333');
    answer(ROUTES.accounts, accounts({ ...banamex, cards: [physical, { ...virtual, hasTransactions: true }] }));
    await press('Guardar cambios');
    expect(await screen.findByText(/La terminación 222 no se puede cambiar/)).toBeTruthy();
    answer(CARD, json({ ...banamex, version: 2 }));
    await press('Guardar cambios');

    await waitFor(() => expect(to(CARD)).toHaveLength(2));
    expect(to(CARD)[1]!.body).toMatchObject({ ending: '222' });
  });

  it('asks before losing what was written to deactivate a card', async () => {
    const { to } = serve({ [CARD]: [json({ ...banamex, version: 2 })] });
    await editCard();
    await write('Nombre de la tarjeta (opcional)', 'Otra');
    await press('Desactivar tarjeta');
    expect(to(CARD)).toHaveLength(0);
    await chooseInAlert('Continuar');

    await waitFor(() => expect(to(CARD)).toHaveLength(1));
    expect(to(CARD)[0]!.body).toMatchObject({ alias: 'En línea', active: false });
  });

  it('says that the card no longer exists, or that there is no connection', async () => {
    const { answer } = serve({});
    await open('/cards');
    await screen.findByText('Clásica');
    answer(ROUTES.accounts, noAnswer);
    await press(/Virtual, terminación 2 2 2/);
    expect(await screen.findByText('Sin conexión con el servidor')).toBeTruthy();
    answer(ROUTES.accounts, accounts({ ...banamex, cards: [physical] }));
    await press('Reintentar');

    expect(await screen.findByText('Esta tarjeta ya no existe')).toBeTruthy();
  });
});
