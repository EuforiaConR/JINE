# Componentes pixel art

Los componentes Compose viven en `ui/components`. Reciben el valor y el callback del caller, que decide cómo actualizar su estado. Las medidas y los colores nuevos son el punto de partida para el ajuste visual del Panel de control. El marco de JINE conserva su geometría.

## Ventana y cabecera

`PixelWindow` recibe una cabecera composable y un contenido `BoxScope`. Admite fondo exterior, acción de cierre, descripción accesible y tag configurables. Aplica los insets seguros disponibles, que pueden venir consumidos por el contenedor del teléfono. El marco usa un margen de 8 dp y cortes de 8, 42, 12 y 22 píxeles en los lados izquierdo, superior, derecho e inferior.

`PixelWindowHeader` admite un título, icono opcional y la X visible de 20 dp. El icono por defecto es el cuadrado original de la ventana. Los títulos largos se truncan para reservar el ancho de la X. Con `onClose`, la acción pertenece al área táctil de 48 dp de `PixelWindow`. La imagen de la X queda decorativa y la acción termina antes del contenido, que empieza a 50 dp del área útil. `JineWindow` y `ChatHeader` adaptan el marco compartido al título, descripciones y tag existentes de JINE.

```kotlin
PixelWindow(
    header = { PixelWindowHeader(title) },
    onClose = onClose,
    closeDescription = localizedCloseLabel
) {
    // Contenido de la ventana.
}
```

## Controles

| Componente | Contrato y aspecto inicial |
| --- | --- |
| `PixelButton(text, onClick, modifier, enabled)` | Dibujo de al menos 40 dp, objetivo táctil de 48 dp y texto Zpix de 14 sp con salto de línea. La interacción elige el asset según esta prioridad: desactivado, pulsado, puntero encima o foco, normal. |
| `PixelSlider(value, onValueChange, modifier, enabled, onValueChangeFinished)` | Valor continuo de 0 a 1. Los valores finitos se limitan a ese intervalo, y NaN y los infinitos se muestran en 0. El Slider de Compose se encarga del toque, arrastre, teclado y ajuste accesible. El carril mide 3 dp, el tramo activo 12 dp y el indicador 40 × 38 dp dentro de una altura interactiva de 48 dp. La densidad del dispositivo determina cuántos píxeles físicos ocupa el sprite. La etiqueta y el porcentaje pertenecen al caller. |
| `PixelCheckbox(checked, onCheckedChange, text, modifier, enabled)` | Casilla independiente con semántica de checkbox en toda la fila. |
| `PixelRadioButton(selected, onClick, text, modifier, enabled)` | Opción de radio con semántica de selección. El caller conserva la opción elegida en un contenedor `selectableGroup`. Pulsar la opción elegida mantiene su selección. |
| `PixelDivider(modifier, thickness, color)` | Separador horizontal de 1 dp por defecto. |

La casilla y el radio comparten una zona visual de 24 dp y una fila interactiva de 48 dp. La casilla vacía mide 16 dp. El icono seleccionado ocupa la misma zona, de modo que la etiqueta conserva su posición. En un slider, el caller puede usar `Modifier.semantics { contentDescription = label }` para anunciar su propósito junto al valor de progreso que aporta Compose.

```kotlin
var level by remember { mutableFloatStateOf(0.6f) }
var checked by remember { mutableStateOf(false) }
PixelSlider(value = level, onValueChange = { level = it })
PixelCheckbox(checked = checked, onCheckedChange = { checked = it }, text = checkboxLabel)
PixelDivider()
```

## Texturas y colores

Las imágenes se cargan desde `assets/textures/ui` con `FilterQuality.None`. En los botones normal, presionado y desactivado, el relieve empieza en los primeros 2 px. Los cuatro estados preservan esquinas de 5 px para incluir también el borde de foco. En `BaseButtonHovered.png` los puntos alternan dos píxeles claros y dos oscuros. Solo sus cuatro bordes centrales se repiten en tramos de 4 px. Las demás regiones usan el comportamiento habitual de nueve cortes.

| Textura | Uso |
| --- | --- |
| `BaseButton.png`, `BaseButtonDisabled.png`, `BaseButtonHovered.png`, `BaseButtonPressed.png` | Botones de 200 × 40 px |
| `icon_window_daypass_tablet.png` | Indicador provisional del slider, original de 40 × 38 px |
| `icon_app.png` | Marca de selección en las casillas y opciones |
| `icon_settings.png` | Acceso de Ajustes en Inicio y muestra de 64 × 64 px en la galería |
| `windowbase_active.png`, `windowbase_icon.png`, `button_close.png` | Marco, cuadrado de cabecera y X |
| `gear.png`, `one_pixel.png` | Texturas disponibles para usos auxiliares |

`Color.kt` contiene la superficie `#FAF0FC`, el carril `#F1D3F6`, el progreso `#E597E5`, la casilla vacía `#BFE1EF` y el separador `#D7BCE8`. El texto activo usa `JineText`. Para el estado desactivado se eligió `#766583` por su mayor contraste sobre las superficies claras.

## Galería de Debug

Desde Inicio, **Debug · Componentes** abre la galería. Se puede desplazar para probar los botones, slider, casillas, radios y la muestra de Settings. X y Atrás cierran la galería y vuelven al escritorio. Los valores de ejemplo se restauran al recrear la Activity mientras la galería está abierta y vuelven a sus valores iniciales al cerrarla. Los controles usan estado local de prueba. Las cadenas de la galería y su acceso se incluyen en el source set de Debug.

Las pruebas de componentes verifican texturas, semántica y geometría con el host Android. Para la revisión visual, conviene variar ancho, orientación y tamaño de fuente, usar un puntero o Tab para comprobar el borde de foco y comparar la galería con JINE.
