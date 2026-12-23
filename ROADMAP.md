# Hoja de ruta

## Pendiente (se puede hacer en una app normal)
- **Probar en un teléfono real** lo de 1.0.1: las peticiones de Arka, los botones de los avisos que ahora preguntan y el permiso de
  1, 7 o 30 días. Y lo de 1.0.0 (sobre todo arranque directo, botón de encendido y llamadas).
- Varios temporizadores a la vez.
- Exportar e importar alarmas y ajustes a un archivo (en vez de la copia en la nube del sistema).
- Lista de feriados editable (feriados trasladados por decreto, otros países); hoy solo Ecuador, calculado en el teléfono.
- Leer en voz alta la hora y la etiqueta al sonar, con la voz del teléfono.
- Más sonidos de interfaz (ruedas, borrar); hoy solo los del temporizador y el cronómetro.
- Widgets de Oraciones; activar o no la pantalla de bloqueo por cada temporizador guardado (hoy es un ajuste general).
- Alarma con reto para apagarla y despertador suave con luz de pantalla.
- Anotar las funciones de 1.0.0 en `laucher-mcp/MCP-MAPA.md` (ese repositorio no estaba disponible al hacer 1.0.0).

## Fuera de alcance (y por qué)
- **Vibración al ritmo de la música:** necesita háptica del fabricante; sin alternativa honesta.
- **Encender el teléfono apagado para sonar:** necesita el reloj de hardware y permisos del sistema (`SHUTDOWN` y
  similares); una app normal no puede. Reloj avisa de las alarmas perdidas al encender.
- **Temporizador flotante sobre otras apps:** pide `SYSTEM_ALERT_WINDOW`; en su lugar, la notificación del temporizador.
- **Tarjeta «en vivo» tipo isla:** es del sistema; en su lugar, las notificaciones en curso.
- **Widgets de pantalla externa y pantallas de plegable:** necesitan APIs del fabricante; en su lugar, widgets normales.
- **Brújula de oración:** necesita ubicación y sensores con calibración; Oraciones usa un lugar escrito a mano.
- **Ciudad de residencia o de oraciones automática:** necesita ubicación o red; se eligen a mano.
- **Lectura por un asistente externo, tiempo meteorológico, copia en la nube del sistema, búsqueda de ciudades por red,
  descarga de feriados:** necesitan internet o servicios de terceros; Reloj no tiene permiso de internet.
- **Anuncios, analítica, cuentas:** nunca.
- **Permisos privilegiados** (`WRITE_SECURE_SETTINGS`, `SHUTDOWN`, `SYSTEM_ALERT_WINDOW`, `INTERNAL_SYSTEM_WINDOW`,
  `DISABLE_KEYGUARD`, `READ_PHONE_STATE`): no se piden; las funciones que los necesitarían quedan aquí.
