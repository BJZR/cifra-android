# Política de seguridad

## Alcance

Cifra protege texto contralectura casual y ofusca el contenido en conversaciones. **No** es un reemplazo de Signal, WhatsApp con cifrado de extremo a extremo ni una solución para secretos de alta sensibilidad.

## Limitaciones conocidas

- La contraseña de `CIFRA1` debe compartirse por otro canal. Si alguien la conoce, puede leer todos los mensajes con esa contraseña.
- No hay forward secrecy: un token interceptado se puede descifrar en el futuro si se obtiene la contraseña o la clave privada.
- `CIFRA2` no verifica la identidad del remitente: cualquier persona con tu clave pública puede enviarte un mensaje.
- La clave privada se guarda en almacenamiento privado de la app, cifrada con una clave Android Keystore local. Un dispositivo comprometido con root puede intentar extraerla.
- El token cifrado no oculta metadatos (longitud, hora de envío, app utilizada).
- No se ha realizado una auditoría criptográfica independiente.

## Reportar una vulnerabilidad

No abras un issue público. Escribe a `security@cifra.invalid` (o usa el canal privado del repo) con:

- Descripción del problema y su impacto.
- Versión afectada.
- Pasos para reproducirlo o prueba de concepto mínima.

Responderemos en un plazo razonable y coordinaremos la divulgación.

## Recomendaciones

- Usa contraseñas largas y únicas para `CIFRA1`.
- Nunca compartas tu clave privada `CIFRA2`.
- Borra la burbuja flotante cuando no la uses.
- Para información crítica, usa una app de mensajería con cifrado de extremo a extremo y verificación de contacto.
