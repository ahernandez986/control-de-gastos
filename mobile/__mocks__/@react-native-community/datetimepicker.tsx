import { View, type ViewProps } from 'react-native';

interface Props extends ViewProps {
  value: Date;
  onValueChange: (event: object, date: Date) => void;
}

/** The calendar of iOS, which only exists on the phone. The tests read its props and choose a date with them. */
export default function DateTimePicker(props: Props) {
  return <View {...props} testID="calendar" />;
}
