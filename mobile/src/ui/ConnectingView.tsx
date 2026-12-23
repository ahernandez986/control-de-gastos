import { StatusView } from './StatusView';
import { useSlow } from './useSlow';

/** Shown while the server wakes up, which takes about a minute in the free hosting. */
export function ConnectingView() {
  return useSlow(true) ? (
    <StatusView detail="Puede tardar cerca de un minuto. No cierres la app." title="El servidor está iniciando…" />
  ) : (
    <StatusView detail="Esto suele tardar unos segundos." title="Conectando con el servidor…" />
  );
}
