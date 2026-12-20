/** Provisional values until the mockups arrive in docs/design. */
export const colors = {
  background: '#F5F7FA',
  surface: '#FFFFFF',
  text: '#17212B',
  textMuted: '#52606D',
  primary: '#1D4ED8',
  primaryPressed: '#1E40AF',
  onPrimary: '#FFFFFF',
  success: '#166534',
  /** For alerts only, always with text or an icon. */
  danger: '#B42318',
} as const;

export const spacing = { small: 8, medium: 16, large: 24 } as const;

export const fontSize = { body: 16, heading: 20, title: 28 } as const;

export const radius = 12;

export const minTouchTarget = 48;
