import { useCallback, useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { callApi } from '../api/callApi';
import {
  archiveCreditAccount,
  deleteCreditAccount,
  previewCreditAccountChanges,
  updateCreditAccount,
  type CreditAccount,
  type StatementPeriod,
} from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import type { Message } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { confirm } from '../ui/confirm';
import { DangerTextButton } from '../ui/DangerTextButton';
import { calendarDate } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { announce, useAnnouncement } from '../ui/useAnnouncement';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { AccountFields } from './AccountFields';
import { formOf, hasValues, remainingErrors, toChanges, validate, type FormErrors } from './accountForm';
import { AccountStatus } from './AccountStatus';
import { CALENDAR_UNKNOWN } from './CardsScreen';
import { BANKS } from './labels';
import { useAccountChange, type Change } from './useAccountChange';

interface Props {
  session: Session;
  accountId: string;
  onDone: () => void;
}

export function EditAccountScreen({ session, accountId, onDone }: Props) {
  const onSaved = useCallback(
    (text: string) => {
      announce(text);
      onDone();
    },
    [onDone],
  );
  const { state, message, setMessage, saving, change, retry } = useAccountChange(session, accountId, onSaved);

  if (state.name !== 'ready') {
    return <AccountStatus onDone={onDone} onRetry={retry} state={state} />;
  }
  const props = { account: state.account, change, message, onDone, saving, session };
  return state.account.archived ? (
    <ArchivedAccount {...props} />
  ) : (
    // With other values, the form starts again.
    <EditForm {...props} key={state.account.version} setMessage={setMessage} />
  );
}

interface AccountProps {
  session: Session;
  account: CreditAccount;
  message: Message | null;
  saving: boolean;
  change: (change: Change, savedText: string) => Promise<void>;
  onDone: () => void;
}

const waitingMessage = (message: Message | null, slow: boolean) => message ?? (slow ? { text: SLOW_MESSAGE } : null);

function EditForm(props: AccountProps & { setMessage: (message: Message | null) => void }) {
  const { session, account, message, saving, change, onDone, setMessage } = props;
  const { client } = session;
  const demo = useDemo();
  const [form, setForm] = useState(() => formOf(account));
  const [errors, setErrors] = useState<FormErrors>({});
  const [period, setPeriod] = useState<StatementPeriod | null>(null);
  const [asking, setAsking] = useState(false);
  const busy = useRef(false);
  const slow = useSlow(saving || asking);

  const save = () => {
    const body = toChanges(form, account.version);
    const path = { accountId: account.id };
    void change(
      {
        send: (signal) => updateCreditAccount({ client, path, body, signal }),
        isDone: (current) => current !== undefined && hasValues(current, body),
      },
      'Guardamos los cambios de tu cuenta.',
    );
  };

  const next = async () => {
    const found = validate(form);
    setErrors(found);
    const first = Object.values(found)[0];
    // The field may be out of view.
    setMessage(first ? { text: `Revisa los datos marcados. ${first}`, failed: true } : null);
    if (first || busy.current) {
      return;
    }
    const { cutoffDay, paymentDays } = toChanges(form, account.version);
    if (cutoffDay === account.cutoffDay && paymentDays === account.paymentDays) {
      save();
      return;
    }
    busy.current = true;
    setAsking(true);
    const path = { accountId: account.id };
    const body = { cutoffDay, paymentDays };
    const result = await callApi(
      (signal) => previewCreditAccountChanges({ client, path, body, signal }),
      SESSION_TIMEOUT_MS,
    );
    busy.current = false;
    setAsking(false);
    if (result.kind === 'ok') {
      setPeriod(result.data);
    } else {
      setMessage({ text: 'No pudimos calcular tus fechas nuevas. Tu cambio no se guardó. Inténtalo de nuevo.', failed: true });
    }
  };

  if (period) {
    return (
      <DatesStep
        account={account}
        message={waitingMessage(message, slow)}
        onBack={() => {
          setMessage(null);
          setPeriod(null);
        }}
        onSave={save}
        period={period}
        saving={saving}
      />
    );
  }
  const waiting = saving || asking;
  return (
    <FormScreen busy={waiting} message={waitingMessage(message, slow)} onBack={onDone}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Editar cuenta
        </Text>
        <Text style={styles.lead}>
          {BANKS[account.bank]}. Cuenta tus gastos desde el {calendarDate(account.startsOn)}. El banco y esa fecha no se
          pueden cambiar.
        </Text>
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      <Card>
        <View pointerEvents={waiting ? 'none' : 'auto'} style={styles.fields}>
          <AccountFields
            errors={errors}
            form={form}
            onChange={(changed) => {
              setErrors(remainingErrors(errors, form, changed));
              setMessage(null);
              setForm(changed);
            }}
          />
        </View>
      </Card>
      <Button disabled={waiting} label={waiting ? 'Guardando…' : 'Guardar cambios'} onPress={() => void next()} />
      <Button
        disabled={waiting}
        kind="secondary"
        label="Archivar cuenta"
        onPress={() =>
          confirm(
            '¿Archivar esta cuenta?',
            'Conserva su historial y puedes restaurarla cuando quieras.',
            'Archivar',
            () => void change(archiving(props, true), 'Archivamos tu cuenta.'),
          )
        }
      />
      <DeleteAccount {...props} disabled={waiting} />
    </FormScreen>
  );
}

const archiving = ({ session: { client }, account }: AccountProps, archived: boolean): Change => ({
  send: (signal) =>
    archiveCreditAccount({
      client,
      path: { accountId: account.id },
      body: { version: account.version, archived },
      signal,
    }),
  isDone: (current) => current?.archived === archived,
});

function DeleteAccount({ session: { client }, account, change, disabled }: AccountProps & { disabled: boolean }) {
  if (account.hasTransactions) {
    return null;
  }
  const path = { accountId: account.id };
  const query = { version: account.version };
  const deletion: Change = {
    send: async (signal) => {
      const { error, response } = await deleteCreditAccount({ client, path, query, signal });
      // It answers without a body.
      return { data: true, error, response };
    },
    isDone: (current) => current === undefined,
  };
  return (
    <DangerTextButton
      disabled={disabled}
      label="Eliminar cuenta"
      onPress={() =>
        confirm(
          '¿Eliminar esta cuenta?',
          'Se borra con sus tarjetas y no se puede deshacer.',
          'Eliminar',
          () => void change(deletion, 'Eliminamos tu cuenta.'),
          true,
        )
      }
    />
  );
}

function ArchivedAccount(props: AccountProps) {
  const { account, message, saving, change, onDone } = props;
  const slow = useSlow(saving);
  return (
    <FormScreen busy={saving} message={waitingMessage(message, slow)} onBack={onDone}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          {account.alias}
        </Text>
        <Text style={styles.lead}>
          Esta cuenta de {BANKS[account.bank]} está archivada. Conserva sus datos; restáurala para volver a usarla.
        </Text>
      </View>
      <Button
        disabled={saving}
        label={saving ? 'Guardando…' : 'Restaurar cuenta'}
        onPress={() => void change(archiving(props, false), 'Restauramos tu cuenta.')}
      />
      <DeleteAccount {...props} disabled={saving} />
    </FormScreen>
  );
}

interface DatesProps {
  account: CreditAccount;
  period: StatementPeriod;
  message: Message | null;
  saving: boolean;
  onBack: () => void;
  onSave: () => void;
}

const DATES = 'Tus fechas nuevas';

function DatesStep({ account: { currentPeriod: old }, period, message, saving, onBack, onSave }: DatesProps) {
  const cutoff = calendarDate(period.cutoff);
  // The old period may have closed while the form was open.
  const moved = old.number === period.number && old.cutoff !== period.cutoff;
  const text = moved
    ? `Tu corte actual pasa del ${calendarDate(old.cutoff)} al ${cutoff}.`
    : `Tu corte actual es el ${cutoff}.`;
  useAnnouncement(`${DATES}. ${text}`);
  return (
    <FormScreen busy={saving} message={message} onBack={onBack}>
      <Text accessibilityRole="header" style={styles.title}>
        {DATES}
      </Text>
      <Card>
        <View style={styles.fields}>
          <Text style={styles.strong}>{text}</Text>
          <Text style={styles.strong}>Pago estimado: {calendarDate(period.paymentDue)}</Text>
          <Text style={styles.lead}>Los cortes anteriores no cambian.</Text>
          <Text style={styles.lead}>Son estimadas. Confírmalas con tu estado de cuenta.</Text>
          {!period.calendarKnown && <Text style={styles.lead}>{CALENDAR_UNKNOWN}</Text>}
        </View>
      </Card>
      <Button disabled={saving} label={saving ? 'Guardando…' : 'Guardar cambios'} onPress={onSave} />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
  strong: { ...typography.bodyStrong, color: colors.text },
});
