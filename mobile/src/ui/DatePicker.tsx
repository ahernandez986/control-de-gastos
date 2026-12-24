import DateTimePicker from '@react-native-community/datetimepicker';

import { colors } from '../theme/tokens';
import { MEXICO_CITY, atNoon, dayOf } from './dates';

interface Props {
  /** For VoiceOver. */
  label: string;
  /** Dates without a time, such as 2027-01-08. */
  value: string;
  first: string;
  last: string;
  onChange: (date: string) => void;
  disabled?: boolean;
}

/** The calendar of iOS, always open and with the days of Mexico City, whatever the phone says. */
export function DatePicker({ label, value, first, last, onChange, disabled = false }: Props) {
  return (
    <DateTimePicker
      accentColor={colors.primary}
      accessibilityLabel={label}
      disabled={disabled}
      display="inline"
      locale="es-MX"
      maximumDate={atNoon(last)}
      minimumDate={atNoon(first)}
      mode="date"
      onValueChange={(_event, date) => onChange(dayOf(date))}
      // The app has no dark theme.
      themeVariant="light"
      timeZoneName={MEXICO_CITY}
      value={atNoon(value)}
    />
  );
}
