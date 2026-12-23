import type { LucideIcon } from 'lucide-react-native';
import Bell from 'lucide-react-native/icons/bell';
import Calendar from 'lucide-react-native/icons/calendar';
import CreditCard from 'lucide-react-native/icons/credit-card';
import Shield from 'lucide-react-native/icons/shield';
import type { ComponentType } from 'react';

interface Identity {
  /** The same as in `app.json`, which cannot read this file. */
  name: string;
  /** An icon or an SVG of your own, drawn over `primary` in the welcome screen. */
  logo: ComponentType<{ color: string; size: number; strokeWidth: number }>;
  summary: string;
  /** May be empty. */
  features: { icon: LucideIcon; title: string; detail: string }[];
}

/** What makes this app the one it is. The colors are in `theme/tokens.ts`. */
export const identity: Identity = {
  name: 'Control de Gastos',
  logo: CreditCard,
  summary: 'Tus compras con tarjeta de crédito, registradas solas y organizadas por fecha de corte.',
  features: [
    { icon: Bell, title: 'Captura automática', detail: 'Desde las notificaciones de tu banco.' },
    {
      icon: Calendar,
      title: 'Gasto por corte y meses sin intereses',
      detail: 'Sabes cuánto llevas antes de que llegue el estado de cuenta.',
    },
    { icon: Shield, title: 'Sin claves del banco', detail: 'Solo guardamos la terminación de tus tarjetas.' },
  ],
};
