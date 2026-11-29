package com.pqrs.dominio;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifrado autenticado AES-256-GCM (JDK estándar, sin librerías externas).
 * Formato del resultado: [IV 12 bytes][texto cifrado + etiqueta GCM].
 * El "aad" (datos asociados) amarra el cifrado al nombre del archivo: si alguien copia un
 * archivo cifrado a otro nombre, el descifrado falla.
 */
public final class CifradoAesGcm {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec clave;
    private final SecureRandom random = new SecureRandom();

    public CifradoAesGcm(byte[] clave256) {
        if (clave256 == null || clave256.length != 32)
            throw new IllegalArgumentException("La clave debe tener exactamente 32 bytes (AES-256).");
        this.clave = new SecretKeySpec(clave256, "AES");
    }

    /** Genere la clave con: openssl rand -base64 32 */
    public static CifradoAesGcm desdeBase64(String base64) {
        return new CifradoAesGcm(Base64.getDecoder().decode(base64.trim()));
    }

    public byte[] cifrar(byte[] plano, String aad) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] ct = c.doFinal(plano);
            byte[] salida = new byte[IV_BYTES + ct.length];
            System.arraycopy(iv, 0, salida, 0, IV_BYTES);
            System.arraycopy(ct, 0, salida, IV_BYTES, ct.length);
            return salida;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el archivo.", e);
        }
    }

    public byte[] descifrar(byte[] datos, String aad) {
        if (datos == null || datos.length <= IV_BYTES)
            throw new IllegalStateException("Archivo cifrado inválido.");
        try {
            byte[] iv = Arrays.copyOfRange(datos, 0, IV_BYTES);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            return c.doFinal(datos, IV_BYTES, datos.length - IV_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar el archivo (clave incorrecta o contenido alterado).", e);
        }
    }
}
