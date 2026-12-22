# Reloj 1.0.0: alarmas fiables, widgets y nueva navegación

> **No probado en un teléfono real.** Todo lo de esta versión pasa las pruebas automáticas (Robolectric) y lint, pero
> nadie lo ha usado aún en un teléfono. Pruébalo con una alarma de sobra antes de confiarle la importante.

> **Hay que desinstalar una vez.** Esta versión está firmada con otra clave que la 0.8.1, así que Android no la instala
> encima: hay que desinstalar Reloj e instalar la 1.0.0. **Al desinstalar se pierden las alarmas y los ajustes**:
> anota tus alarmas (hora, días, sonido) antes de hacerlo. Las versiones siguientes se actualizan encima.

**Alarmas que no fallan**
- **Aviso de próxima alarma** (de fábrica 60 min antes; 15, 30, 60 min o nunca en Ajustes) con **«Saltar la
  próxima»**: se omite solo esa vez y la alarma sigue igual; en la lista queda «Se saltará la próxima vez · toca para
  deshacer». Arka: «salta mi alarma de mañana» (`clock_alarm_skip_next`, pide confirmar en el teléfono).
- **Aviso de alarma pospuesta** («Pospuesta hasta las 6:40») con **«Descartar»**. Arka: «descarta la alarma pospuesta»
  (`clock_alarm_dismiss`, pide confirmar en el teléfono).
- **Alarma perdida:** si nadie la detiene y ya no quedan posposiciones, queda una notificación «Alarma perdida». También
  al encender el teléfono: si una alarma debía sonar hace 10 min o menos, suena entonces; si hace más (hasta 12 h),
  avisa como perdida. Arka la ve en `clock_alarms` (`missed_at`).
- **Suena antes de desbloquear tras reiniciar:** alarmas y ajustes viven en el almacenamiento protegido del dispositivo
  (arranque directo); se mueven solos la primera vez.
- **Durante una llamada** suena muy bajo (1/8 del volumen) y sin subir, leyendo solo el modo de audio: sin permiso de
  teléfono.
- **Botones físicos** (Ajustes › Botones de volumen: Posponer, Detener o Nada; también cámara y auricular) y **botón de
  encendido** (Ajustes › Botón de encendido, de fábrica Nada). El temporizador siempre se detiene.
- **Volumen de alarma** con deslizador en Ajustes (avisa si está a cero), **posponer de las alarmas nuevas** e **inicio
  de semana** (Teléfono, lunes, sábado o domingo).
- Arka: «cambia mi alarma de las 6 a las 6:30» (`clock_alarm_update`, nueva).
- *Sin intención en Arka (son de la pantalla o del sistema):* notificaciones, arranque directo, llamada, botones y
  estos ajustes.

**Temporizador y cronómetro**
- **Notificación del temporizador** con cuenta atrás, Pausar/Reanudar, +1 min y Cancelar; se ve en la pantalla de
  bloqueo si lo dejas así (Ajustes › Mostrar en la pantalla de bloqueo). Arka: «¿cuánto le queda al temporizador?»,
  «pon un temporizador de 5 minutos», «pausa el temporizador», «cancela el temporizador» (`clock_timer_status`,
  `clock_timer_start`, `clock_timer_pause`, `clock_timer_cancel`).
- **Tiempo agotado a pantalla completa:** cuánto pasó desde que terminó («−00:12»), **+1 min**, **Repetir** y
  **deslizar hacia arriba para detener**; vibración del temporizador con su interruptor.
- **Temporizadores guardados con icono** (Temporizador, Trabajo, Dormir, Deporte, Comida, Estudio; iconos propios) y
  aviso si ya hay uno igual.
- **Notificación del cronómetro** (Vuelta, Pausar/Reanudar, Reiniciar), **máximo 99 vueltas** y **«Copiar vueltas»** en
  el menú «más». Arka: «¿qué vueltas llevo?» (`clock_stopwatch_laps`).

**Escritorio**
- **Widgets:** reloj con fecha y próxima alarma; **dos zonas** (tu hora y tu ciudad de residencia); **reloj mundial de
  3 ciudades** (tócalo para cambiarlas); próxima alarma; temporizador y cronómetro.
- **Salvapantallas** (Ajustes de Android › Pantalla › Salvapantallas): digital o analógico, con **modo nocturno** rojo
  y atenuado; se mueve cada minuto.
- **Atajos del icono:** Nueva alarma, Cronómetro (inicia o pausa) y Nuevo temporizador.
- **Órdenes de otras apps:** «descartar alarma» y «posponer alarma» nunca actúan en silencio: abren la alarma que suena
  o dejan una petición que confirmas en Reloj.
- *Sin intención en Arka:* widgets, salvapantallas y atajos son del escritorio.

**Listas y navegación**
- **Barra de 4 pestañas abajo** (Alarma, Reloj mundial, Temporizador, Cronómetro) y **botón central** con botones a los
  lados según la pestaña; el «+» y las opciones de cada pestaña en el menú «más».
- **Seleccionar varias** (menú «más» › Seleccionar, «Todo») y eliminarlas tras preguntar. **Deslizar a la izquierda**
  para eliminar una, con **«Deshacer»**. Mantener pulsado ahora empieza la selección (ya no elimina).
- **Reordenar ciudades** arrastrando el asa (también con lector de pantalla: Subir/Bajar) y **ciudad de residencia**
  (la eliges tú; Reloj no lee la ubicación). Arka: «añade Madrid al reloj mundial», «quita Tokio», «pon Madrid
  primero», «¿qué ciudades tengo?» (`clock_city_add`, `clock_city_remove`, `clock_city_move`, `clock_cities`).
- Atrás en Alarma deja Reloj en segundo plano.

**Oraciones (oculto de fábrica)**
- Ajustes › Mostrar Oraciones añade la pestaña: Fajr, salida del sol, Dhuhr, Asr, Maghrib e Isha **calculados en el
  teléfono** con la posición del sol (9 métodos, Asr estándar o hanafí, regla para latitudes altas), fecha de la Hégira
  ajustable ±2 días y una alarma por oración con minutos antes o después. El lugar se escribe a mano (nombre, latitud y
  longitud): sin internet ni ubicación. Arka: «¿a qué hora es Maghrib hoy?» (`clock_prayer_times`).

**La IA nunca borra ni apaga alarmas sola**
- `clock_alarm_delete` (ahora también con varias), apagar con `clock_alarm_enable`, `clock_alarm_skip_next` y
  `clock_alarm_dismiss` **solo piden**: aparece «Confirma en el teléfono» (notificación con Confirmar, que en Android 12
  o posterior exige desbloquear, y diálogo en Reloj). Nada cambia hasta que tocas Confirmar; la petición caduca a los 10 min. Arka puede
  ver en qué quedó con `clock_confirmation_status`.

**Permisos y privacidad**
- No se pide ningún permiso nuevo y sigue **sin permiso de internet**. **Alarmas exactas** (`USE_EXACT_ALARM`, y
  `SCHEDULE_EXACT_ALARM` hasta Android 12L): Reloj es una app de reloj y alarmas; las alarmas, el temporizador y las
  oraciones tienen que sonar al minuto exacto aunque el teléfono duerma, que es justo el uso que Android permite.
- Los textos de privacidad dicen ahora lo que hace Reloj (IPC con Arka, almacenamiento protegido, sin ubicación); las
  líneas de «Modo MCP con relay» de la familia ya no se muestran porque Reloj no las usa. Se añade `LICENSE`
  (Apache 2.0), que los términos ya citaban.

# Reloj 0.8.1: estados y errores

- **Alarma vacía:** dice qué hacer y trae el botón «Agregar alarma», en vez de una línea gris.
- **Reloj mundial sin ciudades:** explica para qué es la lista, con «Agregar ciudad».
- **Seleccionar ciudad:** si la búsqueda no encuentra nada, lo dice y sugiere otra forma de buscar.
- **Sonido, «Añadir nuevo»:** si el archivo no sirve o no hay app de archivos, el aviso queda justo debajo (ya no solo un mensaje que se va).
- **Temporizador:** con las ruedas en 00:00:00 aparece «Elige al menos 1 segundo» bajo las ruedas (también al agregar uno).

# Reloj 0.8.0: conexión IPC con Gateway Hub

- **Sin Modo MCP, relay ni tokens:** las herramientas de Reloj solo llegan a **Arka (Gateway Hub)** por IPC nativo de
  Android firmado (`FAMILIA.md` §3): solo el paquete oficial de Arka con la misma firma, cada petición firmada con
  HMAC-SHA256 por sesión y sin puertos ni enlace público.
- **Ajustes › «Conexión IPC con Gateway Hub»:** un interruptor (apagado de fábrica), «Ir al Hub» y las últimas llamadas
  (cuándo, qué herramienta, resultado; nunca argumentos ni respuestas). Si Arka deja de llegar a Reloj, enciéndelo.
- Se borran del teléfono el token y la clave del relay que guardaba la versión anterior.
- **Sin permiso de internet:** Reloj ya no lo necesita.

# Reloj 0.7.0

- **Historial de accesos del Modo MCP:** cada petición que llega por el enlace público, o desde otra app del
  teléfono, queda anotada: cuándo, desde qué dirección, la respuesta (401 token equivocado, 429 demasiadas…) y qué
  herramienta se pidió; nunca el token ni los argumentos. Las últimas 200, solo en el teléfono y fuera de copias.
  Solo Arka (misma firma) lo lee y lo muestra en MCP › Puertos, con aviso si alguien insiste. Esta app no abre
  ningún puerto: solo el hub, con su token, llega a ella por el relay.

# Reloj 0.6.0

- **Ajustes de Stone, compartidos por toda la familia** (módulo `familia`, el mismo código en todas las apps): Ajustes
  suma **Personalización** (Temas y personalización, **Pantalla inmersiva**, Idioma), **Sistema** (Modo MCP, que abre Arka) y **Ayuda y
  acerca de Reloj** (**Opiniones y sugerencias**, **Sobre Reloj**).
- **Temas y personalización** en su propia página, como en Stone: vista previa en vivo, tema, color de acento con la
  paleta y el mezclador **«Mío»** (cualquier color), **tamaño de letra**, icono de la app y «Restablecer personalización».
- **Nueva: Pantalla inmersiva**: oculta las barras del sistema en toda la app (apagada de fábrica). Android las muestra
  un instante al deslizar desde el borde.
- **Nuevo: Idioma** dentro de la app (Español o English); se abre de nuevo en el elegido.
- **Nueva: Opiniones y sugerencias** (de Stone): reportar error (con categoría), sugerir función o enviar opinión, hasta
  4 capturas y, si quieres, versión, Android y pantalla. Nada se envía solo: eliges la app para compartirlo.
- **Nuevo: Agitar para reportar** (encendido de fábrica, se apaga en Opiniones y sugerencias): una sacudida deliberada
  abre «Reportar error» con la captura de lo que estabas viendo ya adjunta (queda en la memoria temporal de la app).
- **Nueva: Sobre Reloj**: icono, versión, Calificarnos (GitHub), Política de privacidad, Términos de servicio y Licencias
  de código abierto.

