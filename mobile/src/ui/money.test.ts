import { parseAmount, pesos } from './money';

describe('money', () => {
  it.each([
    ['142', '142.00'],
    ['142.5', '142.50'],
    [' $1,234.56 ', '1234.56'],
    ['$ 15', '15.00'],
    ['1,500', '1500.00'],
    ['007', '7.00'],
    ['0.01', '0.01'],
    ['9999999.99', '9999999.99'],
    ['10000000', null],
    ['0', null],
    ['0.00', null],
    ['-5', null],
    ['1.234', null],
    ['12,50', null],
    ['1,50,00', null],
    ['1.5.0', null],
    ['1e3', null],
    ['', null],
  ])('reads %p as %p', (text, amount) => expect(parseAmount(text, 7)).toBe(amount));

  it('separates the thousands', () => {
    expect(pesos('1234567.89')).toBe('$1,234,567.89');
    expect(pesos('150.00')).toBe('$150.00');
  });
});
