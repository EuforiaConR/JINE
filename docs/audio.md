# Audio de JINE

JINE reproduce música de fondo con [AndroidX Media3 ExoPlayer 1.11.1](https://developer.android.com/jetpack/androidx/releases/media3#1.11.1) y efectos con `SoundPool`.

| Asset | Cuándo suena |
| --- | --- |
| `audio/music/mainloop_normal.ogg` | Automáticamente al entrar en primer plano con foco. Se repite en bucle y conserva su posición entre pausas. |
| `audio/sfx/poko_click.wav` | Una vez cuando el chat acepta un sticker o una opción narrativa. |
| `audio/sfx/jine_send_stamp.wav` | Una vez al terminar la aparición de un mensaje nuevo de P-chan. Con escala de animación cero, el final es inmediato. |
| `audio/sfx/jine_recieve.wav` | Una vez al comenzar la aparición de cada mensaje nuevo de Ame. |

## Sesión y recursos

- `AudioSessionViewModel` retiene `JineAudioManager`, un ExoPlayer y un SoundPool entre recreaciones de Activity. Usa el contexto de aplicación y libera los recursos cuando se limpia el ViewModel. Una sesión nueva comienza desde el inicio de la pista y usa los niveles recuperados del Panel de control.
- `Media3MusicPlayer` prepara `asset:///audio/music/mainloop_normal.ogg` una vez con `REPEAT_MODE_ONE`. `pause()` conserva la posición y `play()` continúa desde ella. El OGG se lee directamente de los assets. Un error de música se registra con la etiqueta `JineAudio` y deshabilita el reproductor de esa sesión. Los SFX siguen sujetos al foco y a su propia disponibilidad.
- `SoundPoolEffectPlayer` precarga los tres WAV mediante descriptores. Cada efecto queda disponible tras la confirmación de Android. Los intentos anteriores se descartan. El pool admite ocho voces de prioridad uniforme y mantiene un registro acotado de streams para poder detenerlas.
- `ChatSoundCoordinator` consume interacciones aceptadas y eventos de aparición de todo el historial. El sonido de envío sigue el fade real. Scroll, recibos, idioma y cambios de panel no generan efectos. En debug y release se usa el mismo propietario de audio.

## Foco y volumen

- `JineAudioManager` solicita un único foco `AUDIOFOCUS_GAIN` en primer plano mediante `AudioManager`. ExoPlayer usa atributos de música de juego con su gestión automática de foco desactivada. Una interacción del chat nunca solicita foco. [Política de audio focus de Android](https://developer.android.com/media/optimize/audio-focus)
- Al salir de `RESUMED`, el manager pausa la música, detiene las voces SFX, descarta los efectos de envío pendientes y abandona el foco. Una pérdida transitoria, incluida la petición de ducking, pausa ambas salidas y conserva la solicitud para un eventual `GAIN`. Ante denegación o pérdida permanente, se espera al siguiente resume o a un cambio explícito de un canal de silencio a audible. Los callbacks de solicitudes y pantallas obsoletas se ignoran. La reproducción funciona en primer plano y su posición vive en memoria.
- Los efectos también requieren que el chat esté montado. JINE espera a que el motor recupere el historial y su checkpoint antes de montar los efectos. Al recuperar el permiso para reproducirlos, el manager toma `ChatViewModel.uiState.value.messages` como línea base silenciosa. El siguiente contenido de una reacción recuperada usa el sonido y el fade habituales si se publica con JINE abierto. [Historial de JINE](chat-history.md)
- `AudioSessionViewModel.setVolumes` recibe `ChatAudioVolumes(master, sfx, bgm)`, con valores entre `0f` y `1f`. El volumen efectivo es `master * sfx` para voces nuevas y `master * bgm` para la música. Silenciar BGM pausa el tema en su posición actual. Silenciar SFX detiene las voces y descarta los efectos pendientes. Con ambos canales silenciados se abandona el foco.
- El Panel de control modifica `PhoneSettingsViewModel`. El enlace de la Activity mantiene el audio silenciado durante la carga inicial y aplica los volúmenes recuperados antes de reproducir. Un cambio de nivel se aplica en vivo mientras se guarda en DataStore. Navegar dentro del teléfono conserva la posición de reproducción. [Panel de control](settings.md)

## Comprobación en el dispositivo

1. Abre la variante debug con el volumen de música habilitado. El tema normal arranca al recuperar los ajustes y el historial inicial queda en silencio. Si no suena, revisa Logcat con la etiqueta `JineAudio`.
2. Envía OK, LOVE y varios stickers seguidos. Comprueba que la música continúa, que suena el efecto de envío al acabar cada fade y que cada mensaje de Ame suena una sola vez.
3. Abre **Debug · Demo narrativa**, prueba cada decisión y regresa al selector. El control de demo queda en silencio y la música conserva su posición durante el diálogo.
4. Pulsa Inicio, bloquea la pantalla o cambia a otra app con audio. Comprueba que JINE se silencia. Al volver, revisa que la música continúe desde donde se pausó y que los mensajes anteriores queden en silencio.
5. Recrea la Activity con un diálogo activo. Comprueba que la música sigue desde su posición anterior y que se puede continuar la conversación. Escucha la vuelta del final al comienzo para evaluar la continuidad del bucle.
6. Cierra el proceso del simulador y vuelve a abrirlo. La sesión nueva empieza el tema desde el principio con los últimos volúmenes guardados. Con general o música a cero, el tema queda en silencio desde el arranque.
