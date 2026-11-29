package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

class ExcelSimpleTest {
    private static Map<String, String> abrir(byte[] xlsx) throws IOException {
        Map<String, String> m = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry())
                m.put(e.getName(), new String(z.readAllBytes(), StandardCharsets.UTF_8));
        }
        return m;
    }

    @Test
    void generaLasPartesDeUnLibroValido() throws IOException {
        Map<String, String> libro = abrir(ExcelSimple.generar("Reporte", List.of("A", "B"), List.of(List.<Object>of("x", 3))));
        for (String parte : List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml"))
            assertTrue(libro.containsKey(parte), "falta " + parte);
        assertTrue(libro.get("xl/worksheets/sheet1.xml").contains("<v>3</v>"));   // los números van como números
    }

    @Test
    void escapaXmlYNoInterpretaFormulas() throws IOException {
        String hoja = abrir(ExcelSimple.generar("R", List.of("c"), List.of(List.<Object>of("<b>&\"x\"</b>"), List.<Object>of("=CMD()"))))
            .get("xl/worksheets/sheet1.xml");
        assertTrue(hoja.contains("&lt;b&gt;&amp;&quot;x&quot;&lt;/b&gt;"));
        assertFalse(hoja.contains("<b>"));
        assertTrue(hoja.contains("t=\"inlineStr\"") && hoja.contains("=CMD()"));   // texto, no <f>
        assertFalse(hoja.contains("<f>"));
    }

    @Test
    void quitaCaracteresDeControlYSaneaElNombreDeLaHoja() throws IOException {
        Map<String, String> libro = abrir(ExcelSimple.generar("a/b:c?[x]*" + "z".repeat(40), List.of("c"), List.of(List.<Object>of("a\u0000b\u0007c"))));
        assertTrue(libro.get("xl/worksheets/sheet1.xml").contains(">abc<"));
        String nombre = libro.get("xl/workbook.xml").replaceAll("(?s).*<sheet name=\"([^\"]*)\".*", "$1");
        assertTrue(nombre.length() <= 31);
        assertFalse(nombre.matches(".*[/:?\\[\\]*].*"));
    }

    @Test
    void referenciasDeColumna() {
        assertEquals("A1", ExcelSimple.ref(0, 1));
        assertEquals("Z5", ExcelSimple.ref(25, 5));
        assertEquals("AA2", ExcelSimple.ref(26, 2));
        assertEquals("AB1", ExcelSimple.ref(27, 1));
    }
}
