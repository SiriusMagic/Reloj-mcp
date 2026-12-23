# Reloj (reloj y alarmas MCP)

Reloj, alarmas, reloj mundial, temporizador y cronómetro para Android, en negro con acento naranja. Parte de la familia
de Stone, Luma, Calculadora, Notas, Filem y Nivel: tu IA (Claude, ChatGPT…) puede **leer y crear tus alarmas** por MCP.

## Estado (1.0.1)

> **No probado en un teléfono real**: pasa las pruebas automáticas y lint, pero nadie lo ha usado aún en un teléfono.
>
> **Si tienes 0.8.1 o anterior:** esta versión va firmada con otra clave, así que hay que **desinstalar Reloj una vez** e
> instalar esta. Al desinstalar **se pierden las alarmas y los ajustes**: anótalos antes.

- **Navegación:** barra de 4 pestañas abajo (Alarma, Reloj mundial, Temporizador, Cronómetro; Oraciones si la
  enciendes), botón central con botones a los lados según la pestaña y menú «más» arriba.
- **Alarma:** lista con interruptor y «lun a vie. La alarma sonará en 1 día»; tocar edita; deslizar a la izquierda
  elimina con «Deshacer»; «Seleccionar» varias para eliminarlas tras preguntar. Editor con ruedas (12 o 24 h), Repetir,
  fecha específica, Desactivar una vez suene, Sonido (propios con **Añadir nuevo** o del teléfono), Etiqueta, Posponer y
  Vibrar (7 patrones).
- **Sonar:** a la hora exacta aunque el teléfono duerma, también **antes de desbloquear tras reiniciar** (solo las
  alarmas y los ajustes que usan para sonar están en el almacenamiento de arranque directo; lo demás espera al
  desbloqueo, y una alarma con sonido propio suena con el tono predeterminado hasta el primer desbloqueo); volumen que
  sube poco a poco (muy bajo durante una llamada); Posponer, Detener o deslizar hacia arriba; botones de volumen y
  encendido configurables. **Avisos:** próxima alarma con «Saltar la próxima», pospuesta con «Descartar» y perdida; esos
  botones abren Reloj y preguntan, y la notificación de la alarma que suena abre su pantalla.
- **Reloj mundial:** analógico ↔ digital al tocarlo, ciudades con diferencia horaria, reordenar arrastrando, ciudad de
  residencia elegida a mano.
- **Temporizador:** ruedas h/m/s, guardados con nombre e icono, notificación con pausa y +1 min, pantalla de tiempo
  agotado con +1 min, Repetir y deslizar.
- **Cronómetro:** centésimas, hasta 99 vueltas (rápida y lenta marcadas), notificación y «Copiar vueltas».
- **Escritorio:** widgets (reloj, dos zonas, 3 ciudades, próxima alarma, temporizador y cronómetro), salvapantallas
  con modo nocturno y atajos del icono (Nueva alarma, Cronómetro, Nuevo temporizador; solo abren la pantalla).
- **Oraciones** (oculto de fábrica): horarios calculados en el teléfono para el lugar que escribes, con alarmas.
- **Ajustes:** festivos (Ecuador), volumen de alarma, subida gradual, Silenciar tras, aviso previo, posponer de las
  nuevas, botones, inicio de semana, ciudad de residencia, temporizador (vibrar, pantalla de bloqueo), cronómetro,
  salvapantallas, Oraciones, **Conexión IPC con Gateway Hub** y los ajustes de la familia (temas, idioma, opiniones,
  Sobre Reloj).
- **Herramientas para Arka (IPC firmado, módulo `clock_`):** lectura `clock_alarms`, `clock_next_alarm`,
  `clock_world_time`, `clock_timer_status`, `clock_stopwatch_laps`, `clock_cities`, `clock_prayer_times`,
  `clock_confirmation_status`; con escritura `clock_alarm_create`, `clock_alarm_update`, `clock_alarm_enable`,
  `clock_alarm_delete`, `clock_alarm_skip_next`, `clock_alarm_dismiss`, `clock_timer_start`, `clock_timer_pause`,
  `clock_timer_cancel`, `clock_city_add`, `clock_city_remove`, `clock_city_move`. **Eliminar, apagar, saltar y
  descartar alarmas, cambiar la hora, los días o la fecha de una encendida, y quitar ciudades, solo piden**: nada cambia
  hasta que confirmas dentro de Reloj. Sin confirmar, Arka puede crear alarmas, encender una apagada (o cambiarla) y editar
  etiqueta y posposición, sin deshacer una posposición en curso ni un salto confirmado; añadir y ordenar ciudades; y poner, pausar,
  **cancelar** o **reemplazar** (`replace: true`) el temporizador, también sin preguntar. No hay herramienta para posponer: solo tiene sentido con la
  alarma sonando, delante de la persona.
- **Órdenes de Android:** poner alarma (sin «sin mostrar» abre el editor rellenado; con él crea la nueva y deja
  igual una que ya exista), poner temporizador (nunca reemplaza uno en marcha), ver alarmas y temporizadores; descartar
  y posponer abren Reloj (nunca en silencio). Solo valen por la puerta con el permiso de alarmas de Android.
- **Resumen para Inicio:** próxima alarma, temporizador y cronómetro.
- Sin anuncios, estadísticas, cuentas ni permiso de internet. Licencia Apache 2.0 ([`LICENSE`](LICENSE)).

APK: [`android/Reloj-1.0.1.apk`](android/Reloj-1.0.1.apk) (`com.zirakusa.reloj`, versión 1.0.1, código 12; firmado con
la clave de depuración del entorno, distinta de la de 0.8.1).
Para «Añadir nuevo» con Filem hace falta Filem 0.3.0 o posterior.

## Compilar y probar

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Siguiente

Ver [`ROADMAP.md`](ROADMAP.md).
