# Pantalla de inicio de Pchan Simulator

## Navegación y estado

`MainActivity` es propietaria de `ChatViewModel` y `AudioSessionViewModel`. El simulador abre en Inicio en una nueva sesión. `PchanSimulatorApp` muestra Inicio o JINE según el destino guardado en Compose. Pulsar el icono cambia el destino una sola vez. La X y Atrás vuelven a Inicio desde JINE. En Inicio, Atrás se delega al sistema.

El estado guardable separado por destino conserva la posición del historial y el seguimiento del final al reabrir JINE. En debug, otro estado guardable conserva el chat real al alternar con la galería de Ame. Atrás, la X y «Volver al chat» cierran primero la galería. Los dos botones narrativos y la galería de Ame se muestran en la variante debug.

Volver a Inicio quita JINE de la composición. El mismo ViewModel sigue gestionando los lotes, mensajes, recibos y preguntas narrativas. Una recreación por configuración restaura el destino y su estado visual, y retiene los ViewModels de la Activity. El historial pertenece a la sesión en memoria.

## Reloj, texturas y launcher

Inicio toma la fecha y hora del dispositivo con `ZonedDateTime`. La misma lectura alimenta ambos relojes. Se toma una muestra al entrar, al reanudar y en cada límite de minuto mientras Inicio está visible. El formato de 24 horas es `HH:mm`. La fecha sigue el idioma de JINE, con español por defecto e inglés cuando el host lo solicita. Para probarlo se puede inyectar una fuente de tiempo en `PchanSimulatorApp`.

El contenedor raíz aplica los insets seguros de Android. El contenido de Inicio puede desplazarse en ventanas de poca altura. La barra superior mide al menos 30 dp. El reloj principal y la fecha usan Zpix a 46 y 15 sp respectivamente. Un único botón accesible agrupa el icono y la etiqueta de JINE. La X del chat conserva el dibujo de 20 dp y usa un área táctil de 48 dp con etiqueta en español e inglés.

| Asset | Uso |
| --- | --- |
| `textures/backgrounds/phone_bg.png` | Mosaico de 72 dp, dibujado con `PixelTiledImage` y sin interpolación. |
| `textures/ui/app_jine_icon.png` | Acceso verde de JINE de 64 dp, dibujado con `PixelImage`. |
| `textures/ui/icon_app.png` | Original de 51 × 51 px para el icono Android de Pchan Simulator. |

Los iconos Android legacy se generaron a 48, 72, 96, 144 y 192 px. El foreground adaptativo centra el arte en un cuadrado de 46 dp dentro de una capa de 108 dp, sobre un fondo pastel. El escalado usa vecino más cercano.

## Audio

La sesión de música pertenece a la Activity. Abrir y cerrar JINE conserva la misma preparación y posición de reproducción. Minimizar la app Android pausa la sesión según las reglas de foco y ciclo de vida descritas en [Audio](audio.md).

Los efectos del chat se conectan al componer JINE. Al reabrir JINE, los mensajes acumulados en Inicio aparecen de inmediato y en silencio. Si se sale durante un fade de P-chan, el sonido pendiente se descarta. Los mensajes nuevos que llegan con JINE abierto siguen las reglas de aparición y audio del chat.

## Comprobación local

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:connectedDebugAndroidTest
```

Para la revisión visual, abre la app en un teléfono estrecho y en uno habitual. Comprueba Inicio en vertical y horizontal, usando gestos y los tres botones de Android. Abre JINE por el icono y vuelve con la X y Atrás. Prueba el regreso durante un lote de stickers y durante una pregunta narrativa. Comprueba que la música continúa al navegar dentro del simulador y reanuda al volver del fondo de Android.
