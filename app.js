/* CIFRA1 implementation using WebCrypto. Compatible with Crypto.kt in the Android app. */
(() => {
  'use strict';

  const PREFIX = 'CIFRA1:';
  const ITERATIONS = 150000;
  const SALT_LENGTH = 16;
  const IV_LENGTH = 12;

  const byId = (id) => document.getElementById(id);
  const passwordInput = byId('password');
  const payloadInput = byId('payload');
  const resultInput = byId('result');
  const statusText = byId('status');

  function setStatus(message, isError = false) {
    statusText.textContent = message;
    statusText.classList.toggle('error', isError);
  }

  function toBase64Url(bytes) {
    let binary = '';
    for (const byte of bytes) binary += String.fromCharCode(byte);
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }

  function fromBase64Url(text) {
    let normalized = text.replace(/-/g, '+').replace(/_/g, '/');
    while (normalized.length % 4) normalized += '=';
    const binary = atob(normalized);
    const bytes = new Uint8Array(binary.length);
    for (let index = 0; index < binary.length; index += 1) {
      bytes[index] = binary.charCodeAt(index);
    }
    return bytes;
  }

  async function deriveKey(password, salt) {
    const material = await crypto.subtle.importKey(
      'raw',
      new TextEncoder().encode(password),
      'PBKDF2',
      false,
      ['deriveKey']
    );
    return crypto.subtle.deriveKey(
      { name: 'PBKDF2', salt, iterations: ITERATIONS, hash: 'SHA-256' },
      material,
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt']
    );
  }

  async function encryptText(password, plainText) {
    const salt = crypto.getRandomValues(new Uint8Array(SALT_LENGTH));
    const iv = crypto.getRandomValues(new Uint8Array(IV_LENGTH));
    const key = await deriveKey(password, salt);
    const cipherText = new Uint8Array(
      await crypto.subtle.encrypt(
        { name: 'AES-GCM', iv, tagLength: 128 },
        key,
        new TextEncoder().encode(plainText)
      )
    );
    const payload = new Uint8Array(salt.length + iv.length + cipherText.length);
    payload.set(salt, 0);
    payload.set(iv, SALT_LENGTH);
    payload.set(cipherText, SALT_LENGTH + IV_LENGTH);
    return PREFIX + toBase64Url(payload);
  }

  async function decryptText(password, token) {
    const clean = token.trim();
    if (!clean.toUpperCase().startsWith(PREFIX)) {
      throw new Error('El texto no empieza con CIFRA1:');
    }
    const payload = fromBase64Url(clean.slice(PREFIX.length));
    if (payload.length < SALT_LENGTH + IV_LENGTH + 16) {
      throw new Error('El token está incompleto.');
    }
    const salt = payload.slice(0, SALT_LENGTH);
    const iv = payload.slice(SALT_LENGTH, SALT_LENGTH + IV_LENGTH);
    const cipherText = payload.slice(SALT_LENGTH + IV_LENGTH);
    const key = await deriveKey(password, salt);
    const plain = await crypto.subtle.decrypt(
      { name: 'AES-GCM', iv, tagLength: 128 },
      key,
      cipherText
    );
    return new TextDecoder().decode(plain);
  }

  function requirePassword() {
    const password = passwordInput.value;
    if (password.length < 4) {
      setStatus('Escribe una contraseña de al menos 4 caracteres.', true);
      return null;
    }
    return password;
  }

  async function run(action) {
    const password = requirePassword();
    if (!password) return;
    if (!window.crypto || !crypto.subtle) {
      setStatus('WebCrypto requiere https o localhost.', true);
      return;
    }
    byId('encrypt').disabled = true;
    byId('decrypt').disabled = true;
    setStatus('Trabajando…');
    try {
      const input = payloadInput.value;
      if (!input.trim()) throw new Error('Escribe un texto o pega un token.');
      resultInput.value = await action(password, input);
      setStatus('Listo. Resultado copiable.');
    } catch (error) {
      resultInput.value = '';
      setStatus(error.message || 'No se pudo completar la operación.', true);
    } finally {
      byId('encrypt').disabled = false;
      byId('decrypt').disabled = false;
    }
  }

  byId('encrypt').addEventListener('click', () => run(encryptText));
  byId('decrypt').addEventListener('click', () => run(decryptText));
  byId('copy').addEventListener('click', async () => {
    if (!resultInput.value) {
      setStatus('No hay resultado para copiar.', true);
      return;
    }
    try {
      await navigator.clipboard.writeText(resultInput.value);
      setStatus('Copiado al portapapeles.');
    } catch (_) {
      resultInput.select();
      document.execCommand('copy');
      setStatus('Copiado al portapapeles.');
    }
  });
})();
