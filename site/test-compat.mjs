/* Prueba de compatibilidad del visor web con una implementación independiente.
   Ejecutar con: node site/test-compat.mjs                                   */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { createCipheriv, createDecipheriv, pbkdf2Sync, randomBytes } from 'node:crypto';

function makeElement() {
  return {
    value: '',
    textContent: '',
    disabled: false,
    classList: { toggle() {} },
    addEventListener(event, handler) { this[`on_${event}`] = handler; },
    select() {},
  };
}

const ids = ['password', 'payload', 'result', 'status', 'encrypt', 'decrypt', 'copy'];
const elements = Object.fromEntries(ids.map((id) => [id, makeElement()]));
globalThis.window = globalThis;
globalThis.document = { getElementById: (id) => elements[id] };
Object.defineProperty(globalThis, 'navigator', {
  value: { clipboard: { writeText: async () => {} } },
  configurable: true,
});

const here = dirname(fileURLToPath(import.meta.url));
eval(readFileSync(join(here, 'app.js'), 'utf8'));

const password = 'clave-secreta';
const plain = 'Hola mundo 👋 / ñandú';

function derive(salt) {
  return pbkdf2Sync(password, salt, 150000, 32, 'sha256');
}

function decryptIndependently(token) {
  assert.ok(token.startsWith('CIFRA1:'));
  const payload = Buffer.from(token.slice(7), 'base64url');
  const salt = payload.subarray(0, 16);
  const iv = payload.subarray(16, 28);
  const cipherText = payload.subarray(28);
  const decipher = createDecipheriv('aes-256-gcm', derive(salt), iv);
  decipher.setAuthTag(cipherText.subarray(cipherText.length - 16));
  return Buffer.concat([
    decipher.update(cipherText.subarray(0, cipherText.length - 16)),
    decipher.final(),
  ]).toString('utf8');
}

function encryptIndependently(text) {
  const salt = randomBytes(16);
  const iv = randomBytes(12);
  const cipher = createCipheriv('aes-256-gcm', derive(salt), iv);
  const body = Buffer.concat([cipher.update(Buffer.from(text, 'utf8')), cipher.final()]);
  const payload = Buffer.concat([salt, iv, body, cipher.getAuthTag()]);
  return 'CIFRA1:' + payload.toString('base64url');
}

elements.password.value = password;
elements.payload.value = plain;
await elements.encrypt.on_click();
const tokenFromSite = elements.result.value;
assert.equal(decryptIndependently(tokenFromSite), plain);

elements.payload.value = tokenFromSite;
await elements.decrypt.on_click();
assert.equal(elements.result.value, plain);

elements.payload.value = encryptIndependently(plain);
await elements.decrypt.on_click();
assert.equal(elements.result.value, plain);

console.log('OK: visor web y formato CIFRA1 son compatibles en ambos sentidos.');
