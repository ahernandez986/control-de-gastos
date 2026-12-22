import { render, screen } from '@testing-library/react-native';
import { useFonts } from 'expo-font';

import App from './App';
import { getBaseUrl } from './api/baseUrl';

jest.mock('react-native-safe-area-context', () => jest.requireActual('react-native-safe-area-context/jest/mock').default);
jest.mock('expo-font');
jest.mock('./api/baseUrl');

const TITLE = 'Control de Gastos';

describe('App', () => {
  beforeEach(() => jest.mocked(getBaseUrl).mockReturnValue(null));

  it('waits for the fonts before showing text', async () => {
    jest.mocked(useFonts).mockReturnValue([false, null]);
    const { rerender } = await render(<App />);
    expect(screen.queryByText(TITLE)).toBeNull();

    jest.mocked(useFonts).mockReturnValue([true, null]);
    await rerender(<App />);
    expect(screen.getByText(TITLE)).toBeTruthy();
  });

  it('opens with the system font if the fonts fail', async () => {
    jest.mocked(useFonts).mockReturnValue([false, new Error('font')]);
    await render(<App />);

    expect(screen.getByText(TITLE)).toBeTruthy();
  });
});
