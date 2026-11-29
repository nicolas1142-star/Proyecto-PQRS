package com.pqrs.dominio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Genera un .xlsx REAL (Office Open XML) de una sola hoja usando solo el JDK: sin Apache POI.
 * Texto como "inline strings" (nunca se interpretan como fórmulas: no hay inyección) y números como números.
 * Para libros complejos (varias hojas, gráficos, estilos) conviene migrar a Apache POI.
 */
public final class ExcelSimple {
    private ExcelSimple() {}

    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";

    public static byte[] generar(String nombreHoja, List<String> encabezado, List<List<Object>> filas) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos, StandardCharsets.UTF_8)) {
            entrada(zip, "[Content_Types].xml", XML
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>");
            entrada(zip, "_rels/.rels", XML
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>");
            entrada(zip, "xl/workbook.xml", XML
                + "<workbook xmlns=\"" + NS + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + escapar(nombreSeguro(nombreHoja)) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entrada(zip, "xl/_rels/workbook.xml.rels", XML
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>");
            entrada(zip, "xl/styles.xml", XML
                + "<styleSheet xmlns=\"" + NS + "\">"
                + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
                + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>"
                + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/></cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                + "</styleSheet>");
            entrada(zip, "xl/worksheets/sheet1.xml", hoja(encabezado, filas));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bos.toByteArray();
    }

    private static String hoja(List<String> encabezado, List<List<Object>> filas) {
        int cols = encabezado.size();
        int[] ancho = new int[cols];
        for (int c = 0; c < cols; c++) ancho[c] = encabezado.get(c).length();
        for (List<Object> f : filas)
            for (int c = 0; c < cols && c < f.size(); c++) ancho[c] = Math.max(ancho[c], String.valueOf(f.get(c)).length());

        StringBuilder sb = new StringBuilder(XML);
        sb.append("<worksheet xmlns=\"").append(NS).append("\">");
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>");
        sb.append("<cols>");
        for (int c = 0; c < cols; c++)
            sb.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1).append("\" width=\"")
              .append(Math.min(60, Math.max(12, ancho[c] + 2))).append("\" customWidth=\"1\"/>");
        sb.append("</cols><sheetData>");

        sb.append("<row r=\"1\">");
        for (int c = 0; c < cols; c++) sb.append(texto(ref(c, 1), encabezado.get(c), 1));
        sb.append("</row>");
        int r = 2;
        for (List<Object> fila : filas) {
            sb.append("<row r=\"").append(r).append("\">");
            for (int c = 0; c < cols && c < fila.size(); c++) {
                Object v = fila.get(c);
                if (v instanceof Number n) sb.append("<c r=\"").append(ref(c, r)).append("\"><v>").append(n).append("</v></c>");
                else sb.append(texto(ref(c, r), v == null ? "" : v.toString(), 0));
            }
            sb.append("</row>");
            r++;
        }
        sb.append("</sheetData><autoFilter ref=\"A1:").append(ref(Math.max(0, cols - 1), Math.max(1, r - 1))).append("\"/></worksheet>");
        return sb.toString();
    }

    private static String texto(String ref, String valor, int estilo) {
        return "<c r=\"" + ref + "\" t=\"inlineStr\"" + (estilo > 0 ? " s=\"" + estilo + "\"" : "")
            + "><is><t xml:space=\"preserve\">" + escapar(valor) + "</t></is></c>";
    }

    /** 0 → A, 25 → Z, 26 → AA ... */
    static String ref(int columna, int fila) {
        StringBuilder col = new StringBuilder();
        for (int c = columna; c >= 0; c = c / 26 - 1) col.insert(0, (char) ('A' + c % 26));
        return col.toString() + fila;
    }

    private static String nombreSeguro(String n) {
        String s = (n == null ? "Reporte" : n).replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (s.isEmpty()) s = "Reporte";
        return s.length() > 31 ? s.substring(0, 31) : s;
    }

    /** Escapa XML y elimina caracteres de control que hacen inválido el documento. */
    static String escapar(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                default -> { if (ch >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch); }
            }
        }
        return sb.toString();
    }

    private static void entrada(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
