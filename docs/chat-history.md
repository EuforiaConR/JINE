# Historial de JINE

Room 2.8.5 guarda el historial local en `databases/pchan_game.db`. Una instancia de `PchanDatabase` y un `ChatHistoryRepository` viven durante el proceso de la aplicación. DataStore sigue a cargo del idioma y los volúmenes. [Versiones de Room](https://developer.android.com/jetpack/androidx/releases/room)

## Esquema v2 y migración

Room exporta el esquema con KSP 2.3.6 en Debug y Release. La migración explícita de [v1](../app/schemas/com.euforia.jine.data.local.PchanDatabase/1.json) a [v2](../app/schemas/com.euforia.jine.data.local.PchanDatabase/2.json) conserva las filas, sus secuencias y el marcador de historial. Añade un checkpoint vacío con revisión 0.

- `messages` conserva el ID de dominio único, el remitente y el contenido tipado, la hora original y el primer recibo. La clave `sequence` autogenerada fija el orden de publicación, incluso con fechas iguales o regresivas. Un recibo solo modifica `read_at` y conserva su fila.
- `TEXT` guarda una clave de traducción y `STICKER` guarda paquete e identificador. Ame admite `ame` y `pchan`. P-chan admite `pchan`. El mapper valida estas referencias sin buscar las imágenes. Si un asset deja de existir, el mensaje sigue en el historial y la interfaz usa su aviso habitual.
- `history_metadata` marca la inicialización. La primera carga escribe los mensajes de bienvenida, el marcador y el checkpoint inicial en una transacción. Un historial marcado como inicializado puede estar vacío.
- `free_chat_checkpoint` guarda la revisión y, durante una reacción, su ID y el índice de la próxima respuesta. `free_chat_pending_sends` guarda los IDs del lote abierto en orden de aceptación. `free_chat_reply_items` guarda la lista completa de contenidos que se eligió al publicar la primera respuesta. El primer recibo de cada envío sigue en `messages`.

Después de migrar una base v1, los mensajes viejos, incluso los stickers sin leer, quedan en el historial. Se recuperan como trabajo únicamente los envíos y las reacciones registrados en un checkpoint v2. Una fila inválida, un historial sin su marcador o un checkpoint inconsistente se presentan como error de lectura.

Un tipo de contenido nuevo, como imágenes, requiere revisar el mapeo, subir la versión y definir una migración explícita que preserve las filas de v1. Se mantiene el archivo ante errores de apertura, corrupción o versión incompatible. Room usa el driver SQLite incluido en la aplicación para controlar la apertura del archivo. Las reglas actuales de Auto Backup también se aplican a esta base interna. Android puede restaurarla en una reinstalación o transferencia según el dispositivo y su configuración. [Migraciones de Room](https://developer.android.com/training/data-storage/room/migrating-db-versions) · [Android Auto Backup](https://developer.android.com/identity/data/autobackup)

## Lectura y guardado automático

Inicio y Ajustes se habilitan con la carga de preferencias. JINE espera su propia lectura antes de montar el selector, el historial y el audio del chat. Con un fallo al leer, JINE ofrece **Reintentar** y permite volver a Inicio. La primera presentación toma los mensajes cargados como historial establecido, en silencio y con el idioma vigente.

`ChatViewModel` conserva los trabajos y esperas de la comunicación. El repositorio mantiene la proyección visible del historial y el checkpoint, y concede la ejecución a un solo motor a la vez. Un nuevo propietario puede recuperarlos al liberarse el anterior.

La cola FIFO conserva el orden global de los mensajes y recibos narrativos y libres. Cada aceptación, lectura, primera respuesta y siguiente emisión de la comunicación libre guarda su mensaje o recibo junto con el nuevo checkpoint en una transacción de Room. El motor refleja el cambio al instante y conserva el ID y la fecha de la operación para los reintentos.

El escritor valida la revisión esperada. Cuando una escritura ya dejó la revisión resultante, solo la reconoce como confirmada si el checkpoint y el efecto guardado coinciden. Si falla una operación, permanece a la cabeza y **Reintentar** reanuda la cola completa. Mientras tanto, el chat sigue funcionando y el aviso indica que hay mensajes todavía sin guardar.

## Recuperación

Un proceso nuevo continúa desde el último paso confirmado en Room. Reinicia completo el intervalo que estaba pendiente, sin calcular tiempo transcurrido fuera de la app. Un sello de tiempo del historial tampoco cambia el orden de publicación.

| Paso guardado | Continuación al iniciar el motor |
| --- | --- |
| Sticker abierto sin leer | Leer tras 650 ms. Cuando todos estén leídos, preparar durante 950 ms. |
| Lote abierto ya leído | Preparar durante 950 ms. Un nuevo envío vuelve a iniciar esa espera. |
| Reacción guardada | Publicar el próximo contenido tras 700 ms. Leer en paralelo cualquier envío abierto. |
| Reacción completada | Preparar el siguiente lote admitido o dejar el chat disponible. |

Una reacción guardada utiliza los contenidos elegidos en el compromiso y sus referencias originales. Si desapareció un sticker, la entrada aparece con el aviso localizado de recurso no disponible. Al reiniciar el proceso, el historial narrativo conserva sus mensajes publicados. Las preguntas, reservas y esperas narrativas siguen en memoria hasta la fase 3.2c. Navegar o rotar con el mismo ViewModel conserva las esperas y el ancla de lectura.

## Verificación

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:connectedDebugAndroidTest
```

La verificación de 3.2b generó el esquema v2 con KSP, conservó el esquema v1 y compiló Debug, Release y el APK de instrumentación. Pasaron las 132 pruebas unitarias y las 115 pruebas instrumentadas. La suite de Android incluye una base v1 construida desde el esquema exportado, reaperturas de Room, un fallo inducido entre el mensaje y su checkpoint, y recuperación con rotación y cambio de idioma.

La compilación usó una salida temporal debido a un JAR bloqueado en el directorio de compilación habitual. Para la instrumentación se instalaron los APK de Debug y de pruebas en un emulador aislado con API 37 y se ejecutó la suite completa con AndroidJUnitRunner a través de ADB.

```powershell
adb -P 5068 -s emulator-5594 shell am instrument -w com.euforia.jine.test/androidx.test.runner.AndroidJUnitRunner
```

En ese emulador, instalar 3.2b encima de 3.2a conservó las seis filas del historial de prueba, el recibo de lectura, el inglés y los tres volúmenes ajustados. En una instalación limpia, terminar el proceso después del texto de LOVE dejó cinco filas y el checkpoint en revisión 3. Al relanzar, se añadió únicamente el sticker pendiente y la revisión 4 dejó la reacción completada.

1. En un dispositivo de prueba, crea historial en 3.2a, cambia idioma y volúmenes, e instala 3.2b encima. Verifica los mensajes y recibos anteriores y los valores de Ajustes.
2. Envía LOVE y termina el proceso con `adb shell am force-stop com.euforia.jine`. Ábrelo con `adb shell am start -n com.euforia.jine/.MainActivity`. Repite el cierre durante lectura, durante preparación, después del primer texto y al terminar la reacción. La respuesta debe completar el contenido pendiente desde el último paso confirmado.
3. Envía otro sticker mientras Ame responde. Al relanzar, comprueba que su lote espere a la reacción anterior. Prueba también salir a Inicio o Ajustes y rotar durante la espera. Esas acciones conservan el ViewModel y sus tiempos.
4. Termina el proceso mientras JINE muestra una pregunta narrativa. Tras abrir, comprueba que los mensajes ya publicados siguen presentes y el selector está disponible.
