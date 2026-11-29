# Changelog

Todos los cambios relevantes se documentan aquí. El formato sigue
[Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[Semantic Versioning](https://semver.org/lang/es/).

## [1.0.0] - 2026-11-29

### Añadido

- Modo `CIFRA1`: AES-256-GCM con PBKDF2-HMAC-SHA256 (150 000 iteraciones) y contraseña compartida.
- Modo `CIFRA2`: cifrado híbrido RSA-2048 OAEP + AES-256-GCM con claves pública/privada.
- Servicio en primer plano con burbuja flotante arrastrable y menú de cifrado/descifrado del portapapeles.
- Almacenamiento de secretos protegido con Android Keystore.
- Arranque opcional de la burbuja al encender el dispositivo.
- Visualizador web con WebCrypto y CLI Python compatibles con el formato de la app.
- Workflow de GitHub Actions que compila y publica el APK universal.
- Documentación, licencia MIT, política de privacidad e icono SVG.

### Notas

- Android no permite interceptar el campo de texto de otras apps; Cifra opera sobre el portapapeles.
- El APK es universal (sin librerías nativas) y compatible con ARM64, ARMv7, x86 y x86_64.

[1.0.0]: https://github.com/cifra-app/cifra-android/releases/tag/v1.0.0
