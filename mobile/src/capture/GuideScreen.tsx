import * as Clipboard from 'expo-clipboard';
import { useState, type ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { colors, spacing, typography } from '../theme/tokens';
import type { Message } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { FormScreen } from '../ui/FormScreen';

const COPIED: Message = { text: 'Dirección copiada. Pégala en Atajos.' };
const NOT_COPIED: Message = {
  text: 'No pudimos copiar la dirección. Inténtalo de nuevo, o mantén presionado el texto para copiarlo.',
  failed: true,
};

/** The same steps as docs/shortcut-setup.md: change both. */
export function GuideScreen({ baseUrl, onBack }: { baseUrl: string; onBack: () => void }) {
  const [message, setMessage] = useState<Message | null>(null);
  const address = `${baseUrl}/api/v1/ingestions`;
  const copy = async () => {
    setMessage(null);
    const done = await Clipboard.setStringAsync(address).catch(() => false);
    setMessage(done ? COPIED : NOT_COPIED);
  };
  return (
    <FormScreen message={message} onBack={onBack}>
      <Text accessibilityRole="header" style={styles.title}>
        Cómo conectar Atajos
      </Text>
      <Text style={styles.explanation}>
        Atajos enviará a tu cuenta cada notificación de tu banco. Antes, registra tu tarjeta con su terminación en
        “Tarjetas”: sin ella, las compras quedarán por revisar.
      </Text>
      <Step title="1. Crea el atajo">
        <Text style={styles.text}>
          En la app Atajos, crea un atajo y agrega la acción “Obtener contenido de URL”. Pega esta dirección:
        </Text>
        <Text selectable style={styles.value}>
          {address}
        </Text>
        <Button compact kind="secondary" label="Copiar dirección" onPress={() => void copy()} />
      </Step>
      <Step title="2. Configura el envío">
        <Text style={styles.text}>
          En las opciones de la acción, elige el método POST y el cuerpo JSON. Agrega dos campos de texto:
        </Text>
        <Field name="source" note="Si tu banco es Banorte, escribe BANORTE_APP." value="BANAMEX_APP" />
        <Field name="body" value="Prueba de conexión" />
      </Step>
      <Step title="3. Agrega tu token">
        <Text style={styles.text}>
          En “Conectar Atajos”, crea tu token y cópialo. En la acción, agrega un encabezado y pega el token después de
          “Bearer” y un espacio:
        </Text>
        <Field name="Authorization" note="Después, un espacio y tu token." value="Bearer" />
      </Step>
      <Step title="4. Prueba la conexión">
        <Text style={styles.text}>
          Ejecuta el atajo. Si responde IGNORED, la conexión funciona. La prueba no registra nada, y la verás como
          “Último uso” en “Conectar Atajos”. Puede tardar cerca de 40 segundos.
        </Text>
        <Text style={styles.text}>
          Si ves un error, revisa la dirección, los nombres de los campos y el espacio después de “Bearer”.
        </Text>
      </Step>
      <Step title="5. Conecta tu banco">
        <Text style={styles.text}>
          Agrega al atajo la automatización de notificaciones y elige la app de tu banco, no Wallet: con Apple Pay avisan
          las dos y la compra se repetiría.
        </Text>
        <Text style={styles.text}>
          En “body”, cambia “Prueba de conexión” por el mensaje de la notificación, no por su título. Permite que el atajo
          se ejecute con el iPhone bloqueado.
        </Text>
        <Text style={styles.text}>
          Para tu otro banco, duplica el atajo, cambia “source” y elige la otra app. Usa el mismo token: si creas otro, el
          anterior deja de funcionar.
        </Text>
      </Step>
      <Step title="Ten en cuenta">
        <Text style={styles.text}>No compartas el atajo: contiene tu token.</Text>
        <Text style={styles.text}>
          Si una compra llega por Atajos y también la registras a mano, aparecerá dos veces.
        </Text>
        <Text style={styles.text}>
          Sin señal, o si iOS omite una notificación, la compra no llega. Revisa tus movimientos y regístrala a mano.
        </Text>
      </Step>
    </FormScreen>
  );
}

function Step({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Card title={title}>
      <View style={styles.step}>{children}</View>
    </Card>
  );
}

/** What to write in Shortcuts, exactly as it is: a name and its value. The note is not part of it. */
function Field({ name, value, note }: { name: string; value: string; note?: string }) {
  return (
    <View style={styles.field}>
      <Text style={styles.fieldName}>{name}</Text>
      <Text selectable style={styles.value}>
        {value}
      </Text>
      {note && <Text style={styles.note}>{note}</Text>}
    </View>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text },
  explanation: { ...typography.description, color: colors.textMuted },
  step: { gap: spacing.compact, paddingVertical: spacing.compact },
  text: { ...typography.body, color: colors.text },
  value: { ...typography.bodyStrong, color: colors.text },
  field: { gap: spacing.tiny },
  fieldName: { ...typography.label, color: colors.textMuted },
  note: { ...typography.small, color: colors.textMuted },
});
