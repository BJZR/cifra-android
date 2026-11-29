# Cifra

> Ocultador y visualizador de mensajes para Android con botón flotante, cifrado portable y visualizador web.

Cifra convierte un texto en un token cifrado (`CIFRA1:…` o `CIFRA2:…`) que puedes pegar en WhatsApp, Telegram, SMS o cualquier app. La otra persona copia el token, abre Cifra (o la página web) y lo descifra. El texto cifrado no revela el contenido original.

## ⚠️ Limitación importante (léela primero)

Android **no permite** que una app normal lea o modifique el cuadro de texto de otra app (WhatsApp, Telegram…). Cualquier proyecto que prometa «cifrar automáticamente justo antes de enviar» está mintiendo o usa un servicio de accesibilidad frágil y prohibido por Google Play.

El diseño de Cifra es el único estable y seguro:

1. Copias el texto en la app que quieras.
2. Tocas el botón flotante de Cifra → **Cifrar portapapeles**.
3. Pegas el token en WhatsApp y envías.
4. La otra persona copia el token y pulsa **Descifrar** (en la app o en la web).

Es una operación de un toque, no intercepta nada y no molesta mientras escribes.

## Modos de cifrado

### CIFRA1 — contraseña compartida (por defecto)

- AES-256-GCM (autenticado).
- PBKDF2-HMAC-SHA256 con 150 000 iteraciones y sal aleatoria de 16 bytes.
- IV aleatorio de 12 bytes, etiqueta GCM de 128 bits.
- Formato: `CIFRA1:<base64url(sal || IV || ciphertext)>`.

Ambas personas deben acordar la misma contraseña. Guárdala en Cifra (se cifra con Android Keystore en el dispositivo).

### CIFRA2 — claves pública/privada (opcional)

- RSA-2048 con OAEP (SHA-1 / MGF1-SHA1) para envolver una clave AES-256 de un solo uso.
- AES-256-GCM para el mensaje.
- Formato: `CIFRA2:<base64url(len || AES-envuelta || IV || ciphertext)>`.
- Quien envía solo necesita la **clave pública** del destinatario; quien lee necesita su **clave privada**.

La clave privada se guarda cifrada con Android Keystore en almacenamiento privado de la app. Haz copia de seguridad de ella: si la pierdes, no puedes leer tus mensajes antiguos.

## Permisos

| Permiso | Para qué | Cuándo |
| --- | --- | --- |
| `SYSTEM_ALERT_WINDOW` | Dibujar el botón flotante | Lo concedes en Ajustes → Mostrar sobre otras apps |
| `FOREGROUND_SERVICE` (+ `SPECIAL_USE`) | Mantener vivo el botón | Servicio en primer plano con notificación |
| `POST_NOTIFICATIONS` | Notificación del servicio | Android 13+ |
| `RECEIVE_BOOT_COMPLETED` | Iniciar el botón al encender | Solo si activas el interruptor |

Cifra **no pide** acceso a internet, contactos, archivos ni accesibilidad.

## Instalación

1. Descarga el APK de *Releases* (o compílalo tú).
2. Instálalo (en Android 8+ hay que permitir «instalar apps desconocidas»).
3. Abre Cifra → guarda una contraseña.
4. Pulsa **Permiso de superposición** y activa Cifra.
5. Pulsa **Iniciar burbuja**.

> El APK es **universal**: el código Kotlin se compila a bytecode Dalvik, independiente de la CPU. Funciona en `arm64-v8a`, `armeabi-v7a`, `x86` y `x86_64` con el mismo archivo. No hay librerías nativas, así que no hacen falta APKs por arquitectura.

## Compilación

Necesitas JDK 17 y Android SDK (API 35). El wrapper de Gradle está incluido.

```bash
./gradlew :app:assembleRelease
# El APK queda en app/build/outputs/apk/release/app-release-unsigned.apk
```

Para firmarlo, define estas variables de entorno antes de compilar:

```bash
export CIFRA_KEYSTORE=/ruta/cifra-release.jks
export CIFRA_STORE_PASSWORD=...
export CIFRA_KEY_ALIAS=cifra
export CIFRA_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

También puedes abrir la carpeta con Android Studio (Ladybug o superior) y usar *Build → Generate Signed Bundle / APK*.

### Integración continua

`.github/workflows/build.yml` compila el APK en GitHub Actions en cada push y lo adjunta a los tags `v*`. Si no configuras secretos, genera una clave temporal sólo para ese build; para publicar actualizaciones, configura los secretos `CIFRA_KEYSTORE_BASE64`, `CIFRA_STORE_PASSWORD`, `CIFRA_KEY_ALIAS` y `CIFRA_KEY_PASSWORD`.

## Visualizador web y CLI

- `site/index.html`: cifrado/descifrado CIFRA1 en el navegador con WebCrypto, compatible byte a byte con la app.
- `tools/cifra.py`: CLI Python con el mismo formato.

```bash
pip install cryptography
python tools/cifra.py encrypt --password 'mi-clave' 'Hola mundo'
python tools/cifra.py decrypt --password 'mi-clave' 'CIFRA1:...'
```

El visualizador web necesita `https` o `localhost` (WebCrypto exige contexto seguro). Para probarlo:

```bash
cd site && python3 -m http.server 8000
# abre http://localhost:8000
```

## Estructura

```
app/src/main/java/com/cifra/app/
├── Crypto.kt          # formatos CIFRA1/CIFRA2, PBKDF2, AES-GCM, RSA-OAEP
├── SecureStore.kt     # secretos locales cifrados con Android Keystore
├── Clipboard.kt       # lectura/escritura del portapapeles
├── OverlayService.kt  # burbuja flotante + menú + notificación
├── BootReceiver.kt    # arranque opcional
├── MainActivity.kt    # interfaz
├── Prefs.kt           # preferencias
site/                  # visualizador web
tools/                 # CLI Python
assets/icon.svg        # icono fuente
```

## Seguridad

Cifra está pensada para ocultar mensajes de miradas casuales, **no para sustituir a Signal**. No hay forward secrecy, no hay verificación de identidad automática y la contraseña se comparte por un canal aparte. Revisa `SECURITY.md` antes de usarla en algo sensible.

## Licencia

MIT — ver [LICENSE](LICENSE).
