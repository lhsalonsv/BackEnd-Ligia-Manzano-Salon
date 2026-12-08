package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.caja.entity.CajaEntity;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.exception.ServicioNoDisponibleException;
import com.ligiamanzano.salon.common.exception.SinPermisoException;
import com.ligiamanzano.salon.common.util.Documentos;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.InvalidacionRequest;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient;
import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Emisor;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository.Documento;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository.LineaVendida;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository.NuevaInvalidacion;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository;
import com.ligiamanzano.salon.facturacion.repository.NotaCreditoRepository.PagoForma;
import com.ligiamanzano.salon.inventario.service.InventarioService;
import com.ligiamanzano.salon.planilla.entity.ComisionEntity;
import com.ligiamanzano.salon.planilla.repository.ComisionRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import com.ligiamanzano.salon.ventas.entity.ReembolsoEntity;
import com.ligiamanzano.salon.ventas.repository.ReembolsoRepository;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class InvalidacionService {

    private static final String ENTIDAD = "DTE";
    private static final String PROCESADO = "PROCESADO";
    private static final String INVALIDADO = "INVALIDADO";
    private static final short CORREGIR_DATOS = 1;
    private static final short DESHACER_VENTA = 2;
    private static final int VERSION_EVENTO = 3;
    private static final int MOTIVO_MIN = 5;
    private static final int MOTIVO_MAX = 200;
    private static final int NOMBRE_MAX = 100;
    private static final int DOCUMENTO_MAX = 20;
    private static final int REFERENCIA_MAX = 40;
    private static final String DUI = "13";
    private static final String NIT = "36";
    private static final Set<String> DOCUMENTOS = Set.of(NIT, DUI, "02", "03", "37");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private record ReembolsoAceptado(PagoForma forma, BigDecimal monto, String referencia) {}

    private final InvalidacionRepository repo;
    private final NotaCreditoRepository notas;
    private final DteConsultaRepository consultas;
    private final DteConsultaService detalle;
    private final DteService dtes;
    private final VentaConsultaRepository ventas;
    private final ReembolsoRepository reembolsoRepo;
    private final ComisionRepository comisionRepo;
    private final InventarioService inventario;
    private final CajaService cajas;
    private final HaciendaClient hacienda;
    private final BitacoraService bitacora;
    private final JsonMapper json;

    @Transactional(noRollbackFor = RechazoHaciendaException.class)
    public DteDetalleDTO invalidar(int idDte, InvalidacionRequest dto) {
        Documento d = repo.bloquear(idDte).orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento."));
        DteDetalleDTO.Responsable responsable = consultas.responsable(UsuarioActual.id()).orElseThrow(() ->
                new SinPermisoException("Su usuario no está enlazado a una empleada con DUI: no puede anular documentos."));
        revisarEstado(d);

        Map<String, String> campos = new LinkedHashMap<>();
        Short tipo = dto == null ? null : dto.tipoAnulacion();
        boolean tipoValido = tipo != null && (tipo == CORREGIR_DATOS || tipo == DESHACER_VENTA);
        if (!tipoValido) campos.put("tipoAnulacion", "Elige 1 (error en los datos de la clienta) o 2 (se deshizo la venta).");
        String motivo = Texto.limpio(dto == null ? null : dto.motivo());
        if (motivo == null || motivo.length() < MOTIVO_MIN || motivo.length() > MOTIVO_MAX) {
            campos.put("motivo", "Escribe el motivo, de 5 a 200 caracteres.");
        }
        InvalidacionRequest.Solicitante solicitante = dto == null ? null : dto.solicitante();
        revisarSolicitante(solicitante, campos);
        List<ReembolsoAceptado> reembolsos = List.of();
        if (tipoValido && tipo == CORREGIR_DATOS) {
            revisarClienteReemplazo(d, dto.idClienteReemplazo(), campos);
            if (dto.reembolsos() != null && !dto.reembolsos().isEmpty()) {
                campos.put("reembolso-0", "Corregir los datos de la clienta no devuelve dinero.");
            }
        } else if (tipoValido) {
            reembolsos = revisarReembolsos(d.idVenta(), dto.reembolsos(), campos);
        }
        if (!campos.isEmpty()) {
            throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS", campos);
        }

        Emisor emisor = dtes.emisorParaFacturar();
        if (emisor.codEstableMh() == null || emisor.codPuntoVentaMh() == null) {
            throw new ConflictoException("Faltan los códigos que Hacienda le asignó al establecimiento y al punto de venta.",
                    "EMISOR_FALTANTE", null);
        }
        CajaEntity caja = reembolsos.isEmpty() ? null : cajas.abierta().orElseThrow(() ->
                new ConflictoException("No hay una caja abierta: ábrala antes de devolver el dinero.", "CAJA_CERRADA", null));
        if (!hacienda.conectado()) throw sinRespuesta();

        Documento reemplazo = tipo == CORREGIR_DATOS ? reemplazo(d, emisor, dto.idClienteReemplazo()) : null;
        LocalTime horEmi = Fechas.local(java.time.Instant.now()).toLocalTime().truncatedTo(ChronoUnit.SECONDS);
        LocalDate fecEmi = DteService.FACTURA.equals(d.tipoDte()) ? Fechas.hoy() : d.fecEmi();
        UUID codigo = UUID.randomUUID();
        Map<String, Object> evento = evento(d, emisor, codigo, fecEmi, horEmi, reemplazo, tipo, motivo, responsable, solicitante);
        String jsonEvento = json.writeValueAsString(evento);
        int idInvalidacion = repo.insertar(new NuevaInvalidacion(idDte, reemplazo == null ? null : reemplazo.idDte(), codigo, fecEmi,
                horEmi, tipo, motivo, recortar(responsable.nombre(), NOMBRE_MAX), responsable.tipoDocumento(), responsable.numDocumento(),
                Texto.limpio(solicitante.nombre()), solicitante.tipoDocumento(), Texto.limpio(solicitante.numDocumento()),
                UsuarioActual.id(), jsonEvento));

        RespuestaHacienda respuesta = hacienda.anular(emisor.ambiente(), jsonEvento).orElseThrow(this::sinRespuesta);
        String observaciones = json.writeValueAsString(respuesta.observaciones() == null ? List.of() : respuesta.observaciones());
        repo.registrarTransmision(null, idInvalidacion, "INVALIDACION", respuesta, observaciones);
        repo.resultadoInvalidacion(idInvalidacion, respuesta, observaciones);
        if (!respuesta.procesado()) {
            throw new RechazoHaciendaException("Hacienda rechazó la anulación: " + Objects.toString(respuesta.descripcionMsg(), "sin motivo")
                    + ". El documento sigue vigente.", respuesta.observaciones());
        }
        repo.marcarInvalidado(idDte);
        if (tipo == DESHACER_VENTA) deshacerVenta(d, motivo, reembolsos, caja, idInvalidacion);

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("tipoAnulacion", tipo);
        datos.put("motivo", motivo);
        datos.put("solicitante", Texto.limpio(solicitante.nombre()));
        if (reemplazo != null) datos.put("reemplazo", reemplazo.numeroControl());
        if (!reembolsos.isEmpty()) {
            datos.put("reembolsos", reembolsos.stream().map(r -> r.forma().nombre() + " $" + r.monto().toPlainString()).toList());
        }
        bitacora.registrarCambios(BitacoraService.ANULACIONES, "ANULAR", ENTIDAD, d.numeroControl(),
                "Anuló el documento " + d.numeroControl() + (tipo == CORREGIR_DATOS
                        ? " por error en los datos de la clienta (reemplazo " + reemplazo.numeroControl() + ")"
                        : " porque se deshizo la venta"),
                null, datos);
        return detalle.obtener(idDte);
    }

    private void revisarEstado(Documento d) {
        if (DteService.NOTA_CREDITO.equals(d.tipoDte())) throw estadoInvalido("La nota de crédito no se anula desde aquí, por ahora.");
        if (INVALIDADO.equals(d.estado()) || consultas.tieneInvalidacionViva(d.idDte())) throw estadoInvalido("El documento ya está anulado.");
        if (!PROCESADO.equals(d.estado()) || d.fhProcesamiento() == null) {
            throw estadoInvalido("El documento todavía no tiene el sello de Hacienda.");
        }
        if (DteService.CREDITO_FISCAL.equals(d.tipoDte()) && consultas.tieneNotaCreditoVigente(d.idDte())) {
            throw new ConflictoException("El crédito fiscal tiene una nota de crédito vigente: primero anule la nota de crédito.",
                    "TIENE_NC", null);
        }
        LocalDate hasta = PlazosDte.anulacion(d.tipoDte(), Fechas.local(d.fhProcesamiento()).toLocalDate());
        if (Fechas.hoy().isAfter(hasta)) {
            throw new ConflictoException("El plazo para anular venció el " + hasta.format(FECHA) + ".", "FUERA_DE_PLAZO", null);
        }
    }

    private static void revisarSolicitante(InvalidacionRequest.Solicitante s, Map<String, String> campos) {
        String nombre = s == null ? null : Texto.limpio(s.nombre());
        String tipo = s == null ? null : Texto.limpio(s.tipoDocumento());
        String numero = s == null ? null : Texto.limpio(s.numDocumento());
        if (nombre == null || nombre.length() > NOMBRE_MAX) {
            campos.put("solicitante-nombre", "Escribe el nombre de quien pide la anulación, hasta 100 caracteres.");
        }
        if (tipo == null || !DOCUMENTOS.contains(tipo)) campos.put("solicitante-tipo", "Elige el tipo de documento.");
        if (numero == null || numero.length() > DOCUMENTO_MAX) {
            campos.put("solicitante-numero", "Escribe el número de documento, hasta 20 caracteres.");
        } else if (DUI.equals(tipo) && !numero.matches("\\d{8}-\\d")) {
            campos.put("solicitante-numero", "El DUI va así: 00000000-0.");
        } else if (DUI.equals(tipo) && !Documentos.duiValido(numero)) {
            campos.put("solicitante-numero", Documentos.DUI_INVALIDO);
        } else if (NIT.equals(tipo) && !numero.matches("\\d{9}|\\d{14}")) {
            campos.put("solicitante-numero", "El NIT lleva 9 o 14 dígitos, sin guiones.");
        }
    }

    private void revisarClienteReemplazo(Documento d, Integer idCliente, Map<String, String> campos) {
        boolean credito = DteService.CREDITO_FISCAL.equals(d.tipoDte());
        if (Objects.equals(idCliente, d.idCliente())) {
            campos.put("cliente", idCliente == null ? "Elija la clienta correcta." : "El reemplazo tiene que ser otra clienta.");
            return;
        }
        if (idCliente == null) {
            if (credito) campos.put("cliente", "El crédito fiscal necesita una clienta con sus datos fiscales.");
            return;
        }
        ventas.cliente(idCliente).ifPresentOrElse(c -> {
            if (!c.activo()) campos.put("cliente", "Esa clienta está inactiva.");
            else if (credito && !c.faltanParaCredito().isEmpty()) {
                campos.put("cliente", c.nombre() + " no tiene " + Texto.enumerar(c.faltanParaCredito()) + ": complételos en Clientes.");
            }
        }, () -> campos.put("cliente", "Esa clienta no existe."));
    }

    private List<ReembolsoAceptado> revisarReembolsos(Integer idVenta, List<InvalidacionRequest.Reembolso> pedidos, Map<String, String> campos) {
        List<PagoForma> formas = idVenta == null ? List.of()
                : notas.pagos(idVenta).stream().filter(p -> p.disponible().signum() > 0).toList();
        List<InvalidacionRequest.Reembolso> lista = pedidos == null ? List.of() : pedidos;
        List<ReembolsoAceptado> aceptados = new ArrayList<>();
        Set<Short> vistas = new HashSet<>();
        for (int i = 0; i < lista.size(); i++) {
            InvalidacionRequest.Reembolso r = lista.get(i);
            String clave = "reembolso-" + i;
            PagoForma f = r == null || r.idFormaPago() == null ? null
                    : formas.stream().filter(p -> p.idFormaPago() == r.idFormaPago()).findFirst().orElse(null);
            if (f == null) {
                campos.put(clave, "Elige una de las formas con que se pagó la venta.");
                continue;
            }
            String forma = f.nombre().toLowerCase(Locale.ROOT);
            if (!vistas.add(f.idFormaPago())) {
                campos.put(clave, "Ya hay otra devolución con " + forma + ".");
                continue;
            }
            String referencia = Texto.limpio(r.referencia());
            BigDecimal disponible = f.disponible().setScale(2);
            if (r.monto() == null || r.monto().compareTo(disponible) != 0) {
                campos.put(clave, "Con " + forma + " se devuelven $" + disponible.toPlainString()
                        + (f.devuelto().signum() > 0 ? ", lo que queda por devolver." : ", lo mismo que se pagó."));
            } else if (f.pideReferencia() && referencia == null) {
                campos.put(clave, "Escribe la referencia de la devolución con " + forma + ".");
            } else if (referencia != null && referencia.length() > REFERENCIA_MAX) {
                campos.put(clave, "La referencia admite hasta 40 caracteres.");
            } else {
                aceptados.add(new ReembolsoAceptado(f, disponible, referencia));
            }
        }
        List<String> faltan = formas.stream()
                .filter(f -> !vistas.contains(f.idFormaPago()))
                .map(f -> "$" + f.disponible().setScale(2).toPlainString() + " con " + f.nombre().toLowerCase(Locale.ROOT))
                .toList();
        if (!faltan.isEmpty()) campos.put("reembolsos", "Falta devolver " + Texto.enumerar(faltan) + ".");
        return aceptados;
    }

    private Documento reemplazo(Documento d, Emisor emisor, Integer idCliente) {
        Optional<Integer> anterior = repo.reemplazoAnterior(d.idDte(), idCliente);
        if (anterior.isPresent()) return repo.bloquear(anterior.get()).orElseThrow();
        Map<String, Object> original = json.readValue(d.json(), LinkedHashMap.class);
        DteService.Emitido e = dtes.emitirReemplazo(d.idVenta(), d.tipoDte(), original, idCliente, d.totalGravada(), d.totalIva(),
                d.totalPagar());
        Documento nuevo = repo.bloquear(e.idDte()).orElseThrow();
        RespuestaHacienda r = hacienda.recibirDte(emisor.ambiente(), nuevo.tipoDte(), nuevo.version(), nuevo.codigoGeneracion(), nuevo.json())
                .orElseThrow(this::sinRespuesta);
        repo.registrarTransmision(nuevo.idDte(), null, "RECEPCION", r,
                json.writeValueAsString(r.observaciones() == null ? List.of() : r.observaciones()));
        repo.resultadoDte(nuevo.idDte(), r);
        if (!r.procesado()) {
            throw new RechazoHaciendaException("Hacienda rechazó el documento de reemplazo " + nuevo.numeroControl() + ": "
                    + Objects.toString(r.descripcionMsg(), "sin motivo") + ". El documento original sigue vigente.", r.observaciones());
        }
        return repo.bloquear(nuevo.idDte()).orElseThrow();
    }

    private Map<String, Object> evento(Documento d, Emisor e, UUID codigo, LocalDate fecEmi, LocalTime horEmi, Documento reemplazo,
                                       short tipo, String motivo, DteDetalleDTO.Responsable responsable,
                                       InvalidacionRequest.Solicitante solicitante) {
        Map<String, Object> identificacion = new LinkedHashMap<>();
        identificacion.put("version", VERSION_EVENTO);
        identificacion.put("ambiente", e.ambiente());
        identificacion.put("codigoGeneracion", codigo.toString().toUpperCase(Locale.ROOT));
        identificacion.put("fecEmi", fecEmi.toString());
        identificacion.put("horEmi", horEmi.format(HORA));
        identificacion.put("fusion", null);

        Map<String, Object> emisor = new LinkedHashMap<>();
        emisor.put("nit", e.nit());
        emisor.put("nombre", e.nombre());
        emisor.put("codEstableMH", e.codEstableMh());
        emisor.put("codEstable", e.codEstable());
        emisor.put("codPuntoVentaMH", e.codPuntoVentaMh());
        emisor.put("codPuntoVenta", e.codPuntoVenta());
        emisor.put("telefono", e.telefono());
        emisor.put("correo", e.correo());

        Map<String, Object> original = json.readValue(d.json(), LinkedHashMap.class);
        Map<?, ?> receptor = original.get("receptor") instanceof Map<?, ?> m ? m : null;
        boolean credito = DteService.CREDITO_FISCAL.equals(d.tipoDte());
        Map<String, Object> documento = new LinkedHashMap<>();
        documento.put("tipoDte", d.tipoDte());
        documento.put("codigoGeneracion", d.codigoGeneracion());
        documento.put("selloRecibido", d.selloRecibido());
        documento.put("numeroControl", d.numeroControl());
        documento.put("fecEmi", d.fecEmi().toString());
        documento.put("codigoGeneracionR", reemplazo == null ? null : reemplazo.codigoGeneracion());
        documento.put("tipoDocumento", receptor == null ? null : credito ? NIT : receptor.get("tipoDocumento"));
        documento.put("numDocumento", receptor == null ? null : credito ? receptor.get("nit") : receptor.get("numDocumento"));
        documento.put("nombre", receptor == null ? null : receptor.get("nombre"));
        documento.put("telefono", receptor == null ? null : receptor.get("telefono"));
        documento.put("correo", receptor == null ? null : receptor.get("correo"));

        Map<String, Object> motivoEvento = new LinkedHashMap<>();
        motivoEvento.put("tipoAnulacion", (int) tipo);
        motivoEvento.put("motivoAnulacion", motivo);
        motivoEvento.put("nombreResponsable", recortar(responsable.nombre(), NOMBRE_MAX));
        motivoEvento.put("tipDocResponsable", responsable.tipoDocumento());
        motivoEvento.put("numDocResponsable", responsable.numDocumento());
        motivoEvento.put("nombreSolicita", Texto.limpio(solicitante.nombre()));
        motivoEvento.put("tipDocSolicita", solicitante.tipoDocumento());
        motivoEvento.put("numDocSolicita", Texto.limpio(solicitante.numDocumento()));

        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("identificacion", identificacion);
        evento.put("emisor", emisor);
        evento.put("documento", documento);
        evento.put("motivo", motivoEvento);
        return evento;
    }

    private void deshacerVenta(Documento d, String motivo, List<ReembolsoAceptado> reembolsos, CajaEntity caja, int idInvalidacion) {
        repo.anularVenta(d.idVenta(), motivo, UsuarioActual.id());
        for (LineaVendida l : repo.lineasVendidas(d.idVenta())) {
            if (l.idProducto() != null) {
                inventario.devolver(l.idProducto(), l.idDetalleVenta(), null, l.cantidad(), InventarioService.DEVOLUCION_ANULACION);
            }
            notas.comision(l.idDetalleVenta()).ifPresent(c -> {
                BigDecimal monto = c.monto().add(c.revertido()).negate();
                if (monto.signum() == 0) return;
                ComisionEntity n = new ComisionEntity();
                n.setIdEmpleado(c.idEmpleado());
                n.setIdDetalleVenta(l.idDetalleVenta());
                n.setTipo(c.tipo());
                n.setMotivo(ComisionEntity.ANULACION);
                n.setBaseSinIva(l.subtotalSinIva().negate());
                n.setPorcentaje(c.porcentaje());
                n.setMonto(monto);
                comisionRepo.save(n);
            });
        }
        comisionRepo.flush();
        for (ReembolsoAceptado r : reembolsos) {
            ReembolsoEntity e = new ReembolsoEntity();
            e.setIdVenta(d.idVenta());
            e.setIdInvalidacion(idInvalidacion);
            e.setIdFormaPago(r.forma().idFormaPago());
            e.setMonto(r.monto());
            e.setReferencia(r.referencia());
            e.setIdCaja(caja.getIdCaja());
            e.setIdUsuario(UsuarioActual.id());
            e.setMotivo(recortar("Anulación " + d.numeroControl() + ": " + motivo, MOTIVO_MAX));
            reembolsoRepo.save(e);
        }
        reembolsoRepo.flush();
    }

    private ServicioNoDisponibleException sinRespuesta() {
        return new ServicioNoDisponibleException("Hacienda no responde: no se anuló nada. Intente de nuevo en unos minutos.",
                "HACIENDA_SIN_RESPUESTA");
    }

    private static ConflictoException estadoInvalido(String mensaje) {
        return new ConflictoException(mensaje, "ESTADO_INVALIDO", null);
    }

    private static String recortar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
