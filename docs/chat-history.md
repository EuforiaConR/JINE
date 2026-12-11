# Historial de JINE

Room 2.8.5 guarda el historial local en `databases/pchan_game.db`. Una instancia de `PchanDatabase` y un `ChatHistoryRepository` viven durante el proceso de la aplicación. DataStore sigue a cargo del idioma y los volúmenes. [Versiones de Room](https://developer.android.com/jetpack/androidx/releases/room)

## Esquema v1

[`app/schemas/com.euforia.jine.data.local.PchanDatabase/1.json`](../app/schemas/com.euforia.jine.data.local.PchanDatabase/1.json) es el esquema exportado por Room. El plugin de Room exporta el JSON con KSP en Debug y Release. KSP 2.3.6 se integra con Kotlin de AGP 9.5.2. La versión 2.2.10-2.0.2 intentaba usar el DSL `kotlin.sourceSets`, rechazado por el Kotlin integrado. [Compatibilidad entre KSP y AGP](https://developer.android.com/build/migrate-to-ksp#compatibility)

- `messages` conserva el ID de dominio único, el remitente y el contenido tipado, la hora original y el primer recibo. La clave `sequence` autogenerada fija el orden de publicación, incluso con fechas iguales o regresivas. Un recibo solo modifica `read_at` y conserva su fila.
- `TEXT` guarda una clave de traducción y `STICKER` guarda paquete e identificador. Ame admite `ame` y `pchan`. P-chan admite `pchan`. El mapper valida estas referencias sin buscar las imágenes. Si un asset deja de existir, el mensaje sigue en el historial y la interfaz usa su aviso habitual.
- `history_metadata` marca la inicialización. Primera carga, mensajes de bienvenida y marcador comparten una transacción. La marca también conserva un historial inicializado que esté vacío. Una fila inválida o un historial sin su marcador se presenta como un error de lectura.

Un tipo de contenido nuevo, como imágenes, requiere revisar el mapeo, subir la versión y definir una migración explícita que preserve las filas de v1. Se mantiene el archivo ante errores de apertura, corrupción o versión incompatible. Room usa el driver SQLite incluido en la aplicación para controlar la apertura del archivo. Las reglas actuales de Auto Backup también se aplican a esta base interna. Android puede restaurarla en una reinstalación o transferencia según el dispositivo y su configuración. [Migraciones de Room](https://developer.android.com/training/data-storage/room/migrating-db-versions) · [Android Auto Backup](https://developer.android.com/identity/data/autobackup)

## Lectura y guardado automático

Inicio y Ajustes se habilitan con la carga de preferencias. JINE espera su propia lectura antes de montar el selector, el historial y el audio del chat. Con un fallo al leer, JINE ofrece **Reintentar** y permite volver a Inicio. La primera presentación toma los mensajes cargados como historial establecido, en silencio y con el idioma vigente.

`ChatViewModel` conserva el estado de la comunicación. Para publicar, registra una operación en el repositorio y presenta el cambio inmediatamente, con el mismo ID y timestamp que se escriben en Room. La cola FIFO retiene cada inserción y cada recibo, incluso con la Activity cerrada durante el mismo proceso. El escritor confirma el guardado cuando termina toda la cola. Si falla una operación, permanece a la cabeza y **Reintentar** reanuda la cola completa. Mientras tanto, el chat sigue funcionando y el aviso indica que hay mensajes todavía sin guardar.

Cerrar el proceso conserva únicamente las operaciones confirmadas. Al crear otro motor, JINE vuelve al selector con el prefijo guardado. Los mensajes enviados que sigan sin leer conservan ese estado. La recuperación de lotes y las posiciones narrativas corresponden a las fases 3.2b y 3.2c. Navegar o rotar dentro del mismo ViewModel conserva la conversación activa y el ancla de lectura. Una apertura nueva sigue el final del historial. Si Android restaura un destino y una posición guardada, Compose los aplica sobre la lista recuperada. JINE carga la lista completa y las escrituras modifican filas individuales.

## Verificación

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:connectedDebugAndroidTest
```

En la verificación de 3.2a compilaron Debug y Release y pasaron 122 pruebas unitarias y 108 instrumentadas en Android API 37. El runner de Gradle perdió acceso al emulador aislado, así que la ejecución instrumentada se completó mediante ADB y AndroidJUnitRunner. Una actualización desde 3.1 conservó el inglés y los tres volúmenes. En otra comprobación, después de enviar OK y LOVE, dos procesos consecutivos recuperaron las mismas ocho filas de SQLite, incluidos los dos recibos.

En un emulador o dispositivo de prueba, actualiza desde 3.1, envía OK y LOVE y elige una opción de la demo narrativa. Espera a que los mensajes se guarden, termina el proceso con `adb shell am force-stop com.euforia.jine` y abre la app otra vez. Comprueba el mismo orden, los recibos, el idioma y el volumen. Repite el cierre mientras se prepara una reacción o mientras el chat espera una opción. La apertura recupera el historial guardado y permite un envío nuevo.
