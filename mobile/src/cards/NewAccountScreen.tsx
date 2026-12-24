import CreditCard from 'lucide-react-native/icons/credit-card';
import { useCallback, useState, type ReactNode } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CreditAccountPreview } from '../api/generated';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { BackButton } from '../ui/BackButton';
import { Banner, type Message } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { DangerTextButton } from '../ui/DangerTextButton';
import { calendarDate, datesBetween } from '../ui/dates';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { TextField } from '../ui/TextField';
import { announce } from '../ui/useAnnouncement';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { ENDING_DIGITS, MAX_ALIAS, MAX_CARDS, newCard, withBank, type AccountForm, type CardForm, type FormErrors } from './accountForm';
import { CALENDAR_UNKNOWN } from './CardsScreen';
import { BANKS, CARD_TYPES } from './labels';
import { useNewAccount } from './useNewAccount';

const options = <T extends string>(labels: Record<T, string>) =>
  (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }));

export function NewAccountScreen({ session, onDone }: { session: Session; onDone: () => void }) {
  const onSaved = useCallback(() => {
    announce('Tu cuenta se guardó.');
    onDone();
  }, [onDone]);
  const { form, setForm, errors, step, message, saving, next, retry, backToForm, save } = useNewAccount(session, onSaved);

  switch (step.name) {
    case 'form':
      return (
        <Step message={message} onBack={onDone}>
          <Form errors={errors} form={form} onChange={setForm} onNext={next} />
        </Step>
      );
    case 'connecting':
      return (
        <Screen>
          <DemoBanner />
          <ConnectingView />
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

/** Every step has the same frame, and its message stays in view. */
function Step({ message, onBack, children }: { message: Message | null; onBack: () => void; children: ReactNode }) {
  return (
    <Screen>
      <DemoBanner />
      <BackButton onPress={onBack} />
      <View style={styles.banner}>
        <Banner message={message} />
      </View>
      <ScrollView
        automaticallyAdjustKeyboardInsets
        contentContainerStyle={styles.content}
        keyboardDismissMode="interactive"
        keyboardShouldPersistTaps="handled"
      >
        {children}
      </ScrollView>
    </Screen>
  );
}

interface FormProps {
  form: AccountForm;
  errors: FormErrors;
  onChange: (form: AccountForm) => void;
  onNext: () => string | null;
}

function Form({ form, errors, onChange, onNext }: FormProps) {
  const demo = useDemo();
  const largeText = useLargeText();
  const change = (changes: Partial<AccountForm>) => onChange({ ...form, ...changes });
  const continueOrExplain = () => {
    const problem = onNext();
    if (problem) {
      announce(`Revisa los datos. ${problem}`);
    }
  };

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
          <TextField
            error={errors.alias}
            label="Nombre de la cuenta"
            maxLength={MAX_ALIAS}
            onChangeText={(alias) => change({ alias })}
            value={form.alias}
          />
          {form.bank === 'BANORTE' && (
            <TextField
              error={errors.notificationEnding}
              hint="Los 4 dígitos que aparecen en las notificaciones de Banorte. Son de la cuenta, no de la tarjeta."
              keyboardType="number-pad"
              label="Terminación de la cuenta"
              maxLength={4}
              onChangeText={(notificationEnding) => change({ notificationEnding })}
              value={form.notificationEnding}
            />
          )}
          <View style={[styles.pair, largeText && styles.stacked]}>
            <View style={!largeText && styles.half}>
              <TextField
                error={errors.cutoffDay}
                keyboardType="number-pad"
                label="Día de corte"
                maxLength={2}
                onChangeText={(cutoffDay) => change({ cutoffDay })}
                value={form.cutoffDay}
              />
            </View>
            <View style={!largeText && styles.half}>
              <TextField
                error={errors.paymentDays}
                keyboardType="number-pad"
                label="Días para pagar"
                maxLength={2}
                onChangeText={(paymentDays) => change({ paymentDays })}
                value={form.paymentDays}
              />
            </View>
          </View>
          <TextField
            error={errors.limit}
            keyboardType="decimal-pad"
            label="Límite de gasto (opcional)"
            maxLength={17}
            onChangeText={(limit) => change({ limit })}
            value={form.limit}
          />
        </View>
      </Card>
      <Cards errors={errors} form={form} onChange={(cards) => change({ cards })} />
      <Button label="Continuar" onPress={continueOrExplain} />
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
  const add = () => onChange([...cards, newCard(Math.max(-1, ...cards.map(({ key }) => key)) + 1)]);

  return (
    <Card title={optional ? 'Tarjetas (opcional)' : 'Tarjetas'}>
      <View style={styles.fields}>
        <Text style={styles.lead}>
          {optional
            ? 'Solo te sirven para reconocerlas: Banorte no dice con qué tarjeta compraste.'
            : 'Agrega la física, la virtual y las adicionales que comparten el corte.'}
        </Text>
        {cards.map((card, index) => (
          <View key={card.key} style={styles.fields}>
            <TextField
              error={errors[`card-${index}`]}
              hint={`Los últimos ${digits} dígitos.`}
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
                onPress={() => onChange(cards.filter((other) => other.key !== card.key))}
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

function StartStep({ preview, message, saving, onBack, onSave }: StartProps) {
  const { today, earliestStart, cutoff, paymentDue, calendarKnown } = preview;
  const [choice, setChoice] = useState<string | null>(null);
  const [otherDate, setOtherDate] = useState<string | null>(null);
  const slow = useSlow(saving);
  const between = datesBetween(earliestStart, today);
  const startsOn = choice === OTHER ? otherDate : choice;
  // The day after a cutoff, both are the same.
  const starts = [
    { value: earliestStart, label: `Desde el inicio del corte (${calendarDate(earliestStart)})` },
    ...(earliestStart === today ? [] : [{ value: today, label: `Desde hoy (${calendarDate(today)})` }]),
    ...(between.length ? [{ value: OTHER, label: 'Otra fecha' }] : []),
  ];

  return (
    <Step message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} onBack={saving ? () => {} : onBack}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          ¿Desde cuándo cuenta?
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
      <Choice label="Contar mis gastos" onChange={setChoice} options={starts} stacked value={choice} />
      {choice === OTHER && (
        <Choice
          label="Elige el día"
          onChange={setOtherDate}
          options={between.map((date) => ({ value: date, label: calendarDate(date) }))}
          stacked
          value={otherDate}
        />
      )}
      {startsOn !== null && startsOn !== earliestStart && (
        <Text style={styles.lead}>Tu primer corte será parcial: no coincidirá con el total del banco.</Text>
      )}
      <Button
        disabled={startsOn === null || saving}
        label={saving ? 'Guardando…' : 'Guardar cuenta'}
        onPress={() => startsOn && onSave(startsOn)}
      />
    </Step>
  );
}

const styles = StyleSheet.create({
  banner: { paddingHorizontal: spacing.large },
  content: { gap: spacing.medium, padding: spacing.large },
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
  pair: { flexDirection: 'row', gap: spacing.medium },
  stacked: { flexDirection: 'column' },
  half: { flex: 1 },
  date: { ...typography.bodyStrong, color: colors.text },
});
