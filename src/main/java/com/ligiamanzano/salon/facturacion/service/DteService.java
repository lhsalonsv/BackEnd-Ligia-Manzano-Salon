package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.configuracion.service.ParametroService;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Copia;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Direccion;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Emisor;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.NuevoDte;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Receptor;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DteService {

    public static final String FACTURA = "01";
    public static final String CREDITO_FISCAL = "03";
    public static final String NOTA_CREDITO = "05";
    private static final int VERSION_FACTURA = 2;
    private static final int VERSION_CREDITO_FISCAL = 4;
    private static final int VERSION_NOTA_CREDITO = 4;
    private static final String NIT = "36";
    private static final int GENERACION_ELECTRONICA = 2;
    private static final String PENDIENTE = "PENDIENTE";
    private static final String IVA = "20";
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal UNO_MAS_IVA = new BigDecimal("1.13");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    public record Item(int tipoItem, String codigo, short uniMedida, String descripcion, int cantidad, BigDecimal precioUni,
                       BigDecimal montoDescu, BigDecimal ventaGravada, BigDecimal ivaItem) {}

    public record Pago(String codigo, BigDecimal monto, String referencia) {}

    public record Venta(int idVenta, String tipoDte, Integer idCliente, List<Item> items, BigDecimal iva, BigDecimal total, List<Pago> pagos) {}

    public record NotaCredito(int idCcf, Integer idCliente, String codigoCcf, LocalDate fecEmiCcf, Map<String, Object> receptorCcf,
                              List<Item> items, BigDecimal subtotal, BigDecimal iva, BigDecimal total, String motivo) {}

    public record Emitido(int idDte, String tipoDte, String numeroControl, String codigoGeneracion, String estado,
                          String selloRecibido, LocalDate fecEmi, LocalTime horEmi) {}

    private final DteEmisionRepository repo;
    private final CorrelativoService correlativos;
    private final ParametroService parametros;
    private final JsonMapper json;
    private final DocumentoReceptor documentos;

    public Emisor emisorParaFacturar() {
        return repo.emisor().orElseThrow(() -> new ConflictoException(
                "Faltan los datos del negocio para facturar: complételos en Configuración.", "EMISOR_FALTANTE", null));
    }

    @Transactional
    public Emitido emitirDeVenta(Venta v) {
        Emisor emisor = emisorParaFacturar();
        boolean factura = FACTURA.equals(v.tipoDte());
        OffsetDateTime ahora = ahora();
        LocalDate fecEmi = ahora.toLocalDate();
        LocalTime horEmi = ahora.toLocalTime();
        String numeroControl = numeroControl(emisor, v.tipoDte(), fecEmi);
        UUID codigo = UUID.randomUUID();
        Receptor receptor = v.idCliente() == null ? null : repo.receptor(v.idCliente()).orElse(null);

        BigDecimal totalGravada = v.items().stream().map(Item::ventaGravada).reduce(CERO, BigDecimal::add);
        BigDecimal totalDescu = v.items().stream().map(Item::montoDescu).reduce(CERO, BigDecimal::add);
        Map<String, Object> documento = new LinkedHashMap<>();
        documento.put("identificacion", identificacion(v.tipoDte(), factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL, emisor.ambiente(),
                numeroControl, codigo, fecEmi, horEmi));
        documento.put("documentoRelacionado", null);
        documento.put("emisor", emisor(emisor));
        documento.put("receptor", factura ? (receptor == null ? null : receptorFactura(receptor)) : receptorCredito(receptor));
        documento.put("otrosDocumentos", null);
        documento.put("ventaTercero", null);
        documento.put("cuerpoDocumento", cuerpo(factura, v.items()));
        documento.put("resumen", resumen(factura, totalGravada, totalDescu, v.iva(), v.total(), v.pagos()));
        documento.put("apendice", null);

        int idDte = insertarDeVenta(v.idVenta(), emisor, v.idCliente(), v.tipoDte(), codigo, numeroControl, fecEmi, horEmi, receptor,
                totalGravada, v.iva(), v.total(), documento);
        return new Emitido(idDte, v.tipoDte(), numeroControl, codigo.toString().toUpperCase(Locale.ROOT), PENDIENTE, null, fecEmi, horEmi);
    }

    @Transactional
    public Emitido emitirReemplazo(int idVenta, String tipoDte, Map<String, Object> original, Integer idCliente,
                                   BigDecimal totalGravada, BigDecimal iva, BigDecimal total) {
        Emisor emisor = emisorParaFacturar();
        boolean factura = FACTURA.equals(tipoDte);
        OffsetDateTime ahora = ahora();
        LocalDate fecEmi = ahora.toLocalDate();
        LocalTime horEmi = ahora.toLocalTime();
        String numeroControl = numeroControl(emisor, tipoDte, fecEmi);
        UUID codigo = UUID.randomUUID();
        Receptor receptor = idCliente == null ? null : repo.receptor(idCliente).orElse(null);

        Map<String, Object> documento = new LinkedHashMap<>(original);
        documento.put("identificacion", identificacion(tipoDte, factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL, emisor.ambiente(),
                numeroControl, codigo, fecEmi, horEmi));
        documento.put("emisor", emisor(emisor));
        documento.put("receptor", factura ? (receptor == null ? null : receptorFactura(receptor)) : receptorCredito(receptor));
        int idDte = insertarDeVenta(idVenta, emisor, idCliente, tipoDte, codigo, numeroControl, fecEmi, horEmi, receptor,
                totalGravada, iva, total, documento);
        return new Emitido(idDte, tipoDte, numeroControl, codigo.toString().toUpperCase(Locale.ROOT), PENDIENTE, null, fecEmi, horEmi);
    }

    @Transactional
    public Emitido emitirDeNuevo(int idRechazado) {
        Copia c = repo.copia(idRechazado);
        Emisor emisor = emisorParaFacturar();
        boolean factura = FACTURA.equals(c.tipoDte());
        int version = factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL;
        OffsetDateTime ahora = ahora();
        LocalDate fecEmi = ahora.toLocalDate();
        LocalTime horEmi = ahora.toLocalTime();
        String numeroControl = numeroControl(emisor, c.tipoDte(), fecEmi);
        UUID codigo = UUID.randomUUID();

        Map<String, Object> documento = new LinkedHashMap<>(json.readValue(c.json(), LinkedHashMap.class));
        documento.put("identificacion", identificacion(c.tipoDte(), version, emisor.ambiente(), numeroControl, codigo, fecEmi, horEmi));
        documento.put("emisor", emisor(emisor));
        int idDte = repo.insertar(new NuevoDte(c.idVenta(), c.idDte(), emisor.idEmisor(), c.idCliente(), UsuarioActual.id(), c.tipoDte(),
                version, emisor.ambiente(), codigo, numeroControl, fecEmi, horEmi, c.receptorTipoDocumento(), c.receptorNumDocumento(),
                c.receptorNrc(), c.receptorNombre(), c.receptorCorreo(), c.totalGravada(), c.totalIva(), c.totalPagar(),
                c.tipoIngresoRenta(), json.writeValueAsString(documento)));
        return new Emitido(idDte, c.tipoDte(), numeroControl, codigo.toString().toUpperCase(Locale.ROOT), PENDIENTE, null, fecEmi, horEmi);
    }

    private int insertarDeVenta(int idVenta, Emisor emisor, Integer idCliente, String tipoDte, UUID codigo, String numeroControl,
                                LocalDate fecEmi, LocalTime horEmi, Receptor receptor, BigDecimal totalGravada, BigDecimal iva,
                                BigDecimal total, Map<String, Object> documento) {
        boolean factura = FACTURA.equals(tipoDte);
        return repo.insertar(new NuevoDte(idVenta, null, emisor.idEmisor(), idCliente, UsuarioActual.id(), tipoDte,
                factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL, emisor.ambiente(), codigo, numeroControl, fecEmi, horEmi,
                receptor == null || !factura || receptor.numDocumento() == null ? null : documentos.tipo(receptor.tipoDocumento()),
                receptor == null ? null : factura
                        ? (receptor.tipoDocumento() == null ? null : documentos.numero(receptor.tipoDocumento(), receptor.numDocumento()))
                        : receptor.nit(),
                receptor == null || factura ? null : receptor.nrc(),
                receptor == null ? null : factura ? receptor.nombre() : nombreFiscal(receptor),
                receptor == null ? null : receptor.correo(),
                totalGravada, iva, total,
                parametros.numero(ParametroService.RENTA_TIPO_INGRESO).intValue(),
                json.writeValueAsString(documento)));
    }

    @Transactional
    public Emitido emitirNotaCredito(NotaCredito nc) {
        Emisor emisor = emisorParaFacturar();
        OffsetDateTime ahora = ahora();
        LocalDate fecEmi = ahora.toLocalDate();
        LocalTime horEmi = ahora.toLocalTime();
        String numeroControl = numeroControl(emisor, NOTA_CREDITO, fecEmi);
        UUID codigo = UUID.randomUUID();
        Map<String, Object> receptor = receptorNotaCredito(nc.receptorCcf());
        BigDecimal totalDescu = nc.items().stream().map(Item::montoDescu).reduce(CERO, BigDecimal::add);

        Map<String, Object> relacionado = new LinkedHashMap<>();
        relacionado.put("tipoDocumento", CREDITO_FISCAL);
        relacionado.put("tipoGeneracion", GENERACION_ELECTRONICA);
        relacionado.put("numeroDocumento", nc.codigoCcf());
        relacionado.put("fechaEmision", nc.fecEmiCcf().toString());

        Map<String, Object> emisorNc = emisor(emisor);
        emisorNc.remove("codEstable");
        emisorNc.remove("codPuntoVenta");

        Map<String, Object> documento = new LinkedHashMap<>();
        documento.put("identificacion", identificacion(NOTA_CREDITO, VERSION_NOTA_CREDITO, emisor.ambiente(), numeroControl, codigo,
                fecEmi, horEmi));
        documento.put("documentoRelacionado", List.of(relacionado));
        documento.put("emisor", emisorNc);
        documento.put("receptor", receptor);
        documento.put("ventaTercero", null);
        documento.put("cuerpoDocumento", cuerpoNotaCredito(nc.items(), nc.codigoCcf()));
        documento.put("resumen", resumenNotaCredito(nc.subtotal(), totalDescu, nc.iva(), nc.total(), nc.motivo()));
        documento.put("apendice", null);

        int idDte = repo.insertar(new NuevoDte(null, nc.idCcf(), emisor.idEmisor(), nc.idCliente(), UsuarioActual.id(), NOTA_CREDITO,
                VERSION_NOTA_CREDITO, emisor.ambiente(), codigo, numeroControl, fecEmi, horEmi,
                receptor == null ? null : NIT,
                receptor == null ? null : (String) receptor.get("numDocumento"),
                receptor == null ? null : (String) receptor.get("nrc"),
                receptor == null ? null : (String) receptor.get("nombre"),
                receptor == null ? null : (String) receptor.get("correo"),
                nc.subtotal(), nc.iva(), nc.total(),
                parametros.numero(ParametroService.RENTA_TIPO_INGRESO).intValue(),
                json.writeValueAsString(documento)));
        return new Emitido(idDte, NOTA_CREDITO, numeroControl, codigo.toString().toUpperCase(Locale.ROOT), PENDIENTE, null, fecEmi, horEmi);
    }

    private static OffsetDateTime ahora() {
        return Fechas.local(java.time.Instant.now()).truncatedTo(ChronoUnit.SECONDS);
    }

    private String numeroControl(Emisor emisor, String tipoDte, LocalDate fecEmi) {
        long numero = correlativos.siguiente(emisor.idEmisor(), emisor.codEstable(), fecEmi.getYear());
        return "DTE-" + tipoDte + "-" + emisor.codEstable() + emisor.codPuntoVenta() + "-" + String.format("%015d", numero);
    }

    private static Map<String, Object> receptorNotaCredito(Map<String, Object> ccf) {
        if (ccf == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tipoDocumento", NIT);
        m.put("numDocumento", ccf.get("nit"));
        m.put("nrc", ccf.get("nrc"));
        m.put("nombre", ccf.get("nombre"));
        m.put("codActividad", ccf.get("codActividad"));
        m.put("descActividad", ccf.get("descActividad"));
        m.put("nombreComercial", ccf.get("nombreComercial"));
        m.put("direccion", ccf.get("direccion"));
        m.put("telefono", ccf.get("telefono"));
        m.put("correo", ccf.get("correo"));
        return m;
    }

    public static boolean ivaSoloEnTributos(ObjectNode notaCredito) {
        boolean cambio = false;
        List<JsonNode> conIva = new ArrayList<>();
        notaCredito.path("cuerpoDocumento").forEach(conIva::add);
        conIva.add(notaCredito.path("resumen"));
        for (JsonNode n : conIva) {
            if (n instanceof ObjectNode o && o.has("totalIva") && o.get("totalIva").decimalValue().signum() != 0) {
                o.put("totalIva", CERO);
                cambio = true;
            }
        }
        return cambio;
    }

    private static List<Map<String, Object>> cuerpoNotaCredito(List<Item> items, String codigoCcf) {
        List<Map<String, Object>> lineas = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("numItem", i + 1);
            m.put("tipoItem", it.tipoItem());
            m.put("numeroDocumento", codigoCcf);
            m.put("cantidad", it.cantidad());
            m.put("codigo", it.codigo());
            m.put("codTributo", null);
            m.put("uniMedida", it.uniMedida());
            m.put("descripcion", it.descripcion());
            m.put("precioUni", it.precioUni());
            m.put("montoDescu", it.montoDescu());
            m.put("ventaNoSuj", CERO);
            m.put("ventaExenta", CERO);
            m.put("ventaGravada", it.ventaGravada());
            m.put("tributos", List.of(IVA));
            m.put("noGravado", CERO);
            m.put("ivaPerci", CERO);
            m.put("totalIva", CERO);
            m.put("ivaRete", CERO);
            lineas.add(m);
        }
        return lineas;
    }

    private static Map<String, Object> resumenNotaCredito(BigDecimal subtotal, BigDecimal totalDescu, BigDecimal iva, BigDecimal total,
                                                          String motivo) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalNoSuj", CERO);
        m.put("totalExenta", CERO);
        m.put("totalGravada", subtotal);
        m.put("subTotalVentas", subtotal);
        m.put("totalDescu", totalDescu);
        m.put("tributos", List.of(tributoIva(iva)));
        m.put("montoTotalOperacion", total);
        m.put("ivaPerci", CERO);
        m.put("totalIva", CERO);
        m.put("ivaRete", CERO);
        m.put("totalNoGravado", CERO);
        m.put("totalPagar", total);
        m.put("totalLetras", NumeroALetras.dolares(total));
        m.put("condicionOperacion", 1);
        m.put("observaciones", motivo);
        m.put("codigoRetencionMH", null);
        return m;
    }

    private static Map<String, Object> identificacion(String tipoDte, int version, String ambiente, String numeroControl, UUID codigo,
                                                      LocalDate fecEmi, LocalTime horEmi) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", version);
        m.put("ambiente", ambiente);
        m.put("tipoDte", tipoDte);
        m.put("numeroControl", numeroControl);
        m.put("codigoGeneracion", codigo.toString().toUpperCase(Locale.ROOT));
        m.put("tipoModelo", 1);
        m.put("tipoOperacion", 1);
        m.put("tipoContingencia", null);
        m.put("motivoContin", null);
        m.put("fecEmi", fecEmi.toString());
        m.put("horEmi", horEmi.format(HORA));
        m.put("tipoMoneda", "USD");
        if (NOTA_CREDITO.equals(tipoDte)) m.put("fusion", null);
        return m;
    }

    private static Map<String, Object> emisor(Emisor e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nit", e.nit());
        m.put("nrc", e.nrc());
        m.put("nombre", e.nombre());
        m.put("codActividad", e.codActividad());
        m.put("descActividad", e.descActividad());
        m.put("nombreComercial", e.nombreComercial());
        m.put("direccion", direccion(e.direccion()));
        m.put("telefono", e.telefono());
        m.put("correo", e.correo());
        m.put("codEstable", e.codEstable());
        m.put("codPuntoVenta", e.codPuntoVenta());
        return m;
    }

    private Map<String, Object> receptorFactura(Receptor r) {
        Map<String, Object> m = new LinkedHashMap<>();
        boolean conDocumento = r.tipoDocumento() != null && r.numDocumento() != null;
        m.put("tipoDocumento", conDocumento ? documentos.tipo(r.tipoDocumento()) : null);
        m.put("numDocumento", conDocumento ? documentos.numero(r.tipoDocumento(), r.numDocumento()) : null);
        m.put("nrc", null);
        m.put("nombre", r.nombre());
        m.put("codActividad", null);
        m.put("descActividad", null);
        m.put("direccion", direccion(r.direccion()));
        m.put("telefono", r.telefono());
        m.put("correo", r.correo());
        return m;
    }

    public Optional<Map<String, Object>> receptorCreditoDe(int idCliente) {
        return repo.receptor(idCliente).map(DteService::receptorCredito);
    }

    public Optional<Map<String, Object>> receptorNotaCreditoDe(int idCliente) {
        return receptorCreditoDe(idCliente).map(DteService::receptorNotaCredito);
    }

    private static Map<String, Object> receptorCredito(Receptor r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nit", r.nit());
        m.put("nrc", r.nrc());
        m.put("nombre", nombreFiscal(r));
        m.put("codActividad", r.codActividad());
        m.put("descActividad", r.descActividad());
        m.put("nombreComercial", r.nombreComercial());
        m.put("direccion", direccion(r.direccion()));
        m.put("telefono", r.telefono());
        m.put("correo", r.correo());
        return m;
    }

    private static String nombreFiscal(Receptor r) {
        return r.razonSocial() == null ? r.nombre() : r.razonSocial();
    }

    private static Map<String, Object> direccion(Direccion d) {
        if (d == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("departamento", d.departamento());
        m.put("municipio", d.municipio());
        m.put("distrito", d.distrito());
        m.put("complemento", d.complemento());
        return m;
    }

    private static List<Map<String, Object>> cuerpo(boolean factura, List<Item> items) {
        List<Map<String, Object>> lineas = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("numItem", i + 1);
            m.put("tipoItem", it.tipoItem());
            m.put("numeroDocumento", null);
            m.put("cantidad", it.cantidad());
            m.put("codigo", it.codigo());
            m.put("codTributo", null);
            m.put("uniMedida", it.uniMedida());
            m.put("descripcion", it.descripcion());
            m.put("precioUni", it.precioUni());
            m.put("montoDescu", it.montoDescu());
            m.put("ventaNoSuj", CERO);
            m.put("ventaExenta", CERO);
            m.put("ventaGravada", it.ventaGravada());
            m.put("tributos", factura ? null : List.of(IVA));
            m.put("psv", CERO);
            m.put("noGravado", CERO);
            if (factura) m.put("ivaItem", ivaItem(it.ventaGravada(), it.ivaItem()));
            lineas.add(m);
        }
        return lineas;
    }

    static BigDecimal ivaItem(BigDecimal ventaGravada, BigDecimal iva) {
        if (iva.signum() != 0 || ventaGravada.signum() <= 0) return iva;
        return ventaGravada.subtract(ventaGravada.divide(UNO_MAS_IVA, 8, RoundingMode.HALF_UP));
    }

    private static Map<String, Object> resumen(boolean factura, BigDecimal totalGravada, BigDecimal totalDescu, BigDecimal iva,
                                               BigDecimal total, List<Pago> pagos) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalNoSuj", CERO);
        m.put("totalExenta", CERO);
        m.put("totalGravada", totalGravada);
        m.put("subTotalVentas", totalGravada);
        m.put("descuNoSuj", CERO);
        m.put("descuExenta", CERO);
        m.put("descuGravada", CERO);
        m.put("porcentajeDescuento", CERO);
        m.put("totalDescu", totalDescu);
        m.put("tributos", factura ? null : List.of(tributoIva(iva)));
        m.put("subTotal", totalGravada);
        if (!factura) m.put("ivaPerci", CERO);
        m.put("ivaRete", CERO);
        m.put("montoTotalOperacion", total);
        m.put("totalNoGravado", CERO);
        m.put("totalPagar", total);
        m.put("totalLetras", NumeroALetras.dolares(total));
        if (factura) m.put("totalIva", iva);
        m.put("saldoFavor", CERO);
        m.put("condicionOperacion", 1);
        m.put("pagos", pagos.stream().map(p -> {
            Map<String, Object> pago = new LinkedHashMap<>();
            pago.put("codigo", p.codigo());
            pago.put("montoPago", p.monto());
            pago.put("referencia", p.referencia());
            pago.put("plazo", null);
            pago.put("periodo", null);
            return pago;
        }).toList());
        m.put("numPagoElectronico", null);
        m.put("observaciones", null);
        return m;
    }

    private static Map<String, Object> tributoIva(BigDecimal iva) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigo", IVA);
        m.put("descripcion", "Impuesto al Valor Agregado 13%");
        m.put("valor", iva);
        return m;
    }
}
