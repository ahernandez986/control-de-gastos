/** Amounts are text from the API, and never become a number. "15000.00" is shown as "$15,000.00". */
export const pesos = (amount: string): string => `$${amount.replace(/\B(?=(\d{3})+\.)/g, ',')}`;

/**
 * "$15,000" becomes "15000.00". Null if it is not an amount greater than zero, or has more digits before
 * the point.
 */
export function parseAmount(text: string, maxDigits: number): string | null {
  const written = text.trim().replace(/^\$\s*/, '');
  const match = /^(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?$/.exec(written);
  const whole = match?.[1]?.replace(/,/g, '').replace(/^0+(?=\d)/, '');
  if (!whole || whole.length > maxDigits) {
    return null;
  }
  const amount = `${whole}.${(match?.[2] ?? '').padEnd(2, '0')}`;
  return /[1-9]/.test(amount) ? amount : null;
}
