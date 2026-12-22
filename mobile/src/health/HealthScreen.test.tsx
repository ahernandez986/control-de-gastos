import { act, fireEvent, render, screen } from '@testing-library/react-native';

import App from '../App';
import { getBaseUrl } from '../api/baseUrl';
import { checkHealth, type HealthResult } from '../api/checkHealth';

jest.mock('react-native-safe-area-context', () => jest.requireActual('react-native-safe-area-context/jest/mock').default);
jest.mock('expo-font', () => ({ useFonts: () => [true, null] }));
jest.mock('../api/baseUrl');
jest.mock('../api/checkHealth');

const mockCheck = jest.mocked(checkHealth);

describe('HealthScreen', () => {
  beforeEach(() => {
    jest.mocked(getBaseUrl).mockReturnValue('https://api.example.com');
    mockCheck.mockReset();
  });

  it('shows progress, explains a slow start and then the result', async () => {
    jest.useFakeTimers();
    try {
      let finish: (result: HealthResult) => void = () => {};
      mockCheck.mockReturnValue(new Promise((resolve) => (finish = resolve)));
      await render(<App />);
      expect(screen.getByText('Conectando con el servidor…')).toBeTruthy();
      expect(screen.getByLabelText('Cargando')).toBeTruthy();
      expect(screen.queryByRole('button')).toBeNull();

      await act(async () => jest.advanceTimersByTime(5_000));
      expect(screen.getByText('El servidor está iniciando…')).toBeTruthy();

      await act(async () => finish('available'));
      expect(screen.getByText('Servidor disponible')).toBeTruthy();
      expect(screen.queryByLabelText('Cargando')).toBeNull();
    } finally {
      jest.useRealTimers();
    }
  });

  it.each([
    ['unavailable', 'Servidor no disponible'],
    ['unreachable', 'Sin conexión con el servidor'],
  ] as const)('shows the %s error and recovers when retrying', async (result, title) => {
    let finish: (result: HealthResult) => void = () => {};
    mockCheck.mockResolvedValueOnce(result).mockReturnValueOnce(new Promise((resolve) => (finish = resolve)));
    await render(<App />);
    expect(await screen.findByText(title)).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Reintentar' }));
    expect(screen.getByText('Conectando con el servidor…')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();

    await act(async () => finish('available'));
    expect(screen.getByText('Servidor disponible')).toBeTruthy();
    expect(mockCheck).toHaveBeenCalledTimes(2);
  });

  it('explains a missing address without sending requests', async () => {
    jest.mocked(getBaseUrl).mockReturnValue(null);
    await render(<App />);

    expect(screen.getByText('Falta configurar el servidor')).toBeTruthy();
    expect(mockCheck).not.toHaveBeenCalled();
  });

  it('cancels the request when the screen closes', async () => {
    mockCheck.mockReturnValue(new Promise(() => {}));
    const { unmount } = await render(<App />);
    const signal = mockCheck.mock.calls[0]?.[1];

    await unmount();

    expect(signal?.aborted).toBe(true);
  });
});
