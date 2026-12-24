import type { ReactNode } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';

import { DemoBanner } from '../session/DemoBanner';
import { spacing } from '../theme/tokens';
import { BackButton } from './BackButton';
import { Banner, type Message } from './Banner';
import { Screen } from './Screen';

interface Props {
  message: Message | null;
  onBack: () => void;
  /** The answer to a request is on its way. */
  busy?: boolean;
  children: ReactNode;
}

/** The frame of a form or of one of its steps. Its message stays in view. */
export function FormScreen({ message, onBack, busy, children }: Props) {
  return (
    <Screen>
      <DemoBanner />
      <BackButton disabled={busy} onPress={onBack} />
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

const styles = StyleSheet.create({
  banner: { paddingHorizontal: spacing.large, paddingTop: spacing.small },
  content: { gap: spacing.medium, padding: spacing.large },
});
