// Compiling the real one takes seconds. Only src/errorReports.test.tsx loads it.
export const init = jest.fn();
export const captureException = jest.fn();
export const getClient = jest.fn();
export const reactNativeErrorHandlersIntegration = jest.fn();
export const debugSymbolicatorIntegration = jest.fn();
