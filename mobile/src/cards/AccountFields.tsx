import { StyleSheet, View } from 'react-native';

import { spacing } from '../theme/tokens';
import { TextField } from '../ui/TextField';
import { useLargeText } from '../ui/useLargeText';
import { MAX_ALIAS, type AccountForm, type FormErrors } from './accountForm';

interface Props {
  form: AccountForm;
  errors: FormErrors;
  onChange: (form: AccountForm) => void;
}

/** What can change after creating the account. */
export function AccountFields({ form, errors, onChange }: Props) {
  const largeText = useLargeText();
  const change = (changes: Partial<AccountForm>) => onChange({ ...form, ...changes });

  return (
    <>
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
    </>
  );
}

const styles = StyleSheet.create({
  pair: { flexDirection: 'row', gap: spacing.medium },
  stacked: { flexDirection: 'column' },
  half: { flex: 1 },
});
