import { useCallback, useState, type ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { addCard, deleteCard, updateCard, type CreditAccount, type CreditCard } from '../api/generated';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import type { Message } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { confirm } from '../ui/confirm';
import { DangerTextButton } from '../ui/DangerTextButton';
import { FormScreen } from '../ui/FormScreen';
import { TextField } from '../ui/TextField';
import { announce, useAnnouncement } from '../ui/useAnnouncement';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import {
  ALIAS_NOT_ALLOWED,
  detailsOf,
  EMPTY_CARD,
  ENDING_DIGITS,
  isLastActive,
  isSameCard,
  MAX_ALIAS,
  toCard,
  UNSAVED,
  validateCard,
  type CardDetails,
  type FormErrors,
} from './accountForm';
import { AccountStatus } from './AccountStatus';
import { CARD_TYPES, options, spokenEnding } from './labels';
import { useAccountChange, type Change } from './useAccountChange';

const EDIT = 'Editar tarjeta';

interface Props {
  session: Session;
  accountId: string;
  /** Undefined to add one. */
  cardId?: string;
  onDone: () => void;
}

export function CardScreen({ session, accountId, cardId, onDone }: Props) {
  const onSaved = useCallback(
    (text: string) => {
      announce(text);
      onDone();
    },
    [onDone],
  );
  const { state, message, setMessage, saving, change, retry } = useAccountChange(session, accountId, onSaved);
  const [replacing, setReplacing] = useState(false);

  if (state.name !== 'ready') {
    return <AccountStatus onDone={onDone} onRetry={retry} state={state} />;
  }
  const { account } = state;
  const card = account.cards.find(({ id }) => id === cardId);
  if (cardId && !card) {
    return <AccountStatus onDone={onDone} onRetry={retry} state={{ name: 'gone' }} what="tarjeta" />;
  }
  const props = { account, change, message, saving, session, setMessage };
  return card && !replacing ? (
    <EditCard {...props} card={card} key={account.version} onDone={onDone} onReplace={() => setReplacing(true)} />
  ) : (
    // What the person wrote stays if the account changed: it is not in the account yet.
    <AddCard
      {...props}
      onBack={() => {
        setMessage(null);
        if (card) {
          setReplacing(false);
          announce(EDIT);
        } else {
          onDone();
        }
      }}
      replaced={card}
    />
  );
}

interface CardProps {
  session: Session;
  account: CreditAccount;
  message: Message | null;
  setMessage: (message: Message | null) => void;
  saving: boolean;
  change: (change: Change, savedText: string, onNameRejected?: () => void) => Promise<void>;
}

/** The details, their errors and what VoiceOver and the banner say about them. */
function useDetails(initial: CardDetails, { account, setMessage }: CardProps, editing?: string) {
  const [details, setDetails] = useState(initial);
  const [errors, setErrors] = useState<FormErrors>({});
  return {
    details,
    errors,
    update: (changes: Partial<CardDetails>) => {
      setDetails({ ...details, ...changes });
      // What changed is checked again when the person saves.
      setErrors(Object.fromEntries(Object.entries(errors).filter(([field]) => !(field in changes))));
      setMessage(null);
    },
    rejectName: () => setErrors({ alias: ALIAS_NOT_ALLOWED }),
    isValid: () => {
      const found = validateCard(details, account, editing);
      setErrors(found);
      const first = Object.values(found)[0];
      setMessage(first ? { text: `Revisa los datos marcados. ${first}`, failed: true } : null);
      return !first;
    },
  };
}

function AddCard(props: CardProps & { replaced?: CreditCard; onBack: () => void }) {
  const { session, account, message, saving, change, replaced, onBack } = props;
  const { details, errors, update, isValid, rejectName } = useDetails(
    // The new one is usually of the same kind.
    replaced ? { ...detailsOf(replaced), ending: '' } : EMPTY_CARD,
    props,
  );
  const title = replaced ? `Reemplazar la terminación ${replaced.ending}` : 'Agregar tarjeta';
  const spokenTitle = replaced && `Reemplazar la ${spokenEnding(replaced.ending)}`;
  useAnnouncement(spokenTitle ?? null);

  const save = () => {
    if (!isValid()) {
      return;
    }
    const body = { version: account.version, ...toCard(details), ...(replaced && { replaces: replaced.id }) };
    void change(
      {
        send: (signal) => addCard({ client: session.client, path: { accountId: account.id }, body, signal }),
        isDone: (current) =>
          (current?.cards.some((card) => card.active && isSameCard(card, details)) ?? false) &&
          !current?.cards.some(({ id, active }) => active && id === replaced?.id),
      },
      replaced ? 'Reemplazamos tu tarjeta.' : 'Agregamos tu tarjeta.',
      rejectName,
    );
  };

  return (
    <CardForm
      account={account}
      details={details}
      errors={errors}
      lead={
        replaced
          ? 'La tarjeta anterior se desactiva y conserva su historial.'
          : `Comparte el corte de ${account.alias}.`
      }
      message={message}
      onBack={onBack}
      onChange={update}
      onSave={save}
      saveLabel={replaced ? 'Reemplazar tarjeta' : 'Agregar tarjeta'}
      saving={saving}
      spokenTitle={spokenTitle}
      title={title}
    />
  );
}

function EditCard(props: CardProps & { card: CreditCard; onReplace: () => void; onDone: () => void }) {
  const { session, account, message, setMessage, saving, change, card, onReplace, onDone } = props;
  const { client } = session;
  const { details: written, errors, update, isValid, rejectName } = useDetails(detailsOf(card), props, card.id);
  // Its first transaction can arrive while the person writes another ending.
  const details = card.hasTransactions ? { ...written, ending: card.ending } : written;
  const last = isLastActive(account, card);
  const path = { accountId: account.id, cardId: card.id };

  const send = (values: CardDetails, active: boolean, text: string) => {
    const body = { version: account.version, ...toCard(values), active };
    void change(
      {
        send: (signal) => updateCard({ client, path, body, signal }),
        isDone: (current) =>
          current?.cards.some(
            (found) => found.id === card.id && found.active === active && isSameCard(found, values),
          ) ?? false,
      },
      text,
      rejectName,
    );
  };
  const replace = () => {
    setMessage(null);
    onReplace();
  };
  const toggle = () =>
    send(detailsOf(card), !card.active, card.active ? 'Desactivamos tu tarjeta.' : 'Activamos tu tarjeta.');
  const deletion: Change = {
    send: (signal) => deleteCard({ client, path, query: { version: account.version }, signal }),
    isDone: (current) => !current?.cards.some(({ id }) => id === card.id),
  };

  return (
    <CardForm
      account={account}
      details={details}
      endingFixed={card.hasTransactions}
      errors={errors}
      lead={card.active ? undefined : 'Esta tarjeta está desactivada.'}
      message={message}
      onBack={onDone}
      onChange={update}
      onSave={() => isValid() && send(details, card.active, 'Guardamos los cambios de tu tarjeta.')}
      replaceable={card.active}
      saveLabel="Guardar cambios"
      saving={saving}
      title={EDIT}
    >
      {card.active && (
        <Button
          disabled={saving}
          kind="secondary"
          label="Reemplazar por otra tarjeta"
          onPress={() =>
            isSameCard(card, details) ? replace() : confirm('¿Reemplazar esta tarjeta?', UNSAVED, 'Continuar', replace)
          }
        />
      )}
      {last ? (
        <Text style={styles.lead}>Es la única tarjeta activa. Reemplázala o archiva la cuenta.</Text>
      ) : (
        <>
          <Button
            disabled={saving}
            kind="secondary"
            label={card.active ? 'Desactivar tarjeta' : 'Activar tarjeta'}
            onPress={() =>
              isSameCard(card, details)
                ? toggle()
                : confirm(
                    card.active ? '¿Desactivar esta tarjeta?' : '¿Activar esta tarjeta?',
                    UNSAVED,
                    'Continuar',
                    toggle,
                  )
            }
          />
          {!card.hasTransactions && (
            <DangerTextButton
              disabled={saving}
              label="Eliminar tarjeta"
              onPress={() =>
                confirm(
                  '¿Eliminar esta tarjeta?',
                  'No se puede deshacer.',
                  'Eliminar',
                  () => void change(deletion, 'Eliminamos tu tarjeta.'),
                  true,
                )
              }
            />
          )}
        </>
      )}
    </CardForm>
  );
}

interface CardFormProps {
  account: CreditAccount;
  title: string;
  spokenTitle?: string;
  lead?: string;
  details: CardDetails;
  errors: FormErrors;
  /** Its transactions keep the ending that they had. */
  endingFixed?: boolean;
  replaceable?: boolean;
  message: Message | null;
  saving: boolean;
  saveLabel: string;
  onChange: (changes: Partial<CardDetails>) => void;
  onSave: () => void;
  onBack: () => void;
  children?: ReactNode;
}

function CardForm(props: CardFormProps) {
  const {
    account,
    title,
    spokenTitle,
    lead,
    details,
    errors,
    endingFixed,
    replaceable,
    message,
    saving,
    saveLabel,
    children,
  } = props;
  const demo = useDemo();
  const slow = useSlow(saving);
  const replaceHint = replaceable ? ' Si el banco te dio otra, reemplázala.' : '';
  return (
    <FormScreen busy={saving} message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} onBack={props.onBack}>
      <View style={styles.heading}>
        <Text accessibilityLabel={spokenTitle} accessibilityRole="header" style={styles.title}>
          {title}
        </Text>
        {lead && <Text style={styles.lead}>{lead}</Text>}
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      <Card>
        <View pointerEvents={saving ? 'none' : 'auto'} style={styles.fields}>
          {endingFixed ? (
            <Text
              accessibilityLabel={`La ${spokenEnding(details.ending)} no se puede cambiar porque la tarjeta ya tiene movimientos.${replaceHint}`}
              style={styles.lead}
            >
              La terminación {details.ending} no se puede cambiar porque la tarjeta ya tiene movimientos.
              {replaceHint}
            </Text>
          ) : (
            <TextField
              error={errors.ending}
              hint={
                account.bank === 'BANORTE'
                  ? 'Los últimos 4 dígitos.'
                  : 'Los 3 dígitos que aparecen en las notificaciones.'
              }
              keyboardType="number-pad"
              label="Terminación de la tarjeta"
              maxLength={ENDING_DIGITS[account.bank]}
              onChangeText={(ending) => props.onChange({ ending })}
              value={details.ending}
            />
          )}
          <Choice
            disabled={saving}
            label="Tipo"
            onChange={(type) => props.onChange({ type })}
            options={options(CARD_TYPES)}
            value={details.type}
          />
          <TextField
            error={errors.alias}
            label="Nombre de la tarjeta (opcional)"
            maxLength={MAX_ALIAS}
            onChangeText={(alias) => props.onChange({ alias })}
            value={details.alias}
          />
        </View>
      </Card>
      <View style={styles.actions}>
        <Button disabled={saving} label={saving ? 'Guardando…' : saveLabel} onPress={props.onSave} />
        {children}
      </View>
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  actions: { gap: spacing.compact },
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
});
