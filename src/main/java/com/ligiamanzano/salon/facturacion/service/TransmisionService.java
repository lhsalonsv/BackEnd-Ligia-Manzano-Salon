package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient;
import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import com.ligiamanzano.salon.facturacion.repository.InvalidacionRepository;
import com.ligiamanzano.salon.facturacion.repository.TransmisionRepository;
import com.ligiamanzano.salon.facturacion.repository.TransmisionRepository.Pendiente;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
public class TransmisionService {

    public static final String CONTINGENCIA = "CONTINGENCIA";
    private static final String ENTIDAD = "DTE";

    public record Resultado(String estado, String selloRecibido) {}

    private final HaciendaClient hacienda;
    private final TransmisionRepository repo;
    private final InvalidacionRepository resultados;
    private final ContingenciaService contingencias;
    private final BitacoraService bitacora;
    private final JsonMapper json;
    private final TransactionTemplate tx;

    public TransmisionService(HaciendaClient hacienda, TransmisionRepository repo, InvalidacionRepository resultados,
                              ContingenciaService contingencias, BitacoraService bitacora, JsonMapper json,
                              PlatformTransactionManager transacciones) {
        this.hacienda = hacienda;
        this.repo = repo;
        this.resultados = resultados;
        this.contingencias = contingencias;
        this.bitacora = bitacora;
        this.json = json;
        this.tx = new TransactionTemplate(transacciones);
    }

    public Optional<Resultado> transmitir(int idDte) {
        if (!hacienda.conectado()) return Optional.empty();
        try {
            return tx.execute(s -> enviar(idDte));
        } catch (RuntimeException e) {
            log.error("No se pudo transmitir el DTE {}: {}", idDte, e.getMessage());
            return Optional.empty();
        }
    }

    public void transmitirOlvidados() {
        if (!hacienda.conectado()) return;
        for (int idDte : repo.olvidados()) {
            transmitir(idDte);
        }
    }

    private Optional<Resultado> enviar(int idDte) {
        Optional<Pendiente> bloqueado = repo.bloquearPendiente(idDte);
        if (bloqueado.isEmpty()) return Optional.empty();
        Pendiente d = bloqueado.get();
        if (contingencias.saltarIntento()) return Optional.of(aContingencia(d));
        Optional<RespuestaHacienda> respuesta = hacienda.recibirDte(d.ambiente(), d.tipoDte(), d.version(), d.codigoGeneracion(), d.json());
        if (respuesta.isEmpty()) {
            repo.registrarSinRespuesta(idDte, "Hacienda no respondió");
            return Optional.of(aContingencia(d));
        }
        RespuestaHacienda r = respuesta.get();
        resultados.registrarTransmision(idDte, null, "RECEPCION", r,
                json.writeValueAsString(r.observaciones() == null ? List.of() : r.observaciones()));
        resultados.resultadoDte(idDte, r);
        bitacora.registrarSinSesion(null, BitacoraService.HACIENDA, r.procesado() ? "ACEPTADO" : "RECHAZADO", ENTIDAD,
                d.numeroControl(), r.procesado()
                        ? "Hacienda aceptó el documento " + d.numeroControl()
                        : "Hacienda rechazó el documento " + d.numeroControl() + ": " + Objects.toString(r.descripcionMsg(), "sin motivo"));
        contingencias.cerrarSiAbierta();
        return Optional.of(r.procesado()
                ? new Resultado(RespuestaHacienda.PROCESADO, r.selloRecibido())
                : new Resultado(RespuestaHacienda.RECHAZADO, null));
    }

    private Resultado aContingencia(Pendiente d) {
        contingencias.pasarAContingencia(d.idDte(), d.numeroControl(), d.json());
        return new Resultado(CONTINGENCIA, null);
    }
}
