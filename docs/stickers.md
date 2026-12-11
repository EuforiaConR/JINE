# Stickers de JINE

JINE mantiene dos paquetes. `stickers/pchan.json` contiene las ocho opciones del selector de P-chan y `stickers/ame.json` contiene los ocho stickers propios de Ame. Cada entrada tiene ID, texturas por idioma, clave de descripción accesible, emoción y orden. Los órdenes y las emociones son metadatos de organización.

## Catálogos y mensajes

- `StickerRepository` usa el mismo parser para ambos paquetes. Verifica el ID de paquete esperado, los campos requeridos, la unicidad de IDs y órdenes dentro del paquete, y la presencia de la variante española. Abre las texturas declaradas y admite únicamente rutas PNG dentro del directorio de ese paquete. Las ocho entradas incluidas de Ame tienen variantes `es` y `en`. Si falta una variante opcional de idioma, `Sticker.getTexture` usa `es`.
- `StickerCatalogs` indexa cada paquete por separado. `packId` e `stickerId` determinan la textura y su descripción. Si falla un catálogo, el otro sigue disponible. El historial muestra el aviso localizado cuando la referencia no se puede resolver. El selector y la validación de envío del jugador usan únicamente `pchan`.
- `ChatMessageItem` decide la presentación a partir del remitente. Cuando Ame envía un sticker de cualquiera de los paquetes, se muestra solo a la izquierda, con **72 dp** y **40 dp** de margen adicional sobre el padding del historial. Cuando P-chan lo envía, aparece a la derecha con su recibo si corresponde. La descripción es accesible y la textura conserva su transparencia y el filtrado de `PixelImage`.
- El historial usa el fade habitual. Cada sticker nuevo de Ame solicita un solo `jine_recieve.wav` mientras el chat tenga permiso de audio. Al desplazarse o cambiar de idioma se conserva el ID del mensaje. El historial inicial y los mensajes acumulados fuera de una sesión de presentación activa quedan en silencio.
- Room guarda los stickers del historial mediante el paquete y el ID exactos. Al restaurarlos, el historial vuelve a resolver la textura en el idioma actual y conserva los recibos de P-chan. [Historial de JINE](chat-history.md)

| Remitente | Paquete `ame` | Paquete `pchan` |
| --- | --- | --- |
| Ame | Permitido | Permitido |
| P-chan | No permitido | Permitido |

## Respuestas de la comunicación libre

Las reglas de demostración son deterministas y reciben un lote de stickers. Para un lote de un solo sticker, Ame publica estos contenidos en orden.

| Sticker de P-chan | Respuesta de Ame |
| --- | --- |
| `ok` | Texto `dialogue.demo.reply.ok.01` |
| `saikouka` | Texto `dialogue.demo.reply.saikouka.01` y sticker `ame/kanzennakyuutai` |
| `pien` | Texto `dialogue.demo.reply.pien.01` |
| `waritodoudemoii` | Sticker `ame/kiitenai` |
| `gomen` | Texto `dialogue.demo.reply.gomen.01` |
| `bujishibou` | Texto `dialogue.demo.reply.bujishibou.01` y sticker `ame/aseru` |
| `love` | Texto `dialogue.demo.reply.love.01` y sticker `pchan/love` |
| `sorena` | Sticker `pchan/sorena` |

Los lotes de 2 a 4 envíos producen un único texto. `dialogue.demo.batch.repeated.love.01` responde a LOVE repetido, `dialogue.demo.batch.repeated.generic.01` a los demás repetidos y `dialogue.demo.batch.mixed.01` a los mezclados. A partir de 5 envíos se usa `dialogue.demo.batch.spam.01`.

Cada envío se marca leído a los 650 ms. La preparación dura 950 ms desde que todos los envíos del lote están leídos y se reinicia cuando el lote crece. La primera emisión ocurre a los 1600 ms para un envío aislado, y el resto se publica con 700 ms entre mensajes. Al comenzar una respuesta se cierra su lote. Las nuevas pulsaciones forman el siguiente lote y se leen por separado. Si hay un diálogo narrativo reservado, espera a que terminen las respuestas de los lotes admitidos.

Al reconstruir el motor, los lotes abiertos y la reacción activa se recuperan por separado. Una secuencia ya elegida conserva sus claves de texto y sus referencias a stickers. Por ejemplo, si el primer texto de LOVE ya quedó guardado, tras relanzar solo se emite su sticker pendiente, después de 700 ms. [Historial de JINE](chat-history.md)

`ChatViewModel` guarda una copia de los contenidos de cada reacción y comprueba todos los stickers por paquete e ID antes de publicar el primer mensaje. Su factoría carga los dos catálogos al validar por primera vez, con el contexto de aplicación y con fallos aislados por paquete. Una regla vacía, un fallo recuperable o un sticker inválido sustituye la reacción completa por `dialogue.demo.reply.generic.01`. Las claves y las referencias se localizan al mostrar el historial, de modo que cambiar de idioma conserva los mensajes y sus recibos.

## Demos en Android Studio

1. Ejecuta la variante **debug** y abre **Debug · Stickers de Ame** cuando el chat esté disponible. La demo parte de una historia independiente con un texto de Ame y un sticker leído de P-chan. El panel del selector está oculto dentro de la demo.
2. Pulsa **Añadir sticker de Ame** hasta ver los ocho en orden. Usa **English** o **Español** y desplázate para comparar imágenes y descripciones. Cada sticker nuevo usa el fade y la recepción corta del historial.
3. Pulsa **Volver al chat**. El historial real conserva sus mensajes y su posición de scroll. La música comparte la misma sesión y sigue durante la demo. Al reabrirla, el historial de muestra empieza de nuevo.

La galería visual de `src/debug` muestra los ocho stickers propios de Ame. **Debug · Narrativa con stickers** usa ambos paquetes en el historial real. Después de elegir una respuesta, Ame envía la bolita y, 700 ms después, LOVE del paquete de P-chan. Cuando reaparezca el selector, envía LOVE para comparar un sticker de ese paquete enviado por P-chan con la respuesta libre de Ame. [Guía de autoría de diálogos](dialogues.md)
