import { aliasIsAllowed, EMPTY_FORM, parseLimit, remainingErrors, toRequest, validate, withBank, type AccountForm } from './accountForm';
import { pesos, spokenEnding } from './labels';

const card = (ending: string, key = 0) => ({ key, ending, type: 'PHYSICAL' as const });
const banamex: AccountForm = { ...EMPTY_FORM, alias: ' Clásica ', cutoffDay: '10', cards: [card('111')] };
const banorte: AccountForm = { ...banamex, bank: 'BANORTE', notificationEnding: '4444', cards: [] };

describe('the form of an account', () => {
  it.each([
    ['15000', '15000.00'],
    ['$15,000.5', '15000.50'],
    [' 1,234,567.89 ', '1234567.89'],
    ['0.01', '0.01'],
    ['007', '7.00'],
    ['0', null],
    ['0.00', null],
    ['15000,50', null],
    ['1,50', null],
    ['1.234', null],
    ['-5', null],
    ['12345678901', null],
    ['abc', null],
  ])('reads the limit %s as %s', (text, amount) => expect(parseLimit(text)).toBe(amount));

  it.each([
    ['Oro 4444', true],
    ['Visa 2027', true],
    ['13/28', true],
    ['Oro 44445', false],
    ['1-1-1-1-1', false],
    ['Oro 05/28', false],
    ['5-2028', false],
    ['05//28', false],
    ['28/05', false],
    ['28 05', false],
    ['24/7', true],
    ['05 28', false],
  ])('checks the name %s', (alias, allowed) => expect(aliasIsAllowed(alias)).toBe(allowed));

  it('accepts a complete form of each bank', () => {
    expect(validate(banamex)).toEqual({});
    expect(validate(banorte)).toEqual({});
  });

  it('explains each problem', () => {
    const errors = validate({
      ...banorte,
      alias: ' ',
      notificationEnding: '444',
      cutoffDay: '32',
      paymentDays: '0',
      limit: 'x',
      cards: [card('5555'), card('5555', 1), card('55', 2)],
    });

    expect(Object.keys(errors).sort()).toEqual(
      ['alias', 'card-1', 'card-2', 'cutoffDay', 'limit', 'notificationEnding', 'paymentDays'].sort(),
    );
    expect(validate({ ...banamex, cards: [card('1111')] })).toEqual({ 'card-0': 'Escribe los últimos 3 dígitos.' });
    expect(validate({ ...banamex, alias: 'Oro 05/28' }).alias).toMatch(/sin número de tarjeta ni vigencia/);
  });

  it('forgets only the problems that were fixed', () => {
    const before = { ...banamex, alias: '', cutoffDay: '', cards: [card('1'), card('2', 1)] };
    const errors = validate(before);

    const after = { ...before, alias: 'Oro', cards: [card('222', 1), card('', 2)] };
    expect(remainingErrors(errors, before, after)).toEqual({ cutoffDay: errors.cutoffDay });

    // The number of digits changes with the bank.
    expect(remainingErrors(errors, before, withBank(before, 'BANORTE'))['card-0']).toMatch(/4 dígitos/);
    // This one came from the server.
    expect(remainingErrors({ alias: 'x' }, banamex, { ...banamex, cutoffDay: '11' })).toEqual({ alias: 'x' });
    expect(remainingErrors({ alias: 'x' }, banamex, { ...banamex, alias: 'Oro' })).toEqual({});
  });

  it('keeps the cards already written when the bank changes', () => {
    expect(withBank(EMPTY_FORM, 'BANORTE').cards).toEqual([]);
    expect(withBank(banamex, 'BANORTE').cards).toEqual(banamex.cards);
    expect(withBank(banorte, 'BANAMEX').cards).toHaveLength(1);
  });

  it('sends only what the contract accepts', () => {
    expect(toRequest({ ...banamex, notificationEnding: '4444' }, 'id', '2026-12-11')).toEqual({
      requestId: 'id',
      bank: 'BANAMEX',
      alias: 'Clásica',
      cutoffDay: 10,
      paymentDays: 20,
      startsOn: '2026-12-11',
      cards: [{ ending: '111', type: 'PHYSICAL' }],
    });
    expect(toRequest({ ...banorte, limit: '15,000' }, 'id', '2026-12-11')).toMatchObject({
      notificationEnding: '4444',
      spendingLimit: '15000.00',
      cards: [],
    });
  });

  it('shows amounts and endings', () => {
    expect(pesos('1234567.89')).toBe('$1,234,567.89');
    expect(pesos('150.00')).toBe('$150.00');
    expect(spokenEnding('111')).toBe('terminación 1 1 1');
  });
});
