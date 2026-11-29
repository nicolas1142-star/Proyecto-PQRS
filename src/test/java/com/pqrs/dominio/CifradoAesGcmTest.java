package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CifradoAesGcmTest {
    private static CifradoAesGcm nuevo(int semilla) {
        byte[] k = new byte[32];
        Arrays.fill(k, (byte) semilla);
        return new CifradoAesGcm(k);
    }

    @Test
    void cifraYDescifra() {
        byte[] plano = "contenido sensible".getBytes(StandardCharsets.UTF_8);
        CifradoAesGcm c = nuevo(7);
        byte[] cifrado = c.cifrar(plano, "archivo-1.enc");
        assertFalse(Arrays.equals(plano, cifrado));
        assertArrayEquals(plano, c.descifrar(cifrado, "archivo-1.enc"));
    }

    @Test
    void elTextoCifradoNoContieneElOriginal() {
        byte[] plano = "%PDF-1.7 datos personales".getBytes(StandardCharsets.UTF_8);
        String cifradoComoTexto = new String(nuevo(7).cifrar(plano, "a"), StandardCharsets.ISO_8859_1);
        assertFalse(cifradoComoTexto.contains("datos personales"));
    }

    @Test
    void cadaCifradoUsaUnIvDistinto() {
        byte[] plano = "igual".getBytes(StandardCharsets.UTF_8);
        CifradoAesGcm c = nuevo(7);
        assertFalse(Arrays.equals(c.cifrar(plano, "a"), c.cifrar(plano, "a")));
    }

    @Test
    void detectaContenidoAlterado() {
        CifradoAesGcm c = nuevo(7);
        byte[] cifrado = c.cifrar("hola".getBytes(StandardCharsets.UTF_8), "a");
        cifrado[cifrado.length - 1] ^= 0x01;
        assertThrows(IllegalStateException.class, () -> c.descifrar(cifrado, "a"));
    }

    @Test
    void fallaConOtraClaveOOtroNombreDeArchivo() {
        byte[] cifrado = nuevo(7).cifrar("hola".getBytes(StandardCharsets.UTF_8), "a");
        assertThrows(IllegalStateException.class, () -> nuevo(8).descifrar(cifrado, "a"));
        assertThrows(IllegalStateException.class, () -> nuevo(7).descifrar(cifrado, "otro-nombre"));
    }

    @Test
    void exigeClaveDe32Bytes() {
        assertThrows(IllegalArgumentException.class, () -> new CifradoAesGcm(new byte[16]));
        String b64 = Base64.getEncoder().encodeToString(new byte[32]);
        assertNotNull(CifradoAesGcm.desdeBase64(b64));
    }
}
