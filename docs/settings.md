# Panel de control

**Ajustes** es el segundo acceso de la cuadrícula de Inicio en Debug y Release. El panel usa `icon_settings.png`, el marco `PixelWindow` y los controles pixel art compartidos. Los cambios se aplican al mover un slider o elegir un idioma. La X y Atrás vuelven a Inicio y conservan los cambios.

## Estado de la sesión

`PhoneSettingsViewModel` vive en el ámbito de `MainActivity`. Expone un `StateFlow<PhoneSettings>` de solo lectura, y `SettingsScreen` recibe ese estado y los callbacks que lo modifican. El mismo ViewModel sobrevive al cambio de aplicación interna y a la recreación normal de la Activity. Compose guarda el destino y la posición de desplazamiento del panel. Las preferencias viven en memoria durante la sesión. Si Android mata el proceso, una sesión nueva puede recuperar los valores iniciales.

| Preferencia | Valor inicial |
| --- | --- |
| Volumen general | 100 % |
| Música | 50 % |
| Efectos de sonido | 100 % |
| Idioma | Español |

## Audio

`bindPhoneAudio` aplica las preferencias actuales antes de enlazar el host de audio. Después entrega los cambios de `ChatAudioVolumes` a `AudioSessionViewModel` mediante una sola colección de la Activity activa. El gestor de audio existente conserva la preparación de la pista y las reglas de foco, silencio y reanudación.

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

Para probar en dispositivo, mueve cada canal por separado, cambia el idioma y abre JINE. Vuelve al panel para comprobar los valores y rota la Activity con el panel abierto. La música permite comprobar el cambio en vivo y un sticker de JINE permite comprobar el volumen de efectos. La forma del indicador puede variar ligeramente con la densidad de pantalla. [Componentes pixel art](pixel-components.md) · [Audio](audio.md)
