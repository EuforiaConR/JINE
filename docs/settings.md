# Panel de control

**Ajustes** es el segundo acceso de la cuadrícula de Inicio en Debug y Release. El panel usa `icon_settings.png`, el marco `PixelWindow` y los controles pixel art compartidos. Los cambios se aplican al mover un slider o elegir un idioma. La X y Atrás vuelven a Inicio y conservan los cambios.

## Estado y almacenamiento

`PhoneSettingsViewModel` pertenece a `MainActivity` y expone un solo `StateFlow<PhoneSettingsState>`. El repositorio conserva la edición visible y las escrituras pendientes durante toda la vida del proceso. Compose conserva el destino y la posición de desplazamiento al recrear la Activity.

`DataStorePhoneSettingsStore` usa Preferences DataStore 1.2.1 y un solo archivo interno, `files/datastore/phone_settings.preferences_pb`. Estas preferencias pertenecen a la aplicación. Los mensajes confirmados se guardan en Room. Los diálogos activos y la posición de la música viven en memoria durante la sesión. [Historial de JINE](chat-history.md)

| Preferencia | Clave | Tipo | Valor inicial |
| --- | --- | --- | --- |
| Volumen general | `master_volume` | Float | `1f` (100 %) |
| Música | `music_volume` | Float | `0.5f` (50 %) |
| Efectos de sonido | `effects_volume` | Float | `1f` (100 %) |
| Idioma | `language` | String | `es` (español) |

Al iniciar el proceso, el repositorio lee una instantánea antes de abrir el escritorio. Los campos ausentes o de tipo incorrecto usan su propio valor inicial. Los volúmenes finitos se limitan a 0–1 y los no finitos usan el valor inicial de su canal. El idioma se valida como español o inglés. Abrir la aplicación deja intactas las preferencias leídas.

## Escritura y recuperación

Las ediciones aparecen en pantalla al instante. Un solo escritor actualiza las cuatro claves en una transacción y conserva las claves adicionales. Si hay una escritura en curso, la cola retiene la última instantánea pendiente. Una confirmación anterior corresponde únicamente a su revisión. Las escrituras confirmadas sobreviven al cierre del proceso. Si Android interrumpe una escritura pendiente, la siguiente apertura recupera la última instantánea confirmada.

Ante un error de lectura aparece **Reintentar** antes de abrir el escritorio. Una corrupción detectada por DataStore se recupera con valores iniciales y se registra en Logcat con la etiqueta `PhoneSettings`. Si falla una escritura, el panel conserva la edición activa y muestra el aviso localizado. **Reintentar** guarda los valores visibles más recientes. Cualquier cambio posterior también vuelve a intentar el guardado.

El manifiesto mantiene `allowBackup="true"`. Los archivos `backup_rules.xml` y `data_extraction_rules.xml` no excluyen el archivo interno de preferencias. Android puede incluirlo en copias o transferencias y recuperar los valores en una reinstalación, según el dispositivo y la configuración de backup. [Android Auto Backup](https://developer.android.com/identity/data/autobackup)

## Audio

`bindPhoneAudio` aplica las preferencias recuperadas antes de enlazar el host de audio si la lectura ya terminó. Mientras se lee, aplica silencio temporal a ambos canales. Después entrega los cambios de `ChatAudioVolumes` a `AudioSessionViewModel` mediante una sola colección de la Activity activa. El gestor de audio conserva la preparación de la pista y las reglas de foco, silencio y reanudación.

- La música recibe `general × música` y los efectos reciben `general × efectos`. Por ejemplo, general al 50 % y música al 50 % producen una ganancia de música del 25 %.
- Con general a cero, los canales quedan en silencio y sus valores individuales siguen siendo editables. Al restaurar general, vuelven a aplicarse según el foco disponible.
- Los valores finitos se limitan a 0–1. NaN e infinito conservan el valor anterior. El porcentaje redondeado sirve para mostrar el valor y el slider conserva la precisión continua.

## Idioma

`ProvideLocalizedResources` aplica el idioma de la sesión a las etiquetas de Inicio, Ajustes y las demos. JINE vuelve a resolver sus mensajes y stickers existentes con ese mismo idioma. Los IDs, recibos y preguntas narrativas permanecen en su estado original. Español e inglés son las opciones válidas. La galería debug de Ame abre con el idioma actual y su selector permite probar el otro idioma dentro de la demo. Los controles de la galería de componentes pertenecen a su propio estado de ejemplo.

## Verificación local

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:connectedDebugAndroidTest
```

En un dispositivo de prueba, cambia a inglés, deja música cerca de 77 %, efectos en 35 % y general en 0 %. Abre JINE y comprueba sus textos y stickers. Después de que se complete la escritura, cierra el proceso de la app y vuelve a abrirla. El primer escritorio debe estar en inglés y empezar en silencio. Revisa los niveles y sube general para escuchar la música y el efecto de un sticker nuevo. Prueba también arrastres rápidos, la X, Atrás y la rotación con Ajustes abierto. [Componentes pixel art](pixel-components.md) · [Audio](audio.md)
