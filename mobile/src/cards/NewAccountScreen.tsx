import CreditCard from 'lucide-react-native/icons/credit-card';
import { useCallback, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import type { CreditAccountPreview } from '../api/generated';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import type { Message } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { DangerTextButton } from '../ui/DangerTextButton';
import { DatePicker } from '../ui/DatePicker';
import { addDays, calendarDate } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { TextField } from '../ui/TextField';
import { announce, useAnnouncement } from '../ui/useAnnouncement';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { AccountFields } from './AccountFields';
import { ENDING_DIGITS, MAX_CARDS, newCard, withBank, type AccountForm, type CardForm, type FormErrors } from './accountForm';
import { BANKS, CARD_TYPES, options } from './labels';
import { CALENDAR_UNKNOWN } from './PeriodDates';
import { useNewAccount } from './useNewAccount';

export function NewAccountScreen({ session, onDone }: { session: Session; onDone: () => void }) {
  const onSaved = useCallback(() => {
    announce('Tu cuenta se guardó.');
    onDone();
  }, [onDone]);
  const { form, change, errors, step, message, saving, next, retry, backToForm, save } = useNewAccount(session, onSaved);

  switch (step.name) {
    case 'form':
      return (
        <FormScreen message={message} onBack={onDone}>
          <Form errors={errors} form={form} onChange={change} onNext={next} />
        </FormScreen>
      );
    case 'connecting':
      return (
        <Screen>
          <DemoBanner />
          <ConnectingView>
            <Button kind="secondary" label="Cancelar" onPress={backToForm} />
          </ConnectingView>
        </Screen>
      );
    case 'failed':
      return (
        <Screen>
          <DemoBanner />
          <StatusView tone="danger" {...CONNECTION_MESSAGES[step.reason]}>
            <Button label="Reintentar" onPress={() => void retry()} />
            <Button kind="secondary" label="Regresar a los datos" onPress={backToForm} />
          </StatusView>
        </Screen>
      );
    case 'start':
      return (
        <StartStep
          // With other dates, nothing stays chosen.
          key={step.preview.today + step.preview.earliestStart}
          message={message}
          onBack={backToForm}
          onSave={(startsOn) => void save(startsOn)}
          preview={step.preview}
          saving={saving}
        />
      );
    case 'alreadyCreated':
      return (
        <Screen>
          <DemoBanner />
          <StatusView
            detail="Un intento anterior sí llegó, con los datos que tenía en ese momento. Revísala en Tarjetas."
            icon={CreditCard}
            title="Esta cuenta ya se había guardado"
          >
            <Button label="Ver mis tarjetas" onPress={onDone} />
          </StatusView>
        </Screen>
      );
  }
}

interface FormProps {
  form: AccountForm;
  errors: FormErrors;
  onChange: (form: AccountForm) => void;
  onNext: () => void;
}

function Form({ form, errors, onChange, onNext }: FormProps) {
  const demo = useDemo();
  const change = (changes: Partial<AccountForm>) => onChange({ ...form, ...changes });

  return (
    <>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Nueva cuenta
        </Text>
        <Text style={styles.lead}>Nunca te pediremos el número completo, el CVV ni la vigencia.</Text>
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      <Card>
        <View style={styles.fields}>
          <Choice
            label="Banco"
            onChange={(bank) => onChange(withBank(form, bank))}
            options={options(BANKS)}
            value={form.bank}
          />
          <AccountFields errors={errors} form={form} onChange={onChange} />
        </View>
      </Card>
      <Cards errors={errors} form={form} onChange={(cards) => change({ cards })} />
      <Button label="Continuar" onPress={onNext} />
    </>
  );
}

interface CardsProps {
  form: AccountForm;
  errors: FormErrors;
  onChange: (cards: CardForm[]) => void;
}

function Cards({ form: { bank, cards }, errors, onChange }: CardsProps) {
  const optional = bank === 'BANORTE';
  const digits = ENDING_DIGITS[bank];
  const update = (index: number, changes: Partial<CardForm>) =>
    onChange(cards.map((card, position) => (position === index ? { ...card, ...changes } : card)));
  // The fields appear or go away before the button that has the focus of VoiceOver.
  const add = () => {
    onChange([...cards, newCard(Math.max(-1, ...cards.map(({ key }) => key)) + 1)]);
    announce(`Se agregó la tarjeta ${cards.length + 1}.`);
  };
  const remove = (index: number) => {
    onChange(cards.filter((_, position) => position !== index));
    announce(`Se quitó la tarjeta ${index + 1}.`);
  };

  return (
    <Card title={optional ? 'Tarjetas (opcional)' : 'Tarjetas'}>
      <View style={styles.fields}>
        <Text style={styles.lead}>
          {optional
            ? 'Solo te sirven para reconocerlas: Banorte no dice con qué tarjeta compraste.'
            : 'Agrega la física, la virtual y las adicionales que comparten el corte.'}
        </Text>
        {cards.map((card, index) => (
          <View key={card.key} style={[styles.fields, index > 0 && cardDivider]}>
            <TextField
              error={errors[`card-${card.key}`]}
              hint={optional ? 'Los últimos 4 dígitos.' : 'Los 3 dígitos que aparecen en las notificaciones.'}
              keyboardType="number-pad"
              label={`Terminación de la tarjeta ${index + 1}`}
              maxLength={digits}
              onChangeText={(ending) => update(index, { ending })}
              value={card.ending}
            />
            <Choice
              label="Tipo"
              onChange={(type) => update(index, { type })}
              options={options(CARD_TYPES)}
              spokenLabel={`Tipo de la tarjeta ${index + 1}`}
              value={card.type}
            />
            {(optional || cards.length > 1) && (
              <DangerTextButton
                label={`Quitar la tarjeta ${index + 1}`}
                onPress={() => remove(index)}
              />
            )}
          </View>
        ))}
        {cards.length < MAX_CARDS && (
          <Button
            compact
            kind="secondary"
            label={cards.length === 0 ? 'Agregar una tarjeta' : 'Agregar otra tarjeta'}
            onPress={add}
          />
        )}
      </View>
    </Card>
  );
}

interface StartProps {
  preview: CreditAccountPreview;
  message: Message | null;
  saving: boolean;
  onBack: () => void;
  onSave: (startsOn: string) => void;
}

const OTHER = 'other';

const TITLE = '¿Desde cuándo cuenta?';

function StartStep({ preview, message, saving, onBack, onSave }: StartProps) {
  const { today, earliestStart, cutoff, paymentDue, calendarKnown } = preview;
  const [choice, setChoice] = useState<string | null>(null);
  const [otherDate, setOtherDate] = useState(() => addDays(earliestStart, 1));
  const slow = useSlow(saving);
  useAnnouncement(TITLE);
  // Between both, which have their own option.
  const first = addDays(earliestStart, 1);
  const last = addDays(today, -1);
  const startsOn = choice === OTHER ? otherDate : choice;
  // The day after a cutoff, both are the same.
  const starts = [
    { value: earliestStart, label: `Desde el inicio del corte (${calendarDate(earliestStart)})` },
    ...(earliestStart === today ? [] : [{ value: today, label: `Desde hoy (${calendarDate(today)})` }]),
    ...(first <= last ? [{ value: OTHER, label: 'Otra fecha' }] : []),
  ];

  return (
    <FormScreen message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} busy={saving} onBack={onBack}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          {TITLE}
        </Text>
        <Text style={styles.lead}>
          Las compras anteriores a hoy las registras tú. La app no las trae del banco.
        </Text>
      </View>
      <Card title="Tu corte actual">
        <View style={styles.fields}>
          <Text style={styles.date}>Corte estimado: {calendarDate(cutoff)}</Text>
          <Text style={styles.date}>Pago estimado: {calendarDate(paymentDue)}</Text>
          <Text style={styles.lead}>Son estimadas. Confírmalas con tu estado de cuenta.</Text>
          {!calendarKnown && <Text style={styles.lead}>{CALENDAR_UNKNOWN}</Text>}
        </View>
      </Card>
      <Choice
        disabled={saving}
        label="Contar mis gastos"
        onChange={setChoice}
        options={starts}
        stacked
        value={choice}
      />
      {choice === OTHER && (
        <Card>
          <View style={styles.fields}>
            <Text style={styles.date}>Desde el {calendarDate(otherDate)}</Text>
            <DatePicker
              disabled={saving}
              first={first}
              label="Desde cuándo cuenta"
              last={last}
              onChange={setOtherDate}
              value={otherDate}
            />
          </View>
        </Card>
      )}
      {startsOn !== null && startsOn !== earliestStart && (
        <Text style={styles.lead}>Tu primer corte será parcial: no coincidirá con el total del banco.</Text>
      )}
      <Button
        disabled={startsOn === null || saving}
        label={saving ? 'Guardando…' : 'Guardar cuenta'}
        onPress={() => startsOn && onSave(startsOn)}
      />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
  date: { ...typography.bodyStrong, color: colors.text },
});
