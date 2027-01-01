import CreditCard from 'lucide-react-native/icons/credit-card';
import type { ReactNode } from 'react';

import { Button } from '../ui/Button';
import { StatusView } from '../ui/StatusView';

interface Props {
  /** Whether there are some, all of them archived. */
  archived: boolean;
  onAdd: () => void;
  onCards: () => void;
  top?: ReactNode;
  children?: ReactNode;
}

/** Where a purchase needs an account and there is none. */
export function NoAccounts({ archived, onAdd, onCards, top, children }: Props) {
  return archived ? (
    <StatusView
      announced={false}
      detail="Restaura una cuenta o agrega otra para registrar tus compras."
      icon={CreditCard}
      title="No tienes cuentas activas"
      top={top}
    >
      <Button label="Ver mis tarjetas" onPress={onCards} />
      {children}
    </StatusView>
  ) : (
    <StatusView
      announced={false}
      detail="Con ella podrás registrar tus compras y ver cuánto llevas gastado en el corte."
      icon={CreditCard}
      title="Agrega tu tarjeta para empezar"
      top={top}
    >
      <Button label="Agregar mi tarjeta" onPress={onAdd} />
      {children}
    </StatusView>
  );
}
