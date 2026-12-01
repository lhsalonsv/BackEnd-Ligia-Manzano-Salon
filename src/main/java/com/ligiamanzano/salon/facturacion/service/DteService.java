package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.configuracion.service.ParametroService;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Direccion;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Emisor;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.NuevoDte;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Receptor;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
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
    private static final int VERSION_FACTURA = 2;
    private static final int VERSION_CREDITO_FISCAL = 4;
    private static final String PENDIENTE = "PENDIENTE";
    private static final String IVA = "20";
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    public record Item(int tipoItem, String codigo, short uniMedida, String descripcion, int cantidad, BigDecimal precioUni,
                       BigDecimal montoDescu, BigDecimal ventaGravada, BigDecimal ivaItem) {}

    public record Pago(String codigo, BigDecimal monto, String referencia) {}

    public record Venta(int idVenta, String tipoDte, Integer idCliente, List<Item> items, BigDecimal iva, BigDecimal total, List<Pago> pagos) {}

    public record Emitido(int idDte, String tipoDte, String numeroControl, String codigoGeneracion, String estado,
                          String selloRecibido, LocalDate fecEmi, LocalTime horEmi) {}

    private final DteEmisionRepository repo;
    private final CorrelativoService correlativos;
    private final ParametroService parametros;
    private final JsonMapper json;

    public Emisor emisorParaFacturar() {
        return repo.emisor().orElseThrow(() -> new ConflictoException(
                "Faltan los datos del negocio para facturar: complételos en Configuración.", "EMISOR_FALTANTE", null));
    }

    @Transactional
    public Emitido emitirDeVenta(Venta v) {
        Emisor emisor = emisorParaFacturar();
        boolean factura = FACTURA.equals(v.tipoDte());
        OffsetDateTime ahora = Fechas.local(java.time.Instant.now()).truncatedTo(ChronoUnit.SECONDS);
        LocalDate fecEmi = ahora.toLocalDate();
        LocalTime horEmi = ahora.toLocalTime();
        long numero = correlativos.siguiente(emisor.idEmisor(), emisor.codEstable(), fecEmi.getYear());
        String numeroControl = "DTE-" + v.tipoDte() + "-" + emisor.codEstable() + emisor.codPuntoVenta() + "-" + String.format("%015d", numero);
        UUID codigo = UUID.randomUUID();
        Receptor receptor = v.idCliente() == null ? null : repo.receptor(v.idCliente()).orElse(null);

        BigDecimal totalGravada = v.items().stream().map(Item::ventaGravada).reduce(CERO, BigDecimal::add);
        BigDecimal totalDescu = v.items().stream().map(Item::montoDescu).reduce(CERO, BigDecimal::add);
        Map<String, Object> documento = new LinkedHashMap<>();
        documento.put("identificacion", identificacion(factura, emisor.ambiente(), numeroControl, codigo, fecEmi, horEmi));
        documento.put("documentoRelacionado", null);
        documento.put("emisor", emisor(emisor));
        documento.put("receptor", factura ? receptorFactura(receptor) : receptorCredito(receptor));
        documento.put("otrosDocumentos", null);
        documento.put("ventaTercero", null);
        documento.put("cuerpoDocumento", cuerpo(factura, v.items()));
        documento.put("resumen", resumen(factura, totalGravada, totalDescu, v.iva(), v.total(), v.pagos()));
        documento.put("extension", null);
        documento.put("apendice", null);

        int idDte = repo.insertar(new NuevoDte(v.idVenta(), emisor.idEmisor(), v.idCliente(), UsuarioActual.id(), v.tipoDte(),
                factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL, emisor.ambiente(), codigo, numeroControl, fecEmi, horEmi,
                receptor == null || !factura || receptor.numDocumento() == null ? null : receptor.tipoDocumento(),
                receptor == null ? null : factura ? (receptor.tipoDocumento() == null ? null : receptor.numDocumento()) : receptor.nit(),
                receptor == null || factura ? null : receptor.nrc(),
                receptor == null ? null : factura ? receptor.nombre() : nombreFiscal(receptor),
                receptor == null ? null : receptor.correo(),
                totalGravada, v.iva(), v.total(),
                parametros.numero(ParametroService.RENTA_TIPO_INGRESO).intValue(),
                json.writeValueAsString(documento)));
        return new Emitido(idDte, v.tipoDte(), numeroControl, codigo.toString().toUpperCase(Locale.ROOT), PENDIENTE, null, fecEmi, horEmi);
    }

    private static Map<String, Object> identificacion(boolean factura, String ambiente, String numeroControl, UUID codigo,
                                                      LocalDate fecEmi, LocalTime horEmi) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", factura ? VERSION_FACTURA : VERSION_CREDITO_FISCAL);
        m.put("ambiente", ambiente);
        m.put("tipoDte", factura ? FACTURA : CREDITO_FISCAL);
        m.put("numeroControl", numeroControl);
        m.put("codigoGeneracion", codigo.toString().toUpperCase(Locale.ROOT));
        m.put("tipoModelo", 1);
        m.put("tipoOperacion", 1);
        m.put("tipoContingencia", null);
        m.put("motivoContin", null);
        m.put("fecEmi", fecEmi.toString());
        m.put("horEmi", horEmi.format(HORA));
        m.put("tipoMoneda", "USD");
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
        m.put("tipoEstablecimiento", e.tipoEstablecimiento());
        m.put("direccion", direccion(e.direccion()));
        m.put("telefono", e.telefono());
        m.put("correo", e.correo());
        m.put("codEstableMH", e.codEstableMh());
        m.put("codEstable", e.codEstable());
        m.put("codPuntoVentaMH", e.codPuntoVentaMh());
        m.put("codPuntoVenta", e.codPuntoVenta());
        return m;
    }

    private static Map<String, Object> receptorFactura(Receptor r) {
        Map<String, Object> m = new LinkedHashMap<>();
        boolean conDocumento = r != null && r.tipoDocumento() != null && r.numDocumento() != null;
        m.put("tipoDocumento", conDocumento ? r.tipoDocumento() : null);
        m.put("numDocumento", conDocumento ? r.numDocumento() : null);
        m.put("nrc", null);
        m.put("nombre", r == null ? null : r.nombre());
        m.put("codActividad", null);
        m.put("descActividad", null);
        m.put("direccion", r == null ? null : direccion(r.direccion()));
        m.put("telefono", r == null ? null : r.telefono());
        m.put("correo", r == null ? null : r.correo());
        return m;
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
            if (factura) m.put("ivaItem", it.ivaItem());
            lineas.add(m);
        }
        return lineas;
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
        if (!factura) m.put("ivaPerci1", CERO);
        m.put("ivaRete1", CERO);
        m.put("reteRenta", CERO);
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
