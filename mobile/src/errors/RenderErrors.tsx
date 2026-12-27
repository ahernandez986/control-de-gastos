import { Component, type ReactNode } from 'react';

import { reportError } from './errorReports';

/**
 * React Native does not pass the errors of a screen to the global handler, so they are reported here and
 * thrown again: the person sees the same as without it.
 */
export class RenderErrors extends Component<{ children: ReactNode }, { failure: { error: unknown } | null }> {
  override state: { failure: { error: unknown } | null } = { failure: null };

  static getDerivedStateFromError(error: unknown) {
    // Not in componentDidCatch, which does not run when the error is thrown again.
    reportError(error);
    return { failure: { error } };
  }

  override render() {
    if (this.state.failure) {
      throw this.state.failure.error;
    }
    return this.props.children;
  }
}
