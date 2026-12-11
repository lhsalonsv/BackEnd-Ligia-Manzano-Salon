package com.ligiamanzano.salon.ventas.service;

import com.ligiamanzano.salon.agenda.service.CitaService;
import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.caja.entity.CajaEntity;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.caja.service.CuentaBancoService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.configuracion.entity.FormaPagoEntity;
import com.ligiamanzano.salon.configuracion.repository.FormaPagoRepository;
import com.ligiamanzano.salon.configuracion.service.ParametroService;
import com.ligiamanzano.salon.facturacion.service.DteService;
import com.ligiamanzano.salon.inventario.service.InventarioService;
import com.ligiamanzano.salon.planilla.entity.ComisionEntity;
import com.ligiamanzano.salon.planilla.repository.ComisionRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import com.ligiamanzano.salon.ventas.dto.DteVentaDTO;
import com.ligiamanzano.salon.ventas.dto.LineaVentaRequest;
import com.ligiamanzano.salon.ventas.dto.PagoRequest;
import com.ligiamanzano.salon.ventas.dto.VentaDTO;
import com.ligiamanzano.salon.ventas.dto.VentaRequest;
import com.ligiamanzano.salon.ventas.entity.DetalleVentaEntity;
import com.ligiamanzano.salon.ventas.entity.PagoEntity;
import com.ligiamanzano.salon.ventas.entity.VentaEntity;
import com.ligiamanzano.salon.ventas.repository.DetalleVentaRepository;
import com.ligiamanzano.salon.ventas.repository.PagoRepository;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository.Empleada;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository.Producto;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository.Servicio;
import com.ligiamanzano.salon.ventas.repository.VentaRepository;
import com.ligiamanzano.salon.ventas.service.VentaCalculo.Entrada;
import com.ligiamanzano.salon.ventas.service.VentaCalculo.Linea;
import com.ligiamanzano.salon.ventas.service.VentaCalculo.Resultado;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class VentaService {

    private static final String ENTIDAD = "VENTA";
    private static final String COBRADA = "COBRADA";
    private static final short UNIDAD_SERVICIO = 99;
    private static final int CANTIDAD_MAX = 9999;
    private static final int MOTIVO_MAX = 100;
    private static final int REFERENCIA_MAX = 40;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private record LineaRevisada(LineaVentaRequest pedido, String nombre, String codigo, short codUnidadMedida, Producto producto,
                                 Empleada empleada) {}

    private final VentaRepository repo;
    private final DetalleVentaRepository detalleRepo;
    private final PagoRepository pagoRepo;
    private final ComisionRepository comisionRepo;
    private final VentaConsultaRepository consultas;
    private final FormaPagoRepository formasPago;
    private final CuentaBancoService cuentasBanco;
    private final ParametroService parametros;
    private final InventarioService inventario;
    private final CajaService cajas;
    private final CitaService citas;
    private final DteService dtes;
    private final BitacoraService bitacora;

    @Transactional
    public VentaDTO cobrar(VentaRequest dto) {
        Map<String, String> campos = new LinkedHashMap<>();
        String tipo = dto.tipoDte();
        boolean tipoValido = VentaCalculo.FACTURA.equals(tipo) || VentaCalculo.CREDITO_FISCAL.equals(tipo);
        if (!tipoValido) campos.put("tipoDte", "Elija factura (01) o crédito fiscal (03).");
        revisarCliente(dto, campos);
        List<LineaRevisada> lineas = revisarLineas(dto.detalle(), campos);
        BigDecimal ivaPct = parametros.numero(ParametroService.IVA_PCT);

        Resultado calculo = null;
        if (tipoValido && !campos.containsKey("lineas") && lineas.size() == sizeDe(dto.detalle())) {
            List<Entrada> entradas = lineas.stream()
                    .map(l -> new Entrada(l.pedido().precioUnitario(), l.pedido().cantidad()))
                    .toList();
            BigDecimal bruto = VentaCalculo.calcular(tipo, entradas, CERO, ivaPct).bruto();
            BigDecimal descuento = dto.descuento() == null ? CERO : dto.descuento();
            String motivo = Texto.limpio(dto.motivoDescuento());
            if (descuento.signum() < 0 || descuento.scale() > 2) {
                campos.put("descuento", "No puede ser negativo, con hasta 2 decimales.");
            } else if (descuento.compareTo(bruto) > 0) {
                campos.put("descuento", "No puede pasar de $" + bruto.toPlainString() + ".");
            } else {
                if (descuento.signum() > 0 && motivo == null) campos.put("motivoDescuento", "Escriba el motivo del descuento.");
                if (motivo != null && motivo.length() > MOTIVO_MAX) campos.put("motivoDescuento", "Hasta 100 caracteres.");
                calculo = VentaCalculo.calcular(tipo, entradas, descuento, ivaPct);
            }
        }
        Map<Short, FormaPagoEntity> formas = revisarPagos(dto.pagos(), calculo, campos);
        if (!campos.isEmpty()) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", campos);
        }

        CajaEntity caja = cajas.abierta().orElseThrow(() ->
                new ConflictoException("No hay una caja abierta: ábrala antes de cobrar.", "CAJA_CERRADA", null));
        if (dto.idCita() != null) citas.revisarParaCobro(dto.idCita());
        dtes.emisorParaFacturar();

        VentaEntity v = new VentaEntity();
        v.setIdCaja(caja.getIdCaja());
        v.setIdCliente(dto.idCliente());
        v.setIdCita(dto.idCita());
        v.setIdUsuario(UsuarioActual.id());
        v.setSubtotalSinIva(calculo.subtotalSinIva());
        v.setIva(calculo.iva());
        v.setDescuento(calculo.descuento());
        v.setMotivoDescuento(calculo.descuento().signum() > 0 ? Texto.limpio(dto.motivoDescuento()) : null);
        v.setTotal(calculo.total());
        v.setEstado(COBRADA);
        repo.saveAndFlush(v);

        BigDecimal pctServicio = parametros.numero(ParametroService.COMISION_SERVICIO_PCT);
        for (int i = 0; i < lineas.size(); i++) {
            guardarLinea(v.getIdVenta(), i, lineas.get(i), calculo.lineas().get(i), pctServicio);
        }
        BigDecimal cambio = CERO;
        for (PagoRequest p : dto.pagos()) {
            PagoEntity pago = new PagoEntity();
            pago.setIdVenta(v.getIdVenta());
            pago.setIdFormaPago(p.idFormaPago());
            pago.setMonto(p.monto().setScale(2));
            pago.setReferencia(Texto.limpio(p.referencia()));
            pago.setCodigoCuentaBanco(formas.get(p.idFormaPago()).isPideReferencia() ? Texto.limpio(p.codigoCuentaBanco()) : null);
            if (p.montoRecibido() != null) {
                pago.setMontoRecibido(p.montoRecibido().setScale(2));
                pago.setCambio(p.montoRecibido().subtract(p.monto()).setScale(2));
                cambio = cambio.add(pago.getCambio());
            }
            pagoRepo.save(pago);
        }
        pagoRepo.flush();
        if (dto.idCita() != null) citas.marcarAtendida(dto.idCita());

        List<DteService.Item> items = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            items.add(itemDte(tipo, lineas.get(i), calculo.lineas().get(i)));
        }
        DteService.Emitido dte = dtes.emitirDeVenta(new DteService.Venta(v.getIdVenta(), tipo, dto.idCliente(), items,
                calculo.iva(), calculo.total(), dto.pagos().stream()
                .map(p -> new DteService.Pago(formas.get(p.idFormaPago()).getCodFormaPagoMh(), p.monto().setScale(2),
                        Texto.limpio(p.referencia())))
                .toList()));

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("tipoDte", tipo);
        datos.put("idCliente", dto.idCliente());
        datos.put("idCita", dto.idCita());
        datos.put("descuento", calculo.descuento());
        datos.put("total", calculo.total());
        datos.put("numeroControl", dte.numeroControl());
        datos.put("pagos", dto.pagos().stream()
                .map(p -> formas.get(p.idFormaPago()).getNombre() + " $" + p.monto().setScale(2).toPlainString())
                .toList());
        bitacora.registrarCambios(BitacoraService.VENTAS, "COBRAR", ENTIDAD, v.getIdVenta(),
                "Cobró la venta " + v.getIdVenta() + " por $" + calculo.total().toPlainString() + " ("
                        + (VentaCalculo.FACTURA.equals(tipo) ? "factura" : "crédito fiscal") + ", "
                        + (lineas.size() == 1 ? "1 línea" : lineas.size() + " líneas") + ")",
                null, datos);
        return new VentaDTO(v.getIdVenta(), tipo, calculo.subtotalSinIva(), calculo.iva(), calculo.descuento(),
                calculo.total(), cambio, new DteVentaDTO(dte.idDte(), dte.tipoDte(), dte.numeroControl(), dte.codigoGeneracion(),
                dte.estado(), dte.selloRecibido(), dte.fecEmi(), dte.horEmi()));
    }

    private static DteService.Item itemDte(String tipo, LineaRevisada l, Linea calculo) {
        LineaVentaRequest p = l.pedido();
        boolean factura = VentaCalculo.FACTURA.equals(tipo);
        BigDecimal precioUni = factura ? p.precioUnitario().setScale(2)
                : calculo.bruto().divide(BigDecimal.valueOf(p.cantidad()), 2, RoundingMode.HALF_UP);
        return new DteService.Item(
                p.idProducto() != null ? 1 : 2,
                l.codigo(),
                l.codUnidadMedida(),
                l.nombre(),
                p.cantidad(),
                precioUni,
                calculo.descuento(),
                factura ? calculo.total() : calculo.subtotalSinIva(),
                factura ? calculo.iva() : null);
    }

    private void guardarLinea(int idVenta, int i, LineaRevisada l, Linea calculo, BigDecimal pctServicio) {
        LineaVentaRequest p = l.pedido();
        DetalleVentaEntity d = new DetalleVentaEntity();
        d.setIdVenta(idVenta);
        d.setIdProducto(p.idProducto());
        d.setIdServicio(p.idServicio());
        d.setIdEmpleado(p.idEmpleado());
        d.setDescripcion(l.nombre());
        d.setCodUnidadMedida(l.codUnidadMedida());
        d.setCantidad(p.cantidad());
        d.setPrecioUnitario(p.precioUnitario().setScale(2));
        d.setDescuento(calculo.descuento());
        d.setSubtotalSinIva(calculo.subtotalSinIva());
        d.setIva(calculo.iva());
        detalleRepo.saveAndFlush(d);
        if (p.idProducto() != null) {
            try {
                d.setCostoPeps(inventario.consumir(p.idProducto(), p.cantidad(), InventarioService.SALIDA_VENTA, null, d.getIdDetalleVenta()));
            } catch (ConflictoException e) {
                if (!"STOCK_INSUFICIENTE".equals(e.getCodigo())) throw e;
                String mensaje = "De " + l.nombre() + " solo quedan " + consultas.existencia(p.idProducto()) + " unidades.";
                throw new ConflictoException(mensaje, "STOCK_INSUFICIENTE", Map.of("lineas", "La línea " + (i + 1) + ": " + mensaje));
            }
            detalleRepo.saveAndFlush(d);
        }
        if (!l.empleada().recibeComision()) return;
        ComisionEntity c = new ComisionEntity();
        c.setIdEmpleado(p.idEmpleado());
        c.setIdDetalleVenta(d.getIdDetalleVenta());
        c.setMotivo(ComisionEntity.VENTA);
        c.setBaseSinIva(calculo.subtotalSinIva());
        if (p.idServicio() != null) {
            c.setTipo(ComisionEntity.SERVICIO);
            c.setPorcentaje(pctServicio);
            c.setMonto(calculo.subtotalSinIva().multiply(pctServicio).divide(CIEN, 2, RoundingMode.HALF_UP));
        } else {
            c.setTipo(ComisionEntity.PRODUCTO);
            c.setMonto(l.producto().comisionFija().multiply(BigDecimal.valueOf(p.cantidad())).setScale(2, RoundingMode.HALF_UP));
        }
        if (c.getMonto().signum() > 0) comisionRepo.save(c);
    }

    private void revisarCliente(VentaRequest dto, Map<String, String> campos) {
        boolean credito = VentaCalculo.CREDITO_FISCAL.equals(dto.tipoDte());
        if (dto.idCliente() == null) {
            if (credito) campos.put("cliente", "El crédito fiscal necesita una clienta con sus datos fiscales.");
            return;
        }
        consultas.cliente(dto.idCliente()).ifPresentOrElse(c -> {
            if (!c.activo()) campos.put("cliente", "Esa clienta está inactiva.");
            else if (c.documentoInvalido() != null) {
                campos.put("cliente", "El " + c.documentoInvalido() + " de " + c.nombre() + " no existe: corríjalo en Clientes antes de cobrar.");
            } else if (credito && !c.faltanParaCredito().isEmpty()) {
                campos.put("cliente", c.nombre() + " no tiene " + Texto.enumerar(c.faltanParaCredito()) + ": complételos en Clientes.");
            }
        }, () -> campos.put("cliente", "Esa clienta no existe."));
    }

    private List<LineaRevisada> revisarLineas(List<LineaVentaRequest> detalle, Map<String, String> campos) {
        List<LineaRevisada> revisadas = new ArrayList<>();
        if (detalle == null || detalle.isEmpty()) {
            campos.put("lineas", "Agregue al menos una línea.");
            return revisadas;
        }
        for (int i = 0; i < detalle.size(); i++) {
            LineaVentaRequest l = detalle.get(i);
            String problema = null;
            String nombre = null;
            String codigo = null;
            short unidad = UNIDAD_SERVICIO;
            Producto producto = null;
            if ((l.idServicio() == null) == (l.idProducto() == null)) {
                problema = "elija un servicio o un producto.";
            } else if (l.cantidad() == null || l.cantidad() < 1 || l.cantidad() > CANTIDAD_MAX) {
                problema = "la cantidad va de 1 a 9999.";
            } else if (l.precioUnitario() == null || l.precioUnitario().signum() < 0 || l.precioUnitario().scale() > 2) {
                problema = "escriba el precio, con hasta 2 decimales.";
            } else if (l.idServicio() != null) {
                Optional<Servicio> s = consultas.servicio(l.idServicio());
                if (s.isEmpty() || !s.get().activo()) {
                    problema = "ese servicio no existe o está inactivo.";
                } else {
                    nombre = s.get().nombre();
                    codigo = s.get().codigo();
                    int comparacion = l.precioUnitario().compareTo(s.get().precio());
                    if (s.get().precioDesde() && comparacion < 0) {
                        problema = "el precio de " + nombre + " es desde $" + s.get().precio().toPlainString() + ": no puede ser menor.";
                    } else if (!s.get().precioDesde() && comparacion != 0) {
                        problema = "el precio de " + nombre + " es $" + s.get().precio().toPlainString() + ".";
                    }
                }
            } else {
                Optional<Producto> p = consultas.producto(l.idProducto());
                if (p.isEmpty() || !p.get().activo()) {
                    problema = "ese producto no existe o está inactivo.";
                } else {
                    producto = p.get();
                    nombre = producto.nombre();
                    codigo = producto.codigo();
                    unidad = producto.codUnidadMedida();
                    if (l.precioUnitario().compareTo(producto.precio()) != 0) {
                        problema = "el precio de " + nombre + " es $" + producto.precio().toPlainString() + ".";
                    }
                }
            }
            if (problema != null) campos.putIfAbsent("lineas", "La línea " + (i + 1) + ": " + problema);

            Empleada empleada = null;
            if (l.idEmpleado() == null) {
                campos.put("empleado-" + i, "Elija quién lo hizo o lo vendió.");
            } else {
                Optional<Empleada> e = consultas.empleada(l.idEmpleado());
                if (e.isEmpty()) campos.put("empleado-" + i, "Esa persona no existe.");
                else if (!e.get().trabaja()) campos.put("empleado-" + i, e.get().nombre() + " ya no trabaja en el salón.");
                else empleada = e.get();
            }
            if (problema == null && empleada != null) revisadas.add(new LineaRevisada(l, nombre, codigo, unidad, producto, empleada));
        }
        return revisadas;
    }

    private Map<Short, FormaPagoEntity> revisarPagos(List<PagoRequest> pagos, Resultado calculo, Map<String, String> campos) {
        Map<Short, FormaPagoEntity> formas = new HashMap<>();
        if (pagos == null || pagos.isEmpty()) {
            campos.put("pagos", "Agregue al menos un pago.");
            return formas;
        }
        BigDecimal suma = CERO;
        boolean montosValidos = true;
        Set<String> bancos = cuentasBanco.codigos();
        for (int i = 0; i < pagos.size(); i++) {
            PagoRequest p = pagos.get(i);
            String clave = "pago-" + i;
            FormaPagoEntity f = p.idFormaPago() == null ? null : formasPago.findById(p.idFormaPago()).orElse(null);
            if (f == null || !f.isActivo()) {
                campos.put(clave, "Elija una forma de pago activa.");
                montosValidos = false;
                continue;
            }
            formas.put(f.getIdFormaPago(), f);
            String referencia = Texto.limpio(p.referencia());
            if (p.monto() == null || p.monto().signum() <= 0 || p.monto().scale() > 2) {
                campos.put(clave, "El monto tiene que ser mayor que 0, con hasta 2 decimales.");
                montosValidos = false;
                continue;
            }
            suma = suma.add(p.monto());
            if (f.isPideReferencia() && referencia == null) {
                campos.put(clave, "Escriba la referencia del pago con " + f.getNombre().toLowerCase(Locale.ROOT) + ".");
            } else if (referencia != null && referencia.length() > REFERENCIA_MAX) {
                campos.put(clave, "La referencia admite hasta 40 caracteres.");
            } else if (f.isPideReferencia() && !bancos.contains(String.valueOf(Texto.limpio(p.codigoCuentaBanco())))) {
                campos.put(clave, "Elija el banco del voucher o de la transferencia.");
            } else if (p.montoRecibido() != null && !f.esEfectivo()) {
                campos.put(clave, "Solo el efectivo lleva monto recibido.");
            } else if (p.montoRecibido() != null && p.montoRecibido().compareTo(p.monto()) < 0) {
                campos.put(clave, "Lo recibido no alcanza para $" + p.monto().setScale(2).toPlainString() + ".");
            }
        }
        if (calculo != null && montosValidos && suma.compareTo(calculo.total()) != 0) {
            campos.put("pagos", "Los pagos suman $" + suma.setScale(2).toPlainString() + " y el total es $"
                    + calculo.total().toPlainString() + ".");
        }
        return formas;
    }

    private static int sizeDe(List<?> lista) {
        return lista == null ? 0 : lista.size();
    }
}
