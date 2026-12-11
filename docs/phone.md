# Pantalla de inicio de Pchan Simulator

## Navegación y estado

`MainActivity` es propietaria de `ChatViewModel`, `AudioSessionViewModel` y `PhoneSettingsViewModel`. El proceso recupera idioma y volúmenes de DataStore antes de mostrar Inicio. `PchanSimulatorApp` muestra Inicio, JINE o Ajustes según el destino guardado en Compose. La X y Atrás vuelven a Inicio desde cualquiera de las dos aplicaciones internas. En Inicio, Atrás se delega al sistema. [Panel de control](settings.md)

El estado guardable separado por destino conserva la posición del historial y el seguimiento del final al reabrir JINE. En debug, otro estado guardable conserva el chat real al alternar con la galería de Ame. Atrás, la X y «Volver al chat» cierran primero la galería. Los dos botones narrativos y la galería de Ame se muestran en la variante debug.

El escritorio de Debug también ofrece **Debug · Componentes**, debajo de la cuadrícula. Su X y Atrás vuelven al escritorio. La galería y JINE comparten el marco visual y mantienen sus propios controles. [Componentes pixel art](pixel-components.md)

Volver a Inicio quita JINE de la composición. El mismo ViewModel sigue gestionando los lotes, mensajes, recibos y preguntas narrativas. Una recreación por configuración restaura el destino y su estado visual, y retiene los ViewModels de la Activity. Al relanzar el proceso, el motor recupera el historial y continúa la comunicación libre desde el último paso confirmado, aunque el teléfono abra en Inicio. [Historial de JINE](chat-history.md)

## Escritorio, barras y cabecera

Inicio muestra un solo reloj propio, con la hora del dispositivo en formato `HH:mm`. Se toma una muestra de `ZonedDateTime` al entrar, al reanudar y en cada límite de minuto mientras Inicio está visible. El reloj y la fecha usan Zpix a 46 y 15 sp respectivamente. La fecha usa el idioma recuperado de Ajustes desde el primer escritorio. Para probarlo, se puede inyectar una fuente de tiempo en `PchanSimulatorApp`.

El fondo de corazones permanece fijo desde el inicio del área segura. El reloj, la fecha y la cuadrícula comparten el mismo desplazamiento vertical para adaptarse a ventanas de poca altura. `PhoneAppGrid` distribuye los accesos de izquierda a derecha en tres celdas iguales por fila. Cada acceso agrupa el icono y la etiqueta en un botón accesible. JINE y Ajustes ocupan las dos primeras celdas. En ventanas estrechas cada icono se reduce de forma cuadrada si su celda mide menos de 64 dp.

`MainActivity` activa edge-to-edge y pide a Android indicadores oscuros. El contenedor raíz pinta rosa pastel `#EAC8ED` detrás de las barras de estado y navegación, incluidas las zonas laterales cuando corresponden. Luego aplica los insets seguros al contenido de Inicio, JINE y las demos. JINE conserva su fondo interior y su marco. La cabecera muestra el icono de ventana, el título y una sola X de 20 dp con un área táctil de 48 dp y etiqueta en español e inglés.

## Texturas y launcher

| Asset | Uso |
| --- | --- |
| `textures/backgrounds/phone_bg.png` | Mosaico fijo de 72 dp a escala `1f`, dibujado con `PixelTiledImage` y sin interpolación. |
| `textures/ui/app_jine_icon.png` | Acceso verde de JINE de 64 dp, dibujado con `PixelImage`. |
| `textures/ui/icon_settings.png` | Acceso de Ajustes de 64 dp, dibujado con `PixelImage`. |
| `textures/ui/icon_app.png` | Original de 51 × 51 px para el icono Android de Pchan Simulator. |

Android usa los recursos de launcher actualizados en `56784f6`, con variantes clásicas, adaptativas y una capa monocromática para los iconos temáticos.

## Audio

La sesión de música pertenece a la Activity. Abrir y cerrar JINE conserva la misma preparación y posición de reproducción. Minimizar la app Android pausa la sesión según las reglas de foco y ciclo de vida descritas en [Audio](audio.md).

Los efectos del chat se conectan al componer JINE. Mientras Inicio o Ajustes están abiertos, las respuestas de Ame siguen avanzando, incluso entre el texto y el sticker de una misma reacción. Al reabrir JINE, el historial acumulado aparece de inmediato y en silencio, con el idioma actual de Ajustes. Si se sale durante un fade de P-chan, el sonido pendiente se descarta. Los mensajes nuevos que llegan con JINE abierto siguen las reglas de aparición y usan el volumen actual.

## Comprobación local

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:connectedDebugAndroidTest
```

Para la revisión visual, compara Inicio y JINE en vertical y horizontal, con los temas claro y oscuro de Android y con gestos y tres botones. Comprueba las barras rosas, la legibilidad de sus indicadores y la posición del contenido en la zona segura. Abre JINE por el icono y vuelve con la X y Atrás. Prueba el regreso durante un lote de stickers y durante una pregunta narrativa. Comprueba que la música continúa al navegar dentro del simulador y reanuda al volver del fondo de Android.
