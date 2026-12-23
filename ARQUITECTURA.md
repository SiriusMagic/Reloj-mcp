# Arquitectura de Reloj

Carpeta = package (`android/app/src/main/java/com/zirakusa/reloj/`):

| Carpeta | Qué hay |
|---|---|
| `data/` | `Orders` (órdenes estándar de Android: días de `Calendar`, alarma sin duplicar y sin tocar la que ya existe, temporizador; con pruebas).  Lógica pura, con pruebas. `Alarm` (hora, días, fecha, desactivar al sonar, `Sound`, etiqueta, posponer, `Vibration`, posposición en curso) y `AlarmStore` (JSON en las preferencias «reloj»); `SoundFiles` (nombres seguros de los sonidos añadidos); `Schedule` (próximo sonido con festivos y posposición, `Until` «sonará en», `Repeat` «lun a vie»…) y `Holidays` (feriados de Ecuador con Carnaval y Viernes Santo desde la Pascua); `Timers` (`CountDown`, `Stopwatch`, `Preset`, `Format`); `Cities` (catálogo A-Z, búsqueda sin acentos, ciudad o zona IANA); `Settings` (ajustes tipados sobre `KeyValues`); `SplitValues` reparte las claves: en «reloj» (almacenamiento protegido del dispositivo, arranque directo) solo las alarmas y lo que usan para sonar (festivos, subida, «Silenciar tras», botones, aviso previo, posponer de las nuevas, plan de arranque); todo lo demás (`SplitValues.PRIVATE` y `widget_*`: lugares, ciudades, temporizadores, cronómetro, peticiones, tema, salvapantallas, inicio de semana) en «reloj_private» (normal, cifrado hasta desbloquear). `SharedValues.migrate` mueve los valores antiguos al desbloquear. Los sonidos propios (`files/sounds`) tampoco se leen antes del desbloqueo: suena el tono predeterminado. `Reliability` (`Upcoming` aviso previo, `Boot` alarmas atrasadas al encender, `Buttons` y `RingVolume` botones y volumen en llamada, `Lists.move`, `DreamLook`); `Schedule.skipNext` (saltar la próxima con `Alarm.skipAt`); `Confirmations` (`AskStore`: lo que Arka pide borrar, apagar, saltar o descartar, y quitar ciudades, espera «Confirmar» en el teléfono, caduca a los 10 min); `Prayers` (horarios de oración por posición del sol, 9 métodos, Hégira); `WorldWidget`. |
| `ui/` | `ClockState` (único dueño del estado: pestaña y página, alarmas y la que se edita, ciudades, temporizador, cronómetro y ajustes) y `RelojApp` (barra de pestañas abajo, `MainControls` encima, barra «Deshacer», diálogo de confirmación de Arka; páginas encima; `AppActions`, `SoundSource`, `AlarmVolume`, `Issue`). |
| `ui/screens/` | `AlarmsScreen`, `AlarmEditor` y `EditorPages` (Repetir, Sonido con «Añadir nuevo», Vibrar, Posponer), `Wheel` (ruedas de hora y fecha), `WorldScreen` (reloj analógico ↔ digital al tocarlo, ciudades) y `CityPicker` (A-Z con índice y buscador), `TimerScreen` (ruedas, temporizadores guardados, anillo, «Agregar temporizador»), `StopwatchScreen` (vueltas), `SettingsScreen` y `SettingsParts` (igual que en las apps hermanas), `RingScreen` (alarma o tiempo agotado; deslizar hacia arriba), `Fab` (botón central y laterales por pestaña), `ListParts` (selección, deslizar para borrar), `ClockFaces`, `PrayerScreen`/`PrayerSettings`, `SettingsSections`, `Texts` (textos con el idioma del teléfono e inicio de semana) y `Chrome`. Solo pintan y avisan. |
| `ui/theme/` | `Theme`: `ThemeMode` (Sistema, Claro, Oscuro azul marino, Negro puro de fábrica), `Accent` (naranja de fábrica…) y `ClockColors`. |
| `mcp/` | Herramientas para Arka por IPC firmado (`HubLinkProvider` sobre `familia` › hub, `FAMILIA.md` §3; `McpMode` las responde): `Tokens` (`Access` y `Token`: el token `rel_…` se genera en memoria en cada arranque y nunca se guarda), `ClockTools` (20 herramientas `clock_*`, ver README; borrar, apagar, saltar y descartar crean una petición en `AskStore`; a través de `ClockData`), `McpHandler`, `McpMode` (`LiveData` guarda, reprograma y avisa a la pantalla) y `HubLinkProvider` (módulo `clock_`). |
| `AlarmScheduler.kt` | `AlarmScheduler.sync` (cada alarma y oración como `setAlarmClock`, el temporizador como alarma exacta, despertar inexacto para el aviso previo; refresca avisos y widgets) y `AlarmReceiver` (suena; al arrancar, también antes de desbloquear, `boot` hace sonar lo atrasado ≤10 min o lo avisa como perdido). |
| `Notices.kt` / `ControlReceiver.kt` | Notificaciones de próxima alarma, pospuesta, perdida, temporizador, cronómetro y confirmaciones (sin botones ni datos: abren Reloj). A `ControlReceiver` (no exportado) solo van pausar, seguir, +1 min y vuelta; «Saltar la próxima» y «Descartar» abren Reloj y preguntan. |
| `Widgets.kt` / `ClockDream.kt` | Widgets (reloj, dos zonas, 3 ciudades, alarma, temporizador) y salvapantallas. |
| `RingService.kt` / `Ringing.kt` | Servicio en primer plano que suena (volumen creciente), vibra y muestra la notificación de pantalla completa, cuyo botón solo abre `RingActivity` (allí están Posponer y Detener); se pospone solo tras «Silenciar tras». `Ringing` guarda lo que suena y qué hacen Posponer y Detener. |
| `RingActivity.kt` | La alarma sonando sobre la pantalla de bloqueo; botones físicos según Ajustes. |
| `Sounds.kt` | Tonos de alarma del teléfono, sonidos propios (copiados a `files/sounds`, máx. 50 MB) y `Player`. |
| `Summary.kt` | `SummaryLines` (pura, con prueba) y `SummaryProvider`: el resumen de familia para Inicio, solo para apps con la misma firma. |
| `MainActivity.kt` | Crea el estado, reprograma, «Añadir nuevo» (Filem primero, si no las apps de archivos), permisos (notificaciones, pantalla completa, alarmas exactas), atajos, widget de ciudades, órdenes de descartar/posponer (nunca en silencio), copiar, volumen de alarma e «Ir al Hub». |

## Quién hace cada cosa (1.0.1)
- **Lo que pide la IA:** `ClockTools` → `AskStore` (`data/Confirmations.kt`: copia entera de las alarmas y de cómo quedarían, 3 a la vez y
  5 cada diez minutos por quien pide, 10 minutos) → `Notices` (notificación sin botones ni datos) → `ui/AskDesk.kt` y
  `ui/screens/AskScreen.kt`: la persona lee y confirma eso, una vez, o nada (`CHANGED` si la alarma ya no es la misma).
- **`MainActivity` es exportada:** las órdenes `AlarmClock` solo valen si entraron por el alias `.SetAlarm` (permiso `SET_ALARM`), una
  vez; lo demás que llega en un `Intent` solo abre pestañas o preguntas (`DoorsTest`).
- **Botones de notificación:** cualquier app con acceso a notificaciones puede pulsarlos, así que ninguno calla una alarma.
- **Lo que sale:** nombres de alarmas y temporizadores y el lugar de Oraciones pasan por `data/Secrets.kt` (la misma copia que SMS,
  Teléfono y Filem), a Arka y a Inicio.

Reglas:
- Texto visible en `res/values/strings.xml` (español) y `values-en` (los nombres de ciudades son datos, en español; el
  país sale en el idioma del teléfono).
- Colores siempre de `ClockColors`.
- Archivos de pantalla de unas 150 líneas como mucho; si crece, se divide.
- `ScreenshotsTest` usa un reloj fijo (sábado 21 nov 2026, 6:36:40, Ecuador) y `RelojApp(ticking = false)`.

## Ajustes compartidos (módulo `familia/`)
`android/familia` trae los Ajustes que toda la familia copia de Stone: Temas y personalización (`LookPage`: vista previa,
tema, acento con «Mío», tamaño de letra, icono), Pantalla inmersiva, Idioma, Conexión IPC con Gateway Hub, Opiniones y sugerencias (con
«Agitar para reportar» y captura) y «Sobre Reloj». El tema de la app lo envuelve con `FamiliaHost` y le pasa sus colores;
Ajustes pinta `FamiliaSettingsRows` y abre `FamiliaPageScreen`. **No se edita aquí**: el original vive en Inicio
(`laucher-mcp/android/familia`) y se copia con `python3 tools/sync_familia.py`. Sus pruebas corren con
`:app:testDebugUnitTest`.
