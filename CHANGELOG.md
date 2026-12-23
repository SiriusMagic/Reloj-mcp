# Reloj 1.0.1: nadie calla una alarma sin que lo toques en Reloj

> **No probado en un teléfono real.** Pasa las pruebas en el ordenador, con datos inventados y ataques simulados.
>
> **Reduce el riesgo, no lo elimina.** Una app con permiso de **accesibilidad** puede leer la pantalla y tocar por ti: contra
> eso esta app no puede hacer nada. Los códigos en los nombres de las alarmas se
> reconocen por patrones.

**Fallos corregidos**
- **Otra app podía confirmar por ti.** La notificación «Arka pide eliminar…» llevaba los botones «Confirmar» y «Rechazar», y
  cualquier app con acceso a las notificaciones puede pulsar botones ajenos. Ahora la notificación no tiene botones ni dice de
  qué alarma se trata: abre Reloj, donde lees la petición entera y decides.
- **Lo mismo con «Saltar la próxima», «Descartar», «Posponer» y «Detener».** Esos botones de las notificaciones ahora solo abren
  Reloj: los dos primeros preguntan; la alarma que suena se pospone o se detiene en su pantalla (o con los botones físicos,
  como antes). Se quitan «Cancelar» del temporizador y «Reiniciar» del cronómetro; pausar, seguir, +1 min y vuelta se quedan.
- **Órdenes que se saltaban su permiso.** «Pon una alarma», «pon un temporizador» y «descarta la alarma» tienen una puerta con el
  permiso de alarmas de Android, pero la pantalla principal también las aceptaba enviadas directamente. Ahora solo valen por
  esa puerta, y no se repiten al volver desde las apps recientes.
- **Arka podía mover una alarma encendida** a otra hora sin preguntar, que es otra forma de que no suene.

**Lo que pide la IA**
- Esperan tu «Confirmar» dentro de Reloj: eliminar, desactivar, saltar, descartar, quitar ciudades y, nuevo, **cambiar la hora, los
  días o la fecha de una alarma encendida** (`clock_alarm_update`). *Arka: «cambia mi alarma de las 6 a las 6:30».*
- Lees cada alarma como es y cómo quedaría. Si cambió desde que se pidió, no se hace nada.
- Como mucho 3 peticiones esperando y 5 cada diez minutos (`TOO_MANY`); caducan a los 10 minutos.
- Siguen inmediatas: crear una alarma, un temporizador o una ciudad, encender una alarma apagada, y cambiar el nombre o la
  posposición. **Arka sigue sin poder parar ni posponer la que está sonando.**
- Los códigos, tarjetas y cuentas en los nombres de alarmas y temporizadores salen como `••••••`, a Arka y a Inicio.

**Órdenes de otras apps**
- «Pon una alarma» y «pon un temporizador» de Android siguen funcionando, también sin mostrar nada si la app que lo pide tiene el
  permiso de alarmas (es el contrato de Android). Solo añaden. «Descartar» pregunta; «posponer» solo abre la que suena.

**Conexión con Arka**
- **Solo tú la enciendes, dentro de Reloj** (Ajustes › Conexión IPC con Gateway Hub).
- **Dura 1, 7 o 30 días** (7 de fábrica). **Al actualizar queda apagada** y la app lo explica una vez.
- **Toda petición va firmada**, siempre. Las versiones de Arka que no firman dejan de funcionar.

**Lo que pierdes:** posponer o detener desde la propia notificación (un toque más), «Cancelar» y «Reiniciar» en las
notificaciones, un toque para lo que pide Arka y encender de nuevo la conexión cada cierto tiempo.

# Reloj 1.0.0: alarmas fiables, widgets y nueva navegación

> **No probado en un teléfono real.** Todo lo de esta versión pasa las pruebas automáticas (Robolectric) y lint, pero
> nadie lo ha usado aún en un teléfono. Pruébalo con una alarma de sobra antes de confiarle la importante.

> **Hay que desinstalar una vez.** Esta versión está firmada con otra clave que la 0.8.1, así que Android no la instala
> encima: hay que desinstalar Reloj e instalar la 1.0.0. **Al desinstalar se pierden las alarmas y los ajustes**:
> anota tus alarmas (hora, días, sonido) antes de hacerlo. Las versiones siguientes se actualizan encima.

**Alarmas que no fallan**
- **Aviso de próxima alarma** (de fábrica 60 min antes; 15, 30, 60 min o nunca en Ajustes) con **«Saltar la
  próxima»**: una alarma que se repite omite solo esa vez y sigue con las demás; en la lista queda «Se saltará la
  próxima vez · toca para deshacer». Una alarma de una sola vez (sin días) no tiene otra fecha, así que saltarla la
  **apaga**. Arka: «salta mi alarma de mañana» (`clock_alarm_skip_next`, pide confirmar en el teléfono).
- **Aviso de alarma pospuesta** («Pospuesta hasta las 6:40») con **«Descartar»**. Arka: «descarta la alarma pospuesta»
  (`clock_alarm_dismiss`, pide confirmar en el teléfono).
- **Alarma perdida:** si nadie la detiene y ya no quedan posposiciones, queda una notificación «Alarma perdida». También
  al encender el teléfono: si una alarma debía sonar hace 10 min o menos, suena entonces; si hace más (hasta 12 h),
  avisa como perdida. Arka la ve en `clock_alarms` (`missed_at`).
- **Suena antes de desbloquear tras reiniciar:** en el almacenamiento protegido del dispositivo (arranque directo)
  solo están las alarmas y los ajustes que usan para sonar: festivos, subida de volumen, «Silenciar tras», botones,
  aviso previo y posponer de las nuevas. Todo lo demás (lugar de Oraciones, ciudad de residencia, ciudades,
  temporizadores, cronómetro, peticiones de Arka, tema y color, salvapantallas, sonidos y vibración del temporizador y
  del cronómetro, inicio de semana) queda en el almacenamiento normal, cifrado hasta desbloquear; por eso las alarmas de
  Oraciones se programan al primer desbloqueo tras reiniciar. Los valores de antes se mueven solos a su sitio al
  desbloquear. **Los sonidos propios** se guardan dentro de Reloj en el almacenamiento normal: antes del primer
  desbloqueo, una alarma con sonido propio suena con el tono de alarma predeterminado.
- **Durante una llamada** suena muy bajo (1/8 del volumen) y sin subir, leyendo solo el modo de audio: sin permiso de
  teléfono.
- **Botones físicos** (Ajustes › Botones de volumen: Posponer, Detener o Nada; también cámara y auricular) y **botón de
  encendido** (Ajustes › Botón de encendido, de fábrica Nada). El temporizador siempre se detiene.
- **Volumen de alarma** con deslizador en Ajustes (avisa si está a cero), **posponer de las alarmas nuevas** e **inicio
  de semana** (Teléfono, lunes, sábado o domingo).
- Arka: «cambia mi alarma de las 6 a las 6:30» (`clock_alarm_update`, nueva). Cambiarla no deshace una posposición
  en curso ni un «Saltar la próxima» confirmado (si cambia la hora, se salta el mismo día a la nueva hora); encender
  con `clock_alarm_enable` solo enciende una alarma apagada y tampoco los toca.
- **Posponer desde Arka: no hay `clock_alarm_snooze`.** Posponer solo tiene sentido con la alarma sonando, y hacerlo a
  distancia la callaría sin que la persona esté; la orden de Android «posponer alarma» abre la pantalla de la alarma.
- *Sin herramienta MCP, con el motivo:* notificaciones, arranque directo, llamada y botones son del sistema o de la
  alarma sonando; volumen, aviso previo, posponer de las nuevas e inicio de semana son ajustes que se cambian en el
  teléfono.

**Temporizador y cronómetro**
- **Notificación del temporizador** con cuenta atrás, Pausar/Reanudar, +1 min y Cancelar; se ve en la pantalla de
  bloqueo si lo dejas así (Ajustes › Mostrar en la pantalla de bloqueo). Arka: «¿cuánto le queda al temporizador?»,
  «pon un temporizador de 5 minutos», «pausa el temporizador», «cancela el temporizador» (`clock_timer_status`,
  `clock_timer_start`, `clock_timer_pause`, `clock_timer_cancel`). `clock_timer_start` no reemplaza un temporizador en
  marcha o en pausa (responde `BUSY`) salvo con `replace: true`. **Estas acciones no piden confirmación:**
  `clock_timer_cancel` cancela el temporizador al momento y `replace: true` reemplaza el que estaba en marcha.
- *Sin herramienta MCP, con el motivo:* «+1 min» del temporizador (Arka puede pausar, cancelar o poner otro, y el
  botón está en la notificación y en la pantalla de tiempo agotado) y «Mostrar en la pantalla de bloqueo» (es una
  decisión de privacidad de la persona: no la cambia una IA).
- **Tiempo agotado a pantalla completa:** cuánto pasó desde que terminó («−00:12»), **+1 min**, **Repetir** y
  **deslizar hacia arriba para detener**; vibración del temporizador con su interruptor. *Sin herramienta MCP:* es la
  pantalla del temporizador sonando; Arka lo cancela o lo vuelve a poner con `clock_timer_cancel` y `clock_timer_start`.
- **Temporizadores guardados con icono** (Temporizador, Trabajo, Dormir, Deporte, Comida, Estudio; iconos propios) y
  aviso si ya hay uno igual. Arka: «pon el temporizador Sueño» (`clock_timer_start` con `preset`); el icono es solo de
  la pantalla.
- **Notificación del cronómetro** (Vuelta, Pausar/Reanudar, Reiniciar), **máximo 99 vueltas** y **«Copiar vueltas»** en
  el menú «más». Arka: «¿qué vueltas llevo?» (`clock_stopwatch_laps`). *Sin herramienta para iniciar, pausar, marcar
  vuelta o reiniciar el cronómetro:* medir tiempo necesita a la persona delante, y un retraso de la IA falsearía la
  medida; Arka solo lo lee.

**Escritorio**
- **Widgets:** reloj con fecha y próxima alarma; **dos zonas** (tu hora y tu ciudad de residencia); **reloj mundial de
  3 ciudades** (tócalo para cambiarlas); próxima alarma; temporizador y cronómetro.
- **Salvapantallas** (Ajustes de Android › Pantalla › Salvapantallas): digital o analógico, con **modo nocturno** rojo
  y atenuado; se mueve cada minuto.
- **Atajos del icono:** Nueva alarma, Cronómetro y Nuevo temporizador. Solo abren la pantalla: el cronómetro lo
  inicias tú (ninguna otra app puede iniciarlo ni pausarlo).
- **Órdenes de otras apps, según el contrato de Android:** «poner alarma» sin «sin mostrar» abre el editor ya
  rellenado y solo guarda si tocas Guardar; con «sin mostrar» crea la alarma nueva, pero una igual que ya existe se deja
  como está (no se enciende ni se cambia). «Poner temporizador» nunca reemplaza uno en marcha: lo dice y abre
  Temporizador. «Descartar alarma» y «posponer alarma» nunca actúan en silencio. Con una alarma sonando, las
  dos abren su pantalla. Sin ninguna sonando, «descartar» deja una petición que confirmas en Reloj (terminar una
  posposición, o saltar la próxima si es dentro de 24 h) y «posponer» solo abre Reloj, sin cambiar nada.
- *Sin intención en Arka:* widgets, salvapantallas y atajos son del escritorio.

**Listas y navegación**
- **Barra de 4 pestañas abajo** (Alarma, Reloj mundial, Temporizador, Cronómetro) y **botón central** con botones a los
  lados según la pestaña; el «+» y las opciones de cada pestaña en el menú «más».
- **Seleccionar varias** (menú «más» › Seleccionar, «Todo») y eliminarlas tras preguntar. **Deslizar a la izquierda**
  para eliminar una, con **«Deshacer»**. Mantener pulsado ahora empieza la selección (ya no elimina).
- **Reordenar ciudades** arrastrando el asa (también con lector de pantalla: Subir/Bajar) y **ciudad de residencia**
  (la eliges tú; Reloj no lee la ubicación). Arka: «añade Madrid al reloj mundial», «quita Tokio», «pon Madrid
  primero», «¿qué ciudades tengo?» (`clock_city_add`, `clock_city_remove`, `clock_city_move`, `clock_cities`).
  Quitar una ciudad desde Arka (`clock_city_remove`) **pide confirmar en el teléfono**, igual que eliminar una alarma.
- Atrás en Alarma deja Reloj en segundo plano.
- *Sin herramienta MCP, con el motivo:* la barra de pestañas, el deslizar con «Deshacer» y la selección son formas de
  tocar la pantalla; Arka hace lo mismo con `clock_alarm_delete` (varias, con confirmación) y `clock_city_*`. La
  ciudad de residencia tampoco: es una preferencia personal que se elige en Ajustes (Arka ve la hora de cualquier
  ciudad con `clock_world_time`).

**Oraciones (oculto de fábrica)**
- Ajustes › Mostrar Oraciones añade la pestaña: Fajr, salida del sol, Dhuhr, Asr, Maghrib e Isha **calculados en el
  teléfono** con la posición del sol (9 métodos, Asr estándar o hanafí, regla para latitudes altas), fecha de la Hégira
  ajustable ±2 días y una alarma por oración con minutos antes o después. El lugar se escribe a mano (nombre, latitud y
  longitud): sin internet ni ubicación. Arka: «¿a qué hora es Maghrib hoy?» (`clock_prayer_times`). *Sin herramienta
  para los ajustes de Oraciones ni para sus alarmas:* el lugar, el método y qué oraciones suenan son decisiones
  religiosas y personales que se toman en el teléfono; Arka solo lee los horarios.

**La IA no elimina, apaga, salta ni descarta alarmas sin tu confirmación**
- `clock_alarm_delete` (ahora también con varias), apagar con `clock_alarm_enable`, `clock_alarm_skip_next` y
  `clock_alarm_dismiss` **solo piden**: aparece «Confirma en el teléfono» (notificación con Confirmar, que en Android 12
  o posterior exige desbloquear, y diálogo en Reloj). Nada cambia hasta que tocas Confirmar; la petición caduca a los
  10 min. Arka puede ver en qué quedó con `clock_confirmation_status`.
- Encender o editar una alarma no deshace en silencio una posposición ni un «Saltar la próxima» confirmado.
- Quitar una ciudad del reloj mundial (`clock_city_remove`) también pide confirmar.
- Lo que Arka sí puede hacer sin confirmar, con acceso de escritura: crear alarmas, encender una apagada y editar
  hora, días, fecha, etiqueta y posposición (`clock_alarm_update`), lo que cambia cuándo suena (no puede apagarla con
  esa herramienta); añadir y ordenar ciudades; y poner, pausar, **cancelar** o **reemplazar** (`replace: true`) el
  temporizador.

**Permisos y privacidad**
- No se pide ningún permiso nuevo y sigue **sin permiso de internet**. **Alarmas exactas** (`USE_EXACT_ALARM`, y
  `SCHEDULE_EXACT_ALARM` hasta Android 12L): Reloj es una app de reloj y alarmas; las alarmas, el temporizador y las
  oraciones tienen que sonar al minuto exacto aunque el teléfono duerma, que es justo el uso que Android permite.
- Los textos de privacidad dicen ahora lo que hace Reloj (IPC con Arka, qué va al almacenamiento protegido, sin ubicación); las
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

