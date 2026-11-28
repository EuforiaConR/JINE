# Stickers de JINE

JINE mantiene dos paquetes. `stickers/pchan.json` contiene las ocho opciones del selector de P-chan y `stickers/ame.json` contiene los ocho stickers propios de Ame. Cada entrada tiene ID, texturas por idioma, clave de descripción accesible, emoción y orden. Los órdenes y las emociones son metadatos de organización.

## Catálogos y mensajes

- `StickerRepository` usa el mismo parser para ambos paquetes. Verifica el ID de paquete esperado, los campos requeridos, la unicidad de IDs y órdenes dentro del paquete, y la presencia de la variante española. Abre las texturas declaradas y admite únicamente rutas PNG dentro del directorio de ese paquete. Las ocho entradas incluidas de Ame tienen variantes `es` y `en`. Si falta una variante opcional de idioma, `Sticker.getTexture` usa `es`.
- `StickerCatalogs` indexa cada paquete por separado. `packId` e `stickerId` determinan la textura y su descripción. Si falla un catálogo, el otro sigue disponible. El historial muestra el aviso localizado cuando la referencia no se puede resolver. El selector y la validación de envío del jugador usan únicamente `pchan`.
- `ChatMessageItem` decide la presentación a partir del remitente. Cuando Ame envía un sticker de cualquiera de los paquetes, se muestra solo a la izquierda, con **72 dp** y **40 dp** de margen adicional sobre el padding del historial. Cuando P-chan lo envía, aparece a la derecha con su recibo si corresponde. La descripción es accesible y la textura conserva su transparencia y el filtrado de `PixelImage`.
- El historial usa el fade habitual. Cada sticker nuevo de Ame solicita un solo `jine_recieve.wav` mientras el chat tenga permiso de audio. Al desplazarse o cambiar de idioma se conserva el ID del mensaje. El historial inicial y los mensajes acumulados fuera de una sesión de presentación activa quedan en silencio.

| Remitente | Paquete `ame` | Paquete `pchan` |
| --- | --- | --- |
| Ame | Permitido | Permitido |
| P-chan | No permitido | Permitido |

## Demos en Android Studio

1. Ejecuta la variante **debug** y abre **Debug · Stickers de Ame** cuando el chat esté disponible. La demo parte de una historia independiente con un texto de Ame y un sticker leído de P-chan. El panel del selector está oculto dentro de la demo.
2. Pulsa **Añadir sticker de Ame** hasta ver los ocho en orden. Usa **English** o **Español** y desplázate para comparar imágenes y descripciones. Cada sticker nuevo usa el fade y la recepción corta del historial.
3. Pulsa **Volver al chat**. El historial real conserva sus mensajes y su posición de scroll. La música comparte la misma sesión y sigue durante la demo. Al reabrirla, el historial de muestra empieza de nuevo.

La galería visual de `src/debug` muestra los ocho stickers propios de Ame. **Debug · Narrativa con stickers** usa ambos paquetes en el historial real. Después de elegir una respuesta, Ame envía la bolita y, 700 ms después, LOVE del paquete de P-chan. Cuando reaparezca el selector, envía LOVE para comprobar cómo se presenta el mismo sticker con P-chan como remitente. Las respuestas libres con texto y stickers quedan para la fase 2.1c. [Guía de autoría de diálogos](dialogues.md)
