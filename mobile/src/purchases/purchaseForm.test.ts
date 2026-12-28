import type { CreditAccount, CreditAccountList } from '../api/generated';
import { banamex, banorte } from '../testing/accounts';
import { EMPTY_PURCHASE, MERCHANT_NOT_ALLOWED, paymentOptions, toRequest, usualPayment, validate } from './purchaseForm';

const [physical, virtual] = banamex.cards as [CreditAccount['cards'][0], CreditAccount['cards'][0]];
const account = (changes: object) => ({ ...banamex, ...changes }) as CreditAccount;
const both = [account({}), banorte as CreditAccount];
const list = (changes: Partial<CreditAccountList>): CreditAccountList => ({
  today: '2026-12-23',
  accounts: both,
  ...changes,
});
const written = { ...EMPTY_PURCHASE, amount: '142.5', merchant: ' Café Ejemplo ' };

describe('the form of a purchase', () => {
  it('offers each card, and the account alone only in Banorte', () => {
    expect(paymentOptions(both)).toEqual([
      { value: `${banamex.id}/${physical.id}`, label: 'Clásica · Física ••\u00A0111', spoken: 'Clásica, Física, terminación 1 1 1' },
      { value: `${banamex.id}/${virtual.id}`, label: 'Clásica · Virtual ••\u00A0222', spoken: 'Clásica, Virtual, terminación 2 2 2' },
      { value: banorte.id, label: 'Oro' },
    ]);
  });

  it('leaves the inactive cards for the end and the archived accounts out', () => {
    const replaced = account({ cards: [{ ...physical, active: false }, virtual] });
    expect(paymentOptions([replaced, banorte as CreditAccount]).map(({ label }) => label)).toEqual([
      'Clásica · Virtual ••\u00A0222',
      'Oro',
      'Clásica · Física ••\u00A0111 (desactivada)',
    ]);
    expect(paymentOptions([account({ archived: true })])).toEqual([]);
  });

  it('starts with the last one used', () => {
    const lastUsed = { accountId: banamex.id, cardId: virtual.id };
    expect(usualPayment(list({ lastUsed }))).toBe(`${banamex.id}/${virtual.id}`);
    expect(usualPayment(list({ lastUsed: { accountId: banorte.id } }))).toBe(banorte.id);
    expect(usualPayment(list({}))).toBe(`${banamex.id}/${physical.id}`);
  });

  it('never starts with an inactive card', () => {
    const lastUsed = { accountId: banamex.id, cardId: physical.id };
    const replaced = account({ cards: [{ ...physical, active: false }, virtual] });
    expect(usualPayment(list({ accounts: [banorte as CreditAccount, replaced], lastUsed }))).toBe(
      `${banamex.id}/${virtual.id}`,
    );
    const none = account({ cards: [{ ...physical, active: false }] });
    expect(usualPayment(list({ accounts: [none], lastUsed }))).toBeNull();
  });

  it('needs an amount and a merchant', () => {
    expect(validate(EMPTY_PURCHASE)).toEqual({
      amount: 'Escribe un monto de 0.01 a 9,999,999.99.',
      merchant: 'Escribe dónde compraste.',
    });
    expect(validate(written)).toEqual({});
    expect(validate({ ...written, amount: '10,000,000' }).amount).toBeTruthy();
  });

  it('does not accept a card number as the merchant', () => {
    expect(validate({ ...written, merchant: 'Pago 4000 0000 0000 0002' }).merchant).toBe(MERCHANT_NOT_ALLOWED);
    expect(validate({ ...written, merchant: 'Tienda 24 sucursal 118' })).toEqual({});
  });

  it('sends only what was chosen', () => {
    expect(toRequest(written, banorte.id, '2026-12-22', 'r', { type: 'PURCHASE' })).toEqual({
      requestId: 'r',
      type: 'PURCHASE',
      accountId: banorte.id,
      amount: '142.50',
      merchant: 'Café Ejemplo',
      date: '2026-12-22',
    });
    expect(
      toRequest({ ...written, amount: '$12,5', category: 'RESTAURANTS' }, `${banamex.id}/${virtual.id}`, '2026-12-22', 'r', { type: 'PURCHASE' }),
    ).toMatchObject({ accountId: banamex.id, cardId: virtual.id, amount: '12.50', category: 'RESTAURANTS' });
  });
});
