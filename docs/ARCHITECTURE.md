# Arquitectura

## Capas

| Capa | Archivo | Responsabilidad |
| --- | --- | --- |
| Crypto | `Crypto.kt` | Formatos de token, derivación de clave, AES-GCM y RSA-OAEP |
| Almacenamiento | `SecureStore.kt`, `Prefs.kt` | Secretos envueltos con Android Keystore y preferencias |
| Entrada/salida | `Clipboard.kt` | Lectura y escritura del portapapeles |
| Interfaz flotante | `OverlayService.kt` | Servicio en primer plano, burbuja arrastrable, toque inteligente y menú |
| Teclado | `CifraKeyboard.kt` | IME que lee y reemplaza el campo de texto activo mediante `InputConnection` |
| Arranque | `BootReceiver.kt` | Reinicio opcional de la burbuja |
| UI | `MainActivity.kt` | Gestión de contraseña, claves, texto y permisos |

## Flujo de cifrado (CIFRA1)

```
texto UTF-8 ──► sal(16) + iv(12) aleatorios
              ──► PBKDF2-HMAC-SHA256(clave, sal, 150000) → 32 bytes
              ──► AES-256-GCM(iv) → ciphertext + tag(128)
              ──► "CIFRA1:" + base64url(sal || iv || ciphertext)
```

El mismo código existe en `site/app.js` (WebCrypto) y `tools/cifra.py` (cryptography).
Cualquier cambio en los parámetros (iteraciones, tamaños, prefijo) rompe la compatibilidad
entre plataformas y debe acompañarse de un cambio de versión del formato.

## Flujo de cifrado (CIFRA2)

```
clave AES de sesión (32 bytes) ──► RSA-2048 OAEP con clave pública del destinatario
mensaje ──► AES-256-GCM con clave de sesión
token ──► "CIFRA2:" + base64url(len || AES-envuelta || iv || ciphertext)
```

## Burbuja flotante

El servicio usa `WindowManager` con `TYPE_APPLICATION_OVERLAY` (API 26+) o `TYPE_PHONE`
(API 23-25). La burbuja y el menú son vistas independientes; la burbuja se arrastra con
`onTouch` y un toque sin movimiento abre el menú. El servicio se mantiene en primer plano
con una notificación que incluye una acción de detención.

## Arquitecturas

El proyecto no incluye código nativo (NDK). Todo se compila a bytecode Dalvik, de modo
que un único APK es válido para `arm64-v8a`, `armeabi-v7a`, `x86` y `x86_64`. No se
configuran `abiFilters` ni splits porque no aportarían ningún beneficio.
