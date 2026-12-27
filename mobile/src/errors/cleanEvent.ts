import type { ErrorEvent, StackFrame } from '@sentry/react-native';

const NAME = /^[A-Za-z_$][\w$]{0,99}$/;
const CODE_NAME = /^[\w$.<>[\]# ]{1,100}$/;
const CODE_FILE = /^[\w@./()+-]+\.(?:[cm]?[jt]sx?|bundle|jsbundle|hbc)$/;

/**
 * Copies only what the privacy notice allows: the types of the error, where it happened in the code, the
 * version and technical data. Never the message, which could quote what the person wrote.
 */
export function cleanEvent(event: ErrorEvent): ErrorEvent {
  return {
    type: undefined,
    event_id: event.event_id,
    timestamp: event.timestamp,
    platform: 'javascript',
    level: event.level,
    release: event.release,
    environment: event.environment,
    exception: {
      values: event.exception?.values?.map(({ type, stacktrace }) => ({
        type: type && NAME.test(type) ? type : 'Error',
        // Lines of a message can look like a frame, but they do not name a file of the code.
        stacktrace: { frames: stacktrace?.frames?.map(cleanFrame).filter(({ filename }) => filename) },
      })),
    },
  };
}

function cleanFrame({ filename, function: name, lineno, colno, in_app }: StackFrame): StackFrame {
  return {
    filename: cleanPath(filename),
    function: name && CODE_NAME.test(name) ? name : undefined,
    lineno,
    colno,
    in_app,
  };
}

/** In Expo Go the paths hold the local address of the computer, or the name of its user. */
function cleanPath(path = ''): string | undefined {
  const file = path.split(/[?&]/)[0].replace(/\/+$/, '');
  const library = file.lastIndexOf('/node_modules/');
  const start = library >= 0 ? library : file.lastIndexOf('/src/');
  const relative = file.slice((start >= 0 ? start : file.lastIndexOf('/')) + 1);
  return CODE_FILE.test(relative) ? relative : undefined;
}
