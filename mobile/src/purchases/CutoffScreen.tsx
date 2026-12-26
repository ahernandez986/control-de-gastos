import CalendarX from 'lucide-react-native/icons/calendar-x';
import { useEffect } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import type { CutoffChange, Transaction, TransactionPeriod } from '../api/generated';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { DatePicker } from '../ui/DatePicker';
import { addDays, calendarDate, dateRange } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { announce } from '../ui/useAnnouncement';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { useCutoff } from './useCutoff';

interface Props {
  session: Session;
  accountId: string;
  period: number;
  onDone: () => void;
}

/** Confirms the real cutoff of a closed period, corrects it or goes back to the estimated one. */
export function CutoffScreen({ session, accountId, period, onDone }: Props) {
  const { state, message, chosen, choose, saving, uncertain, retry, save } = useCutoff(session, accountId, period);
  const slow = useSlow(saving);

  if (state.name === 'done') {
    return <Result change={state.change} onDone={onDone} period={state.period} />;
  }
  if (state.name !== 'ready') {
    return (
      <Screen>
        <DemoBanner />
        {state.name === 'gone' ? (
          <StatusView
            detail="La cuenta se eliminó o sus fechas cambiaron en otro dispositivo."
            icon={CalendarX}
            title="Este corte ya no existe"
          >
            <Button label="Regresar" onPress={onDone} />
          </StatusView>
        ) : state.name === 'failed' ? (
          <StatusView tone="danger" {...CONNECTION_MESSAGES[state.reason]}>
            <Button label="Reintentar" onPress={retry} />
            <Button kind="secondary" label="Regresar" onPress={onDone} />
          </StatusView>
        ) : (
          <ConnectingView>
            <Button kind="secondary" label="Cancelar" onPress={onDone} />
          </ConnectingView>
        )}
      </Screen>
    );
  }

  const { account, today, period: current } = state;
  const { start, confirmed, open } = current;
  const cutoff = chosen ?? current.cutoff;
  const unchanged = confirmed && cutoff === current.cutoff && !uncertain;
  const leave = () =>
    uncertain
      ? confirm('No sabemos si se guardó', 'Si sales, revisa las fechas de este corte en Movimientos.', 'Salir', onDone)
      : onDone();

  return (
    <FormScreen busy={saving} message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} onBack={leave}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          {confirmed ? 'Corregir corte' : 'Confirmar corte'}
        </Text>
        <Text style={styles.lead}>
          {account.alias} · {dateRange(start, current.cutoff)}
          {confirmed ? '' : ', fecha estimada'}
        </Text>
        {!open && <Text style={styles.lead}>Busca la fecha de corte en tu estado de cuenta.</Text>}
      </View>
      {open ? (
        <Text style={styles.lead}>Este corte sigue abierto. Podrás confirmarlo cuando termine.</Text>
      ) : (
        <>
          <Card>
            <DatePicker
              disabled={saving}
              first={start}
              label="Fecha de corte"
              // The statement arrives after the cutoff.
              last={addDays(today, -1)}
              onChange={choose}
              value={cutoff}
            />
            <Text style={[styles.value, styles.chosen]}>Fecha de corte: {calendarDate(cutoff)}</Text>
          </Card>
          <Button
            disabled={saving || unchanged}
            label={saving ? 'Guardando…' : 'Guardar corte'}
            onPress={() => void save(cutoff)}
          />
          {confirmed && (
            <Button
              disabled={saving}
              kind="secondary"
              label="Volver a la fecha estimada"
              onPress={() => void save(null)}
            />
          )}
        </>
      )}
    </FormScreen>
  );
}

/** Which total changed, from the period that the person is correcting. */
function pathOf(from: number, to: number, corrected: number): string {
  if (to === corrected) {
    return 'Pasó a este corte';
  }
  if (from === corrected && Math.abs(to - from) === 1) {
    return to > from ? 'Pasó de este corte al siguiente' : 'Pasó de este corte al anterior';
  }
  return to > from ? 'Pasó a un corte posterior' : 'Pasó a un corte anterior';
}

function placeOf(period: number, corrected: number): string {
  if (period === corrected) {
    return 'Sigue en este corte';
  }
  return period === corrected + 1 ? 'Sigue en el corte siguiente' : 'Sigue en otro corte. Ábrela para regresarla';
}

interface ResultProps {
  period: TransactionPeriod;
  /** Null if its answer was lost. */
  change: CutoffChange | null;
  onDone: () => void;
}

function Result({ period, change, onDone }: ResultProps) {
  const title = period.confirmed ? 'Corte confirmado' : 'Corte con fecha estimada';
  const count = change?.changedCount ?? 0;
  const summary =
    change === null
      ? 'Tu cambio sí se guardó. Revisa en Movimientos si algún movimiento cambió de corte.'
      : count === 0
        ? 'Ningún movimiento cambió de corte.'
        : count === 1
          ? '1 movimiento cambió de corte.'
          : `${count} movimientos cambiaron de corte.`;
  useEffect(() => announce(`${title}. ${summary}`), [summary, title]);
  return (
    <FormScreen message={null} onBack={onDone}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          {title}
        </Text>
        <Text style={styles.lead}>{dateRange(period.start, period.cutoff)}</Text>
        <Text style={styles.lead}>{summary}</Text>
      </View>
      {change && count > 0 && (
        <Card title="Cambiaron de corte">
          {change.changed.map(({ transaction, previousPeriodNumber }, index) => (
            <Row
              detail={pathOf(previousPeriodNumber, transaction.periodNumber, period.number)}
              divided={index > 0}
              key={transaction.id}
              transaction={transaction}
            />
          ))}
          {count > change.changed.length && (
            <Text style={[styles.note, cardDivider]}>
              Mostramos los {change.changed.length} más recientes de {count}.
            </Text>
          )}
        </Card>
      )}
      {change && change.movedByHand.length > 0 && (
        <Card title="Movidas a mano">
          {change.movedByHand.map((transaction, index) => (
            <Row
              detail={placeOf(transaction.periodNumber, period.number)}
              divided={index > 0}
              key={transaction.id}
              transaction={transaction}
            />
          ))}
        </Card>
      )}
      {period.confirmed && (
        <Text style={styles.lead}>
          Si tu banco cobró en el siguiente corte una compra de los últimos días, ábrela en Movimientos para moverla.
        </Text>
      )}
      <Button label="Listo" onPress={onDone} />
    </FormScreen>
  );
}

function Row({ transaction, detail, divided }: { transaction: Transaction; detail: string; divided: boolean }) {
  const largeText = useLargeText();
  const { type, merchant, amount, date } = transaction;
  const refund = type === 'REFUND';
  return (
    <View
      accessibilityLabel={`${merchant}, ${refund ? 'devolución de ' : ''}${pesos(amount)}, ${calendarDate(date)}. ${detail}`}
      accessible
      style={[styles.row, largeText && styles.stacked, divided && cardDivider]}
    >
      <View style={!largeText && styles.rowText}>
        <Text style={styles.value}>{merchant}</Text>
        <Text style={styles.detail}>{calendarDate(date)}</Text>
        <Text style={styles.detail}>{detail}</Text>
      </View>
      <Text style={[styles.value, styles.figures]}>{pesos(refund ? `-${amount}` : amount)}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  chosen: { paddingVertical: spacing.compact },
  row: { alignItems: 'center', flexDirection: 'row', gap: spacing.small, paddingVertical: spacing.compact },
  stacked: { alignItems: 'flex-start', flexDirection: 'column' },
  rowText: { flex: 1 },
  value: { ...typography.bodyStrong, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  note: { ...typography.small, color: colors.textMuted, paddingVertical: spacing.compact },
  figures: { fontVariant: ['tabular-nums'] },
});
