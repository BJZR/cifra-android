# Contribuir

Gracias por querer mejorar Cifra.

## Antes de empezar

- Abre un issue describiendo el cambio propuesto.
- Para cambios de cifrado, explica el impacto en compatibilidad con tokens ya enviados.

## Desarrollo

```bash
git clone https://github.com/cifra-app/cifra-android.git
cd cifra-android
./gradlew :app:assembleDebug
```

Reglas:

- Kotlin con el estilo oficial (`kotlin.code.style=official`).
- Sin dependencias de red ni analytics.
- Los cambios en `Crypto.kt` deben mantener compatibilidad con `site/` y `tools/`.
- Añade entradas al `CHANGELOG.md` bajo `Unreleased`.

## Pull requests

1. Crea una rama desde `main`.
2. Haz commits pequeños y descriptivos.
3. Ejecuta `./gradlew :app:assembleDebug` antes de enviar.
4. Cuenta cómo probaste el cambio.

## Reportar problemas

Incluye modelo de móvil, versión de Android, versión de Cifra y pasos para reproducir. No pegues mensajes cifrados reales ni claves privadas en un issue público.
