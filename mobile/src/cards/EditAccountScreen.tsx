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
import {
  ALIAS_NOT_ALLOWED,
  formOf,
  hasValues,
  remainingErrors,
  toChanges,
  UNSAVED,
  validate,
  type FormErrors,
} from './accountForm';
import { AccountStatus } from './AccountStatus';
import { ESTIMATED } from './CardsScreen';
import { BANKS } from './labels';
import { CALENDAR_UNKNOWN } from './PeriodDates';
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
    <EditForm {...props} key={state.account.version} onReload={retry} setMessage={setMessage} />
  );
}

interface AccountProps {
  session: Session;
  account: CreditAccount;
  message: Message | null;
  saving: boolean;
  change: (change: Change, savedText: string, onNameRejected?: () => void) => Promise<void>;
  onDone: () => void;
}

const EDIT = 'Editar cuenta';

const waitingMessage = (message: Message | null, slow: boolean) => message ?? (slow ? { text: SLOW_MESSAGE } : null);

interface EditProps extends AccountProps {
  setMessage: (message: Message | null) => void;
  onReload: () => void;
}

function EditForm(props: EditProps) {
  const { session, account, message, saving, change, onDone, setMessage, onReload } = props;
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
      () => {
        // The name is in the first step.
        setPeriod(null);
        setErrors({ alias: ALIAS_NOT_ALLOWED });
      },
    );
  };

  const goOn = async () => {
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
    } else if (result.kind === 'error' && result.status === 404) {
      onReload();
    } else {
      setMessage({
        text: 'No pudimos calcular tus fechas nuevas. Tu cambio no se guardó. Inténtalo de nuevo.',
        failed: true,
      });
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
          announce(EDIT);
        }}
        onSave={save}
        period={period}
        saving={saving}
      />
    );
  }
  const waiting = saving || asking;
  const changed = JSON.stringify(form) !== JSON.stringify(formOf(account));
  return (
    // Asking for the dates changes nothing, so the person can leave.
    <FormScreen busy={saving} message={waitingMessage(message, slow)} onBack={onDone}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          {EDIT}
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
            onChange={(next) => {
              setErrors(remainingErrors(errors, form, next));
              setMessage(null);
              setForm(next);
            }}
          />
        </View>
      </Card>
      <View style={styles.actions}>
        <Button
          disabled={waiting}
          label={asking ? 'Calculando fechas…' : saving ? 'Guardando…' : 'Guardar cambios'}
          onPress={() => void goOn()}
        />
        <Button
          disabled={waiting}
          kind="secondary"
          label="Archivar cuenta"
          onPress={() =>
            confirm(
              '¿Archivar esta cuenta?',
              `Conserva su historial y puedes restaurarla cuando quieras.${changed ? ` ${UNSAVED}` : ''}`,
              'Archivar',
              () => void change(archiving(props, true), 'Archivamos tu cuenta.'),
            )
          }
        />
        <DeleteAccount {...props} disabled={waiting} />
      </View>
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
  const due = calendarDate(period.paymentDue);
  const payment =
    old.number === period.number && old.paymentDue !== period.paymentDue
      ? `Tu pago estimado pasa del ${calendarDate(old.paymentDue)} al ${due}.`
      : `Pago estimado: ${due}`;
  useAnnouncement(`${DATES}. ${text} ${payment}`);
  return (
    <FormScreen busy={saving} message={message} onBack={onBack}>
      <Text accessibilityRole="header" style={styles.title}>
        {DATES}
      </Text>
      <Card>
        <View style={styles.fields}>
          <Text style={styles.strong}>{text}</Text>
          <Text style={styles.strong}>{payment}</Text>
          <Text style={styles.lead}>Los cortes anteriores no cambian.</Text>
          <Text style={styles.lead}>{ESTIMATED}</Text>
          {!period.calendarKnown && <Text style={styles.lead}>{CALENDAR_UNKNOWN}</Text>}
        </View>
      </Card>
      <Button disabled={saving} label={saving ? 'Guardando…' : 'Guardar cambios'} onPress={onSave} />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  actions: { gap: spacing.compact },
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
  strong: { ...typography.bodyStrong, color: colors.text },
});
