# Privacidad

Cifra no tiene servidor, no pide permiso de internet y no incluye analytics, publicidad ni rastreadores.

## Datos que guarda la app

| Dato | Dónde | Protección |
| --- | --- | --- |
| Contraseña CIFRA1 | SharedPreferences privados | Cifrada con clave AES de Android Keystore |
| Clave pública RSA | SharedPreferences privados | Cifrada con clave AES de Android Keystore |
| Clave privada RSA | SharedPreferences privados | Cifrada con clave AES de Android Keystore |
| Preferencia de arranque automático | SharedPreferences privados | No sensible |

Los archivos de preferencias se excluyen explícitamente de copias de seguridad en la nube y de la transferencia de dispositivo (`backup_rules.xml` y `data_extraction_rules.xml`).

## Datos que NO se guardan

- Los textos que cifras o descifras.
- Lo que escribes con el teclado Cifra: las teclas se envían directamente al campo de texto de la app activa y no se registran ni se envían a ningún sitio.
- El contenido del portapapeles (la app solo lo lee cuando pulsas un botón o la burbuja).
- Mensajes, contactos, ubicación, fotos ni historial de conversaciones.

## Permisos

- **Mostrar sobre otras apps**: dibujar la burbuja flotante. Puedes revocarlo cuando quieras desde Ajustes de Android.
- **Servicio en primer plano / notificaciones**: mantener la burbuja activa y mostrar el botón de detención.
- **Arranque al iniciar**: solo si tú activas el interruptor.

## Borrado de datos

Desinstalar la app elimina todas sus preferencias y claves. Si tenías una clave privada y no la exportaste, no podrás recuperarla.
