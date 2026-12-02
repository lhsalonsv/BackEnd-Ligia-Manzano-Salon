package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.caja.entity.CajaEntity;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.configuracion.service.ParametroService;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.NotaCreditoRequest;
import com.ligiamanzano.salon.facturacion.entity.NcDetalleEntity;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import com.ligiamanzano.salon.facturacion.repository.NcDetalleRepository;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository.Ccf;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository.LineaCcf;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository.PagoForma;
import com.ligiamanzano.salon.inventario.service.InventarioService;
import com.ligiamanzano.salon.planilla.entity.ComisionEntity;
import com.ligiamanzano.salon.planilla.repository.ComisionRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import com.ligiamanzano.salon.ventas.entity.ReembolsoEntity;
import com.ligiamanzano.salon.ventas.repository.ReembolsoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotaCreditoService {

    private static final String ENTIDAD = "DTE";
    private static final String PROCESADO = "PROCESADO";
    private static final String INVALIDADO = "INVALIDADO";
    private static final int MESES_PLAZO = 3;
    private static final int MOTIVO_MIN = 5;
    private static final int MOTIVO_MAX = 3000;
    private static final int REFERENCIA_MAX = 40;
    private static final int MOTIVO_REEMBOLSO_MAX = 200;
    private static final int ITEM_PRODUCTO = 1;
    private static final int ITEM_SERVICIO = 2;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private record LineaNc(LineaCcf linea, int cantidad, BigDecimal montoSinIva) {}

    private final NotaCreditoRepository repo;
    private final DteConsultaRepository consultas;
    private final DteConsultaService detalle;
    private final DteService dtes;
    private final NcDetalleRepository ncDetalleRepo;
    private final ReembolsoRepository reembolsoRepo;
    private final ComisionRepository comisionRepo;
    private final InventarioService inventario;
    private final CajaService cajas;
    private final ParametroService parametros;
    private final BitacoraService bitacora;
    private final JsonMapper json;

    @Transactional
    public DteDetalleDTO emitir(int idCcf, NotaCreditoRequest dto) {
        Ccf ccf = repo.bloquear(idCcf).orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento."));
        if (!DteService.CREDITO_FISCAL.equals(ccf.tipoDte())) {
            throw estadoInvalido("La nota de crédito solo corrige un crédito fiscal; la factura se corrige anulándola.");
        }
        if (INVALIDADO.equals(ccf.estado()) || consultas.tieneInvalidacionViva(idCcf)) {
            throw estadoInvalido("El crédito fiscal está anulado.");
        }
        if (!PROCESADO.equals(ccf.estado())) {
            throw estadoInvalido("El crédito fiscal todavía no tiene el sello de Hacienda.");
        }
        LocalDate hasta = ccf.fecEmi().plusMonths(MESES_PLAZO);
        if (Fechas.hoy().isAfter(hasta)) {
            throw new ConflictoException("El plazo para la nota de crédito venció el " + hasta.format(FECHA) + ".", "FUERA_DE_PLAZO", null);
        }

        Map<String, String> campos = new LinkedHashMap<>();
        String motivo = Texto.limpio(dto == null ? null : dto.motivo());
        if (motivo == null || motivo.length() < MOTIVO_MIN || motivo.length() > MOTIVO_MAX) {
            campos.put("motivo", "Escribe el motivo, de 5 a 3000 caracteres.");
        }
        List<LineaNc> lineas = revisarLineas(ccf, dto == null ? null : dto.lineas(), campos);
        boolean lineasBien = campos.keySet().stream().noneMatch(k -> k.equals("lineas") || k.startsWith("linea-"));
        BigDecimal subtotal = lineas.stream().map(LineaNc::montoSinIva).reduce(CERO, BigDecimal::add);
        BigDecimal ivaPct = parametros.numero(ParametroService.IVA_PCT);
        BigDecimal iva = subtotal.multiply(ivaPct).divide(CIEN, 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(iva);
        if (lineasBien && total.signum() == 0) {
            campos.put("lineas", "La nota de crédito tiene que ser por más de $0.00.");
            lineasBien = false;
        }
        NotaCreditoRequest.Reembolso pedido = dto == null ? null : dto.reembolso();
        PagoForma forma = revisarReembolso(ccf.idVenta(), pedido, lineasBien ? total : null, campos);
        if (!campos.isEmpty()) {
            throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS", campos);
        }
        CajaEntity caja = cajas.abierta().orElseThrow(() ->
                new ConflictoException("No hay una caja abierta: ábrala antes de devolver el dinero.", "CAJA_CERRADA", null));

        List<BigDecimal> ivas = repartirIva(lineas, iva, ivaPct);
        List<DteService.Item> items = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) items.add(item(lineas.get(i), ivas.get(i)));
        Map<String, Object> receptor = ccf.receptor() == null ? null : json.readValue(ccf.receptor(), LinkedHashMap.class);
        DteService.Emitido nc = dtes.emitirNotaCredito(new DteService.NotaCredito(ccf.idDte(), ccf.idCliente(), ccf.codigoGeneracion(),
                ccf.fecEmi(), receptor, items, subtotal, iva, total, motivo));

        for (LineaNc l : lineas) {
            NcDetalleEntity d = new NcDetalleEntity();
            d.setIdDte(nc.idDte());
            d.setIdDetalleVenta(l.linea().idDetalleVenta());
            d.setCantidad(l.cantidad());
            d.setMontoSinIva(l.montoSinIva());
            ncDetalleRepo.saveAndFlush(d);
            if (l.linea().idProducto() != null) {
                inventario.devolver(l.linea().idProducto(), l.linea().idDetalleVenta(), d.getIdNcDetalle(), l.cantidad(),
                        InventarioService.DEVOLUCION_NC);
            }
            revertirComision(nc.idDte(), l);
        }
        comisionRepo.flush();

        ReembolsoEntity r = new ReembolsoEntity();
        r.setIdVenta(ccf.idVenta());
        r.setIdDteNc(nc.idDte());
        r.setIdFormaPago(forma.idFormaPago());
        r.setMonto(total);
        r.setReferencia(Texto.limpio(pedido.referencia()));
        r.setIdCaja(caja.getIdCaja());
        r.setIdUsuario(UsuarioActual.id());
        r.setMotivo(recortar("Nota de crédito " + nc.numeroControl() + ": " + motivo, MOTIVO_REEMBOLSO_MAX));
        reembolsoRepo.saveAndFlush(r);

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("creditoFiscal", ccf.numeroControl());
        datos.put("motivo", motivo);
        datos.put("lineas", lineas.stream().map(l -> l.linea().descripcion() + " × " + l.cantidad()).toList());
        datos.put("total", total);
        datos.put("reembolso", forma.nombre() + " $" + total.toPlainString());
        bitacora.registrarCambios(BitacoraService.ANULACIONES, "NOTA_CREDITO", ENTIDAD, nc.numeroControl(),
                "Emitió la nota de crédito " + nc.numeroControl() + " por $" + total.toPlainString() + " al crédito fiscal "
                        + ccf.numeroControl(),
                null, datos);
        return detalle.obtener(nc.idDte());
    }

    private List<LineaNc> revisarLineas(Ccf ccf, List<NotaCreditoRequest.Linea> pedidas, Map<String, String> campos) {
        List<LineaNc> revisadas = new ArrayList<>();
        if (pedidas == null || pedidas.isEmpty()) {
            campos.put("lineas", "Elige al menos una línea.");
            return revisadas;
        }
        Map<Integer, LineaCcf> delCredito = new HashMap<>();
        for (LineaCcf l : repo.lineas(ccf.idDte(), ccf.idVenta())) delCredito.put(l.idDetalleVenta(), l);
        Set<Integer> vistas = new HashSet<>();
        for (int i = 0; i < pedidas.size(); i++) {
            NotaCreditoRequest.Linea p = pedidas.get(i);
            String clave = "linea-" + i;
            LineaCcf l = p == null || p.idDetalleVenta() == null ? null : delCredito.get(p.idDetalleVenta());
            if (l == null) {
                campos.put(clave, "Esa línea no es de este crédito fiscal.");
                continue;
            }
            if (!vistas.add(l.idDetalleVenta())) {
                campos.put(clave, l.descripcion() + " ya está en otra línea.");
                continue;
            }
            int quedan = l.cantidad() - l.acreditada();
            if (quedan <= 0) {
                campos.put(clave, l.descripcion() + " ya se acreditó completo.");
                continue;
            }
            if (p.cantidad() == null || p.cantidad() < 1 || p.cantidad() > quedan) {
                campos.put(clave, quedan == 1 ? "De " + l.descripcion() + " solo queda 1 por acreditar."
                        : "La cantidad de " + l.descripcion() + " va de 1 a " + quedan + ".");
                continue;
            }
            BigDecimal monto = l.subtotalSinIva().multiply(BigDecimal.valueOf(p.cantidad()))
                    .divide(BigDecimal.valueOf(l.cantidad()), 2, RoundingMode.HALF_UP);
            revisadas.add(new LineaNc(l, p.cantidad(), monto));
        }
        return revisadas;
    }

    private PagoForma revisarReembolso(Integer idVenta, NotaCreditoRequest.Reembolso r, BigDecimal total, Map<String, String> campos) {
        if (r == null || r.idFormaPago() == null) {
            campos.put("reembolso", "Elige cómo se devuelve el dinero.");
            return null;
        }
        PagoForma f = idVenta == null ? null : repo.pagos(idVenta).stream()
                .filter(p -> p.idFormaPago() == r.idFormaPago())
                .findFirst().orElse(null);
        if (f == null) {
            campos.put("reembolso", "Elige una de las formas con que se pagó la venta.");
            return null;
        }
        String referencia = Texto.limpio(r.referencia());
        if (f.pideReferencia() && referencia == null) {
            campos.put("reembolso", "Escribe la referencia de la devolución con " + f.nombre().toLowerCase(Locale.ROOT) + ".");
        } else if (referencia != null && referencia.length() > REFERENCIA_MAX) {
            campos.put("reembolso", "La referencia admite hasta 40 caracteres.");
        } else if (total != null && f.disponible().compareTo(total) < 0) {
            campos.put("reembolso", "Con " + f.nombre().toLowerCase(Locale.ROOT) + " quedan $" + f.disponible().setScale(2).toPlainString()
                    + " por devolver y la nota de crédito es de $" + total.toPlainString() + ".");
        }
        return f;
    }

    private static List<BigDecimal> repartirIva(List<LineaNc> lineas, BigDecimal iva, BigDecimal ivaPct) {
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal asignado = CERO;
        for (int i = 0; i < lineas.size(); i++) {
            BigDecimal parte = i == lineas.size() - 1 ? iva.subtract(asignado)
                    : lineas.get(i).montoSinIva().multiply(ivaPct).divide(CIEN, 2, RoundingMode.HALF_UP);
            partes.add(parte);
            asignado = asignado.add(parte);
        }
        return partes;
    }

    private static DteService.Item item(LineaNc l, BigDecimal iva) {
        LineaCcf c = l.linea();
        BigDecimal cantidad = BigDecimal.valueOf(l.cantidad());
        BigDecimal precioUni = c.precioUni() == null ? l.montoSinIva().divide(cantidad, 2, RoundingMode.HALF_UP) : c.precioUni().setScale(2);
        BigDecimal descuento = precioUni.multiply(cantidad).subtract(l.montoSinIva()).max(CERO).setScale(2);
        int tipoItem = c.tipoItem() != null ? c.tipoItem() : c.idProducto() != null ? ITEM_PRODUCTO : ITEM_SERVICIO;
        return new DteService.Item(tipoItem, c.codigo(), c.codUnidadMedida(), c.descripcion(), l.cantidad(), precioUni, descuento,
                l.montoSinIva(), iva);
    }

    private void revertirComision(int idNc, LineaNc l) {
        repo.comision(l.linea().idDetalleVenta()).ifPresent(c -> {
            boolean completa = l.linea().acreditada() + l.cantidad() == l.linea().cantidad();
            BigDecimal monto = completa ? c.monto().add(c.revertido()).negate()
                    : c.monto().multiply(BigDecimal.valueOf(l.cantidad()))
                    .divide(BigDecimal.valueOf(l.linea().cantidad()), 2, RoundingMode.HALF_UP).negate();
            if (monto.signum() == 0) return;
            ComisionEntity n = new ComisionEntity();
            n.setIdEmpleado(c.idEmpleado());
            n.setIdDetalleVenta(l.linea().idDetalleVenta());
            n.setIdDteOrigen(idNc);
            n.setTipo(c.tipo());
            n.setMotivo(ComisionEntity.NOTA_CREDITO);
            n.setBaseSinIva(l.montoSinIva().negate());
            n.setPorcentaje(c.porcentaje());
            n.setMonto(monto);
            comisionRepo.save(n);
        });
    }

    private static ConflictoException estadoInvalido(String mensaje) {
        return new ConflictoException(mensaje, "ESTADO_INVALIDO", null);
    }

    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
