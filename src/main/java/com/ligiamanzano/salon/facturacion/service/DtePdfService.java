package com.ligiamanzano.salon.facturacion.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class DtePdfService {

    public static final Map<String, String> NOMBRE_DTE = Map.of("01", "Factura", "03", "Crédito fiscal", "05", "Nota de crédito");
    private static final Map<String, String> TIPO_DOCUMENTO = Map.of("13", "DUI", "36", "NIT", "03", "Pasaporte", "02", "Carnet de residente",
            "37", "Otro");
    private static final Map<Integer, String> CONDICION = Map.of(1, "Contado", 2, "A crédito", 3, "Otro");
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Color GRIS = new Color(90, 90, 90);
    private static final Color FONDO = new Color(235, 235, 235);
    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
    private static final Font SUBTITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 8);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
    private static final Font ROTULO = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, GRIS);
    private static final Font MONO = FontFactory.getFont(FontFactory.COURIER, 8);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 6.5f);
    private static final Font PEQUENA_NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.5f);

    public static String urlConsulta(String ambiente, String codigoGeneracion, String fecEmi) {
        return "https://admin.factura.gob.sv/consultaPublica?ambiente=" + ambiente + "&codGen=" + codigoGeneracion + "&fechaEmi=" + fecEmi;
    }

    public byte[] generar(DteDetalleDTO d, Map<Short, String> unidades) {
        Map<String, Object> j = d.json();
        Map<String, Object> id = mapa(j.get("identificacion"));
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.LETTER, 36, 36, 32, 32);
        PdfWriter writer = PdfWriter.getInstance(doc, salida);
        doc.addTitle(texto(id.get("numeroControl")));
        doc.open();
        if ("00".equals(texto(id.get("ambiente")))) {
            PdfPTable aviso = new PdfPTable(1);
            aviso.setWidthPercentage(100);
            PdfPCell c = celda(new Phrase("Documento de prueba: carece de valor legal", NEGRITA), Element.ALIGN_CENTER);
            c.setBorder(Rectangle.BOX);
            c.setPadding(3);
            aviso.addCell(c);
            aviso.setSpacingAfter(6);
            doc.add(aviso);
        }
        doc.add(encabezado(d, id, writer.getDirectContent()));
        doc.add(seccion("Emisor", emisor(mapa(j.get("emisor")), d.ubicacion() == null ? null : d.ubicacion().emisor())));
        doc.add(seccion("Receptor", receptor(mapa(j.get("receptor")), d.ubicacion() == null ? null : d.ubicacion().receptor())));
        doc.add(seccion("Venta por cuenta de terceros", sola("-")));
        doc.add(seccion("Documentos relacionados", relacionados(j.get("documentoRelacionado"))));
        doc.add(seccion("Otros documentos asociados", sola("-")));
        doc.add(cuerpo(lista(j.get("cuerpoDocumento")), unidades));
        doc.add(resumen(mapa(j.get("resumen")), texto(id.get("tipoDte"))));
        doc.close();
        return salida.toByteArray();
    }

    private PdfPTable encabezado(DteDetalleDTO d, Map<String, Object> id, PdfContentByte cb) {
        boolean contingencia = "CONTINGENCIA".equals(d.estado()) || numero(id.get("tipoOperacion")) == 2;
        String sello = contingencia && d.selloRecibido() == null
                ? "Pendiente: se asigna cuando Hacienda reciba el documento"
                : (d.selloRecibido() == null ? "—" : d.selloRecibido());
        PdfPTable t = new PdfPTable(new float[]{4.2f, 1});
        t.setWidthPercentage(100);
        PdfPCell izquierda = new PdfPCell();
        izquierda.setBorder(Rectangle.NO_BORDER);
        izquierda.addElement(new Paragraph("DOCUMENTO TRIBUTARIO ELECTRÓNICO", TITULO));
        izquierda.addElement(new Paragraph(NOMBRE_DTE.getOrDefault(texto(id.get("tipoDte")), "").toUpperCase(), SUBTITULO));
        izquierda.addElement(linea("Código de generación", texto(id.get("codigoGeneracion")), MONO));
        izquierda.addElement(linea("Número de control", texto(id.get("numeroControl")), MONO));
        izquierda.addElement(linea("Sello de recepción", sello, MONO));
        PdfPTable datos = new PdfPTable(2);
        datos.setWidthPercentage(100);
        datos.addCell(celda(linea("Modelo de facturación", numero(id.get("tipoModelo")) == 2 ? "Diferido" : "Previo", NEGRITA)));
        datos.addCell(celda(linea("Tipo de transmisión", contingencia ? "Contingencia" : "Normal", NEGRITA)));
        datos.addCell(celda(linea("Fecha y hora de generación", fecha(texto(id.get("fecEmi"))) + " " + texto(id.get("horEmi")), NEGRITA)));
        datos.addCell(celda(linea("Versión", texto(id.get("version")), NEGRITA)));
        izquierda.addElement(datos);
        t.addCell(izquierda);
        PdfPCell qr = new PdfPCell(qr(cb, urlConsulta(texto(id.get("ambiente")), texto(id.get("codigoGeneracion")), texto(id.get("fecEmi")))));
        qr.setBorder(Rectangle.NO_BORDER);
        qr.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(qr);
        t.setSpacingAfter(4);
        return t;
    }

    private static Image qr(PdfContentByte cb, String url) {
        try {
            BitMatrix m = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
            int n = m.getWidth();
            PdfTemplate plantilla = cb.createTemplate(n, n);
            plantilla.setColorFill(Color.BLACK);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (m.get(x, y)) plantilla.rectangle(x, n - 1 - y, 1, 1);
                }
            }
            plantilla.fill();
            Image img = Image.getInstance(plantilla);
            img.scaleAbsolute(88, 88);
            return img;
        } catch (WriterException e) {
            throw new IllegalStateException("No se pudo generar el código QR", e);
        }
    }

    private PdfPTable emisor(Map<String, Object> e, String ubicacion) {
        PdfPTable t = pares();
        par(t, "Nombre", e.get("nombre"));
        par(t, "Nombre comercial", e.get("nombreComercial"));
        par(t, "NIT", nitConGuiones(texto(e.get("nit"))));
        par(t, "NRC", nrcConGuion(texto(e.get("nrc"))));
        par(t, "Actividad económica", e.get("descActividad"));
        par(t, "Dirección", direccion(e.get("direccion"), ubicacion));
        par(t, "Teléfono", e.get("telefono"));
        par(t, "Correo", e.get("correo"));
        t.completeRow();
        return t;
    }

    private PdfPTable receptor(Map<String, Object> r, String ubicacion) {
        PdfPTable t = pares();
        par(t, "Nombre", r.get("nombre"));
        String nit = r.get("nit") != null ? texto(r.get("nit")) : "36".equals(r.get("tipoDocumento")) ? texto(r.get("numDocumento")) : null;
        if (nit != null && !nit.isEmpty()) {
            par(t, nit.replaceAll("\\D", "").length() == 9 ? "DUI" : "NIT", nitConGuiones(nit));
        } else if (r.get("numDocumento") != null) {
            String tipo = texto(r.get("tipoDocumento"));
            par(t, TIPO_DOCUMENTO.getOrDefault(tipo, "Documento"), "13".equals(tipo) ? nitConGuiones(texto(r.get("numDocumento"))) : r.get("numDocumento"));
        } else {
            par(t, "Documento", null);
        }
        par(t, "NRC", nrcConGuion(texto(r.get("nrc"))));
        par(t, "Actividad económica", r.get("descActividad"));
        par(t, "Dirección", direccion(r.get("direccion"), ubicacion));
        par(t, "Teléfono", r.get("telefono"));
        par(t, "Correo", r.get("correo"));
        t.completeRow();
        return t;
    }

    private PdfPTable relacionados(Object valor) {
        List<Object> rel = lista(valor);
        if (rel.isEmpty()) return sola("-");
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        for (Object o : rel) {
            Map<String, Object> r = mapa(o);
            Phrase p = new Phrase();
            p.add(new Chunk("Tipo: ", ROTULO));
            p.add(new Chunk(NOMBRE_DTE.getOrDefault(texto(r.get("tipoDocumento")), texto(r.get("tipoDocumento"))), NEGRITA));
            p.add(new Chunk("  ·  N.º: ", ROTULO));
            p.add(new Chunk(texto(r.get("numeroDocumento")), MONO));
            p.add(new Chunk("  ·  Fecha: ", ROTULO));
            p.add(new Chunk(fecha(texto(r.get("fechaEmision"))), NEGRITA));
            t.addCell(celda(p));
        }
        return t;
    }

    private PdfPTable cuerpo(List<Object> items, Map<Short, String> unidades) {
        String[] cab = {"N.º", "Cant.", "Unidad", "Código", "Descripción", "Precio unitario", "Desc. por ítem", "Otros montos no afectos",
                "Ventas no sujetas", "Ventas exentas", "Ventas gravadas"};
        PdfPTable t = new PdfPTable(new float[]{0.5f, 0.7f, 1, 1, 3.2f, 1, 1, 1.1f, 1, 1, 1});
        t.setWidthPercentage(100);
        t.setSpacingBefore(8);
        t.setHeaderRows(1);
        for (String c : cab) {
            PdfPCell celda = new PdfPCell(new Phrase(c, PEQUENA_NEGRITA));
            celda.setBackgroundColor(FONDO);
            celda.setHorizontalAlignment(Element.ALIGN_CENTER);
            celda.setVerticalAlignment(Element.ALIGN_MIDDLE);
            celda.setPadding(3);
            t.addCell(celda);
        }
        for (Object o : items) {
            Map<String, Object> i = mapa(o);
            Integer unidad = i.get("uniMedida") instanceof Number n ? n.intValue() : null;
            fila(t, texto(i.get("numItem")), Element.ALIGN_CENTER);
            fila(t, cantidad(i.get("cantidad")), Element.ALIGN_RIGHT);
            fila(t, unidad == null ? "—" : unidades.getOrDefault(unidad.shortValue(), "—"), Element.ALIGN_LEFT);
            fila(t, i.get("codigo") == null ? "—" : texto(i.get("codigo")), Element.ALIGN_LEFT);
            fila(t, texto(i.get("descripcion")), Element.ALIGN_LEFT);
            for (String k : List.of("precioUni", "montoDescu", "noGravado", "ventaNoSuj", "ventaExenta", "ventaGravada")) {
                fila(t, monto(i.get(k)), Element.ALIGN_RIGHT);
            }
        }
        return t;
    }

    private PdfPTable resumen(Map<String, Object> res, String tipoDte) {
        PdfPTable t = new PdfPTable(new float[]{1.6f, 1});
        t.setWidthPercentage(100);
        t.setSpacingBefore(8);
        PdfPCell izquierda = new PdfPCell();
        izquierda.setBorder(Rectangle.NO_BORDER);
        izquierda.addElement(linea("Valor en letras", vacio(res.get("totalLetras")), NEGRITA));
        Integer condicion = res.get("condicionOperacion") instanceof Number n ? n.intValue() : null;
        izquierda.addElement(linea("Condición de la operación", CONDICION.getOrDefault(condicion, "—"), NEGRITA));
        izquierda.addElement(linea("Observaciones", vacio(res.get("observaciones")), NEGRITA));
        t.addCell(izquierda);

        PdfPTable totales = new PdfPTable(new float[]{2.2f, 1});
        totales.setWidthPercentage(100);
        total(totales, "Suma de ventas", res.get("subTotalVentas"), false);
        if (!"05".equals(tipoDte)) {
            total(totales, "Descuento ventas no sujetas", res.get("descuNoSuj"), false);
            total(totales, "Descuento ventas exentas", res.get("descuExenta"), false);
            total(totales, "Descuento ventas gravadas", res.get("descuGravada"), false);
        }
        total(totales, "Total descuentos", res.get("totalDescu"), false);
        if (!"01".equals(tipoDte)) {
            for (Object o : lista(res.get("tributos"))) {
                Map<String, Object> tr = mapa(o);
                total(totales, texto(tr.get("descripcion")), tr.get("valor"), false);
            }
            if (!"05".equals(tipoDte)) total(totales, "Sub-total", res.get("subTotal"), false);
            total(totales, "IVA percibido", res.get("ivaPerci"), false);
        }
        total(totales, "IVA retenido", res.get("ivaRete"), false);
        total(totales, "Monto total de la operación", res.get("montoTotalOperacion"), false);
        total(totales, "Total otros montos no afectos", res.get("totalNoGravado"), false);
        if ("01".equals(tipoDte)) total(totales, "IVA incluido", res.get("totalIva"), false);
        total(totales, "Total a pagar", res.get("totalPagar"), true);
        PdfPCell derecha = new PdfPCell(totales);
        derecha.setBorder(Rectangle.NO_BORDER);
        t.addCell(derecha);
        return t;
    }

    private static PdfPTable seccion(String titulo, PdfPTable contenido) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(4);
        PdfPCell cab = new PdfPCell(new Phrase(titulo.toUpperCase(), SUBTITULO));
        cab.setBorder(Rectangle.BOTTOM);
        cab.setPaddingBottom(2);
        t.addCell(cab);
        PdfPCell cuerpo = new PdfPCell(contenido);
        cuerpo.setBorder(Rectangle.NO_BORDER);
        cuerpo.setPaddingTop(2);
        t.addCell(cuerpo);
        return t;
    }

    private static PdfPTable sola(String texto) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.addCell(celda(new Phrase(texto, NORMAL)));
        return t;
    }

    private static PdfPTable pares() {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        return t;
    }

    private static void par(PdfPTable t, String rotulo, Object valor) {
        t.addCell(celda(linea(rotulo, vacio(valor), NEGRITA)));
    }

    private static Paragraph linea(String rotulo, String valor, Font fuente) {
        Paragraph p = new Paragraph();
        p.setLeading(10.5f);
        p.add(new Chunk(rotulo + ": ", ROTULO));
        p.add(new Chunk(valor == null || valor.isBlank() ? "—" : valor, fuente));
        return p;
    }

    private static PdfPCell celda(Paragraph p) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(1);
        c.addElement(p);
        return c;
    }

    private static PdfPCell celda(Phrase p) {
        return celda(p, Element.ALIGN_LEFT);
    }

    private static PdfPCell celda(Phrase p, int alineacion) {
        PdfPCell c = new PdfPCell(p);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(1);
        c.setHorizontalAlignment(alineacion);
        return c;
    }

    private static void fila(PdfPTable t, String valor, int alineacion) {
        PdfPCell c = new PdfPCell(new Phrase(valor, PEQUENA));
        c.setHorizontalAlignment(alineacion);
        c.setPadding(3);
        t.addCell(c);
    }

    private static void total(PdfPTable t, String rotulo, Object valor, boolean fuerte) {
        Font f = fuerte ? NEGRITA : NORMAL;
        PdfPCell a = new PdfPCell(new Phrase(rotulo, f));
        PdfPCell b = new PdfPCell(new Phrase(monto(valor), f));
        b.setHorizontalAlignment(Element.ALIGN_RIGHT);
        for (PdfPCell c : List.of(a, b)) {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(FONDO);
            c.setPadding(2.5f);
            if (fuerte) c.setBackgroundColor(FONDO);
            t.addCell(c);
        }
    }

    private static String direccion(Object valor, String ubicacion) {
        String complemento = valor == null ? null : texto(mapa(valor).get("complemento"));
        StringBuilder s = new StringBuilder();
        if (complemento != null && !complemento.isBlank()) s.append(complemento);
        if (ubicacion != null && !ubicacion.isBlank()) s.append(s.isEmpty() ? "" : ", ").append(ubicacion);
        return s.isEmpty() ? null : s.toString();
    }

    static String nitConGuiones(String nit) {
        if (nit == null || nit.isBlank()) return null;
        String d = nit.replaceAll("\\D", "");
        if (d.length() == 14) return d.substring(0, 4) + "-" + d.substring(4, 10) + "-" + d.substring(10, 13) + "-" + d.substring(13);
        if (d.length() == 9) return d.substring(0, 8) + "-" + d.substring(8);
        return d;
    }

    private static String nrcConGuion(String nrc) {
        if (nrc == null || nrc.isBlank()) return null;
        return nrc.length() > 1 ? nrc.substring(0, nrc.length() - 1) + "-" + nrc.substring(nrc.length() - 1) : nrc;
    }

    private static String fecha(String iso) {
        if (iso == null || iso.isBlank()) return "—";
        try {
            return LocalDate.parse(iso).format(DMY);
        } catch (RuntimeException e) {
            return iso;
        }
    }

    private static String monto(Object valor) {
        BigDecimal n = valor == null ? BigDecimal.ZERO : new BigDecimal(valor.toString());
        return "$" + String.format(Locale.US, "%,.2f", n.setScale(2, RoundingMode.HALF_UP));
    }

    private static String cantidad(Object valor) {
        if (valor == null) return "—";
        return new BigDecimal(valor.toString()).stripTrailingZeros().toPlainString();
    }

    private static int numero(Object valor) {
        return valor instanceof Number n ? n.intValue() : 0;
    }

    private static String vacio(Object valor) {
        String s = texto(valor);
        return s == null || s.isBlank() ? "—" : s;
    }

    private static String texto(Object valor) {
        return valor == null ? null : valor.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return valor instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> lista(Object valor) {
        return valor instanceof List<?> l ? (List<Object>) l : List.of();
    }
}
