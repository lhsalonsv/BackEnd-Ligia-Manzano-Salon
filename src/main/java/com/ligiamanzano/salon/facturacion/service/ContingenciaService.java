package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.facturacion.dto.ContingenciaAbiertaDTO;
import com.ligiamanzano.salon.facturacion.dto.EstadoHaciendaDTO;
import com.ligiamanzano.salon.facturacion.dto.HaciendaDTO;
import com.ligiamanzano.salon.facturacion.firma.FirmadorDte;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient.RespuestaEvento;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient.RespuestaLote;
import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import com.ligiamanzano.salon.facturacion.repository.DteEmisionRepository.Emisor;
import com.ligiamanzano.salon.facturacion.repository.EventoContingenciaRepository;
import com.ligiamanzano.salon.facturacion.repository.EventoContingenciaRepository.Contingencia;
import com.ligiamanzano.salon.facturacion.repository.EventoContingenciaRepository.Documento;
import com.ligiamanzano.salon.facturacion.repository.EventoContingenciaRepository.LoteEnviado;
import com.ligiamanzano.salon.facturacion.repository.EventoContingenciaRepository.Responsable;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class ContingenciaService {

    public static final Duration CADA = Duration.ofMinutes(5);
    private static final String ENTIDAD = "DTE";
    private static final int VERSION_EVENTO = 4;
    private static final int NOMBRE_MAX = 100;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final HaciendaClient hacienda;
    private final FirmadorDte firmador;
    private final EventoContingenciaRepository repo;
    private final InvalidacionRepository resultados;
    private final DteService dtes;
    private final DteConsultaRepository consultas;
    private final BitacoraService bitacora;
    private final JsonMapper json;
    private final TransactionTemplate tx;
    private volatile OffsetDateTime ultimaRevision;

    public ContingenciaService(HaciendaClient hacienda, FirmadorDte firmador, EventoContingenciaRepository repo,
                               InvalidacionRepository resultados, DteService dtes, DteConsultaRepository consultas,
                               BitacoraService bitacora, JsonMapper json, PlatformTransactionManager transacciones) {
        this.hacienda = hacienda;
        this.firmador = firmador;
        this.repo = repo;
        this.resultados = resultados;
        this.dtes = dtes;
        this.consultas = consultas;
        this.bitacora = bitacora;
        this.json = json;
        this.tx = new TransactionTemplate(transacciones);
    }

    public boolean saltarIntento() {
        return repo.ultimoIntentoFallidoReciente();
    }

    public void pasarAContingencia(int idDte, String numeroControl, String jsonDte) {
        int idContingencia = repo.abierta().orElseGet(this::abrir);
        repo.pasarAContingencia(idDte, idContingencia, EventoContingenciaRepository.SIN_SISTEMA_DE_HACIENDA, conOperacion(jsonDte, true));
        bitacora.registrarSinSesion(null, BitacoraService.HACIENDA, "CONTINGENCIA", ENTIDAD, numeroControl,
                "El documento " + numeroControl + " quedó en contingencia: Hacienda no respondió");
    }

    public String alEnvioNormal(int idDte, String jsonDte) {
        String normal = conOperacion(jsonDte, false);
        repo.volverAEnvioNormal(idDte, normal);
        return normal;
    }

    public static boolean enContingencia(JsonNode documento) {
        JsonNode identificacion = documento == null ? null : documento.get("identificacion");
        return identificacion != null && identificacion.path("tipoModelo").asInt() == 2;
    }

    public void cerrarSiAbierta() {
        repo.abierta().ifPresent(id -> {
            OffsetDateTime ahora = ahora();
            repo.cerrar(id, ahora.toLocalDate(), ahora.toLocalTime());
        });
    }

    public EstadoHaciendaDTO estado() {
        Optional<ContingenciaAbiertaDTO> c = consultas.contingenciaAbierta();
        HaciendaDTO h = consultas.hacienda();
        if (c.isPresent() && hacienda.conectado()) {
            OffsetDateTime base = ultimaRevision == null ? ahora() : ultimaRevision;
            h = new HaciendaDTO(h.enLinea(), h.ultimoIntento(), base.plus(CADA));
        }
        return new EstadoHaciendaDTO(h, c.orElse(null));
    }

    public EstadoHaciendaDTO reintentar() {
        procesar(true);
        return estado();
    }

    public void procesar(boolean manual) {
        if (!hacienda.conectado()) return;
        ultimaRevision = ahora();
        for (LoteEnviado l : repo.lotesPorConsultar()) {
            ejecutar(() -> consultarLote(l));
        }
        Optional<Integer> abierta = tx.execute(s -> repo.abierta());
        if (abierta != null && abierta.isPresent()) {
            //La contingencia se cierra solo cuando Hacienda vuelve a responder; después van el evento y luego los lotes
            if (!hacienda.enLinea(dtes.emisorParaFacturar().ambiente())) return;
            ejecutar(this::cerrarSiAbierta);
        }
        for (int id : repo.porEnviarEvento(manual)) {
            ejecutar(() -> enviarEvento(id));
        }
        for (int id : repo.porEnviarLote()) {
            ejecutar(() -> enviarLote(id));
        }
    }

    private void ejecutar(Runnable paso) {
        try {
            tx.executeWithoutResult(s -> paso.run());
        } catch (RuntimeException e) {
            log.error("Contingencia: {}", e.getMessage());
        }
    }

    private int abrir() {
        Emisor e = dtes.emisorParaFacturar();
        OffsetDateTime ahora = ahora();
        Responsable r = UsuarioActual.buscar().flatMap(consultas::responsable)
                .map(x -> new Responsable(x.nombre(), x.tipoDocumento(), x.numDocumento()))
                .or(repo::responsableDeRecepcion)
                .orElseGet(() -> new Responsable(recortar(e.nombre()), "36", e.nit()));
        return repo.crear(e.idEmisor(), UUID.randomUUID(), ahora.toLocalDate(), ahora.toLocalTime(),
                EventoContingenciaRepository.SIN_SISTEMA_DE_HACIENDA, new Responsable(recortar(r.nombre()), r.tipoDocumento(), r.numDocumento()));
    }

    private void enviarEvento(int idContingencia) {
        Optional<Contingencia> bloqueada = repo.bloquear(idContingencia);
        if (bloqueada.isEmpty()) return;
        Contingencia c = bloqueada.get();
        Emisor e = dtes.emisorParaFacturar();
        List<Documento> pendientes = new ArrayList<>();
        for (Documento d : repo.documentos(idContingencia, false)) {
            Optional<RespuestaHacienda> ya = hacienda.consultar(d.ambiente(), d.tipoDte(), d.codigoGeneracion())
                    .filter(RespuestaHacienda::procesado);
            if (ya.isPresent()) {
                String original = conOperacion(d.json(), false);
                repo.volverAEnvioNormal(d.idDte(), original);
                guardarResultado(d, "CONSULTA", conFirma(ya.get(), firmador.firmar(original)));
            } else {
                pendientes.add(d);
            }
        }
        if (pendientes.isEmpty()) return;
        String codigo = c.codigoGeneracion();
        if ("RECHAZADO".equals(c.estado())) {
            UUID nuevo = UUID.randomUUID();
            repo.nuevoCodigo(idContingencia, nuevo);
            codigo = nuevo.toString().toUpperCase(Locale.ROOT);
        }
        OffsetDateTime ahora = ahora();
        String jsonEvento = json.writeValueAsString(evento(c, e, codigo, ahora, pendientes));
        Optional<RespuestaEvento> respuesta = hacienda.contingencia(e.ambiente(), jsonEvento);
        if (respuesta.isEmpty()) {
            repo.eventoSinRespuesta(idContingencia);
            return;
        }
        RespuestaEvento r = respuesta.get();
        repo.resultadoEvento(idContingencia, ahora.toLocalDate(), ahora.toLocalTime(), jsonEvento, r,
                json.writeValueAsString(r.observaciones() == null ? List.of() : r.observaciones()));
        bitacora.registrarSinSesion(null, BitacoraService.HACIENDA, "CONTINGENCIA", "CONTINGENCIA", idContingencia,
                (r.recibido() ? "Hacienda recibió" : "Hacienda rechazó") + " el evento de contingencia con " + pendientes.size()
                        + (pendientes.size() == 1 ? " documento" : " documentos")
                        + (r.recibido() ? "" : ": " + Objects.toString(r.mensaje(), "sin motivo")));
    }

    Map<String, Object> evento(Contingencia c, Emisor e, String codigo, OffsetDateTime ahora, List<Documento> documentos) {
        Map<String, Object> identificacion = new LinkedHashMap<>();
        identificacion.put("version", VERSION_EVENTO);
        identificacion.put("ambiente", e.ambiente());
        identificacion.put("codigoGeneracion", codigo);
        identificacion.put("fTransmision", ahora.toLocalDate().toString());
        identificacion.put("hTransmision", ahora.toLocalTime().format(HORA));

        Map<String, Object> emisor = new LinkedHashMap<>();
        emisor.put("nit", e.nit());
        emisor.put("nombre", e.nombre());
        emisor.put("nombreResponsable", c.responsable().nombre());
        emisor.put("tipoDocResponsable", c.responsable().tipoDocumento());
        emisor.put("numeroDocResponsable", c.responsable().numDocumento());
        emisor.put("tipoEstablecimiento", e.tipoEstablecimiento());
        emisor.put("codEstableMH", e.codEstableMh());
        emisor.put("codPuntoVentaMH", e.codPuntoVentaMh());
        emisor.put("telefono", e.telefono());
        emisor.put("correo", e.correo());

        List<Map<String, Object>> detalle = new ArrayList<>();
        for (int i = 0; i < documentos.size(); i++) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("noItem", i + 1);
            d.put("tipoDoc", documentos.get(i).tipoDte());
            d.put("codigoGeneracion", documentos.get(i).codigoGeneracion());
            detalle.add(d);
        }

        Map<String, Object> motivo = new LinkedHashMap<>();
        motivo.put("fInicio", c.fInicio().toString());
        motivo.put("fFin", c.fFin().toString());
        motivo.put("hInicio", c.hInicio().format(HORA));
        motivo.put("hFin", c.hFin().format(HORA));
        motivo.put("tipoContingencia", (int) c.tipoContingencia());
        motivo.put("motivoContingencia", c.motivo());

        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("identificacion", identificacion);
        evento.put("emisor", emisor);
        evento.put("detalleDTE", detalle);
        evento.put("motivo", motivo);
        return evento;
    }

    private void enviarLote(int idContingencia) {
        if (repo.bloquear(idContingencia).isEmpty()) return;
        Map<String, List<Documento>> grupos = new LinkedHashMap<>();
        for (Documento d : repo.documentos(idContingencia, true)) {
            grupos.computeIfAbsent(d.ambiente() + "|" + d.version(), k -> new ArrayList<>()).add(d);
        }
        for (List<Documento> grupo : grupos.values()) {
            String ambiente = grupo.get(0).ambiente();
            String idEnvio = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
            List<String> firmados = grupo.stream().map(d -> firmador.firmar(d.json())).toList();
            Optional<RespuestaLote> r = hacienda.lote(ambiente, grupo.get(0).version(), idEnvio, firmados);
            for (int i = 0; i < grupo.size(); i++) {
                Documento d = grupo.get(i);
                repo.registrarLote(d.idDte(), idEnvio, r.filter(RespuestaLote::recibido).map(RespuestaLote::codigoLote).orElse(null),
                        r.map(RespuestaLote::httpStatus).orElse(null), r.map(RespuestaLote::estado).orElse(null),
                        r.map(RespuestaLote::descripcionMsg).orElse(null), firmados.get(i));
            }
        }
    }

    private void consultarLote(LoteEnviado l) {
        Optional<Map<String, RespuestaHacienda>> resultado = hacienda.consultarLote(l.ambiente(), l.codigoLote());
        if (resultado.isEmpty()) return;
        for (Documento d : repo.documentosDelLote(l.codigoLote())) {
            RespuestaHacienda r = resultado.get().get(d.codigoGeneracion());
            if (r != null) guardarResultado(d, "CONSULTA", r);
        }
    }

    private void guardarResultado(Documento d, String servicio, RespuestaHacienda r) {
        resultados.registrarTransmision(d.idDte(), null, servicio, r,
                json.writeValueAsString(r.observaciones() == null ? List.of() : r.observaciones()));
        resultados.resultadoDte(d.idDte(), r);
        bitacora.registrarSinSesion(null, BitacoraService.HACIENDA, r.procesado() ? "ACEPTADO" : "RECHAZADO", ENTIDAD,
                d.numeroControl(), r.procesado()
                        ? "Hacienda aceptó el documento " + d.numeroControl()
                        : "Hacienda rechazó el documento " + d.numeroControl() + ": " + Objects.toString(r.descripcionMsg(), "sin motivo"));
    }

    String conOperacion(String jsonDte, boolean contingencia) {
        JsonNode raiz = json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(jsonDte);
        ObjectNode identificacion = (ObjectNode) raiz.get("identificacion");
        identificacion.put("tipoModelo", contingencia ? 2 : 1);
        identificacion.put("tipoOperacion", contingencia ? 2 : 1);
        if (contingencia) {
            identificacion.put("tipoContingencia", (int) EventoContingenciaRepository.SIN_SISTEMA_DE_HACIENDA);
        } else {
            identificacion.putNull("tipoContingencia");
        }
        identificacion.putNull("motivoContin");
        return json.writeValueAsString(raiz);
    }

    private static RespuestaHacienda conFirma(RespuestaHacienda r, String firmado) {
        return new RespuestaHacienda(r.httpStatus(), r.estado(), r.selloRecibido(), r.fhProcesamiento(), r.clasificaMsg(),
                r.codigoMsg(), r.descripcionMsg(), r.observaciones(), firmado);
    }

    private static OffsetDateTime ahora() {
        OffsetDateTime t = Fechas.local(Instant.now());
        return t.withNano(0).truncatedTo(ChronoUnit.SECONDS);
    }

    private static String recortar(String texto) {
        return texto == null || texto.length() <= NOMBRE_MAX ? texto : texto.substring(0, NOMBRE_MAX);
    }
}
