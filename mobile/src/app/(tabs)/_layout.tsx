import { useRouter } from 'expo-router';
import { Tabs } from 'expo-router/js-tabs';
import CreditCard from 'lucide-react-native/icons/credit-card';
import House from 'lucide-react-native/icons/house';
import List from 'lucide-react-native/icons/list';
import Settings from 'lucide-react-native/icons/settings';
import { useWindowDimensions } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { colors, minTouchTarget, typography } from '../../theme/tokens';
import { AddButton } from '../../ui/AddButton';

/** Room for the icon, without the label. */
const ICON_AREA = 43;

export default function TabsLayout() {
  const router = useRouter();
  const { bottom } = useSafeAreaInsets();
  const { fontScale } = useWindowDimensions();
  // The bar has a fixed height, so it must grow with the size of letter that the person chose.
  const height = ICON_AREA + typography.tab.lineHeight * fontScale + bottom;

  return (
    <Tabs
      screenOptions={{
        headerShown: false,
        sceneStyle: { backgroundColor: colors.background },
        tabBarActiveTintColor: colors.primary,
        // On iOS the labels keep their size unless it says so.
        tabBarAllowFontScaling: true,
        tabBarInactiveTintColor: colors.textMuted,
        // "Movimientos" needs the whole width of its tab on a small iPhone.
        tabBarLabelStyle: { ...typography.tab, marginHorizontal: -5 },
        tabBarStyle: { backgroundColor: colors.surface, borderTopColor: colors.border, height },
      }}
    >
      <Tabs.Screen
        name="index"
        options={{
          title: 'Inicio',
          tabBarAccessibilityLabel: 'Inicio, pestaña 1 de 4',
          tabBarIcon: ({ color }) => <House color={color} size={22} strokeWidth={2} />,
        }}
      />
      <Tabs.Screen
        name="transactions"
        options={{
          title: 'Movimientos',
          tabBarAccessibilityLabel: 'Movimientos, pestaña 2 de 4',
          tabBarIcon: ({ color }) => <List color={color} size={22} strokeWidth={2} />,
        }}
      />
      <Tabs.Screen
        name="add"
        options={{
          title: 'Registrar una compra o devolución',
          // As wide as its button, to leave room for the names of the tabs on a small iPhone.
          tabBarItemStyle: { flex: 0, width: minTouchTarget + 4 },
          // `navigate`, so that a double tap opens one form.
          tabBarButton: () => (
            <AddButton label="Registrar una compra o devolución" onPress={() => router.navigate('/new-purchase')} />
          ),
        }}
      />
      <Tabs.Screen
        name="cards"
        options={{
          title: 'Tarjetas',
          tabBarAccessibilityLabel: 'Tarjetas, pestaña 3 de 4',
          tabBarIcon: ({ color }) => <CreditCard color={color} size={22} strokeWidth={2} />,
        }}
      />
      <Tabs.Screen
        name="settings"
        options={{
          title: 'Ajustes',
          tabBarAccessibilityLabel: 'Ajustes, pestaña 4 de 4',
          tabBarIcon: ({ color }) => <Settings color={color} size={22} strokeWidth={2} />,
        }}
      />
    </Tabs>
  );
}
