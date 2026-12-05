package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.facturacion.firma.FirmadorDte;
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

    private static final String ENTIDAD = "DTE";

    private final HaciendaClient hacienda;
    private final FirmadorDte firmador;
    private final TransmisionRepository repo;
    private final InvalidacionRepository resultados;
    private final BitacoraService bitacora;
    private final JsonMapper json;
    private final TransactionTemplate tx;

    public TransmisionService(HaciendaClient hacienda, FirmadorDte firmador, TransmisionRepository repo,
                              InvalidacionRepository resultados, BitacoraService bitacora, JsonMapper json,
                              PlatformTransactionManager transacciones) {
        this.hacienda = hacienda;
        this.firmador = firmador;
        this.repo = repo;
        this.resultados = resultados;
        this.bitacora = bitacora;
        this.json = json;
        this.tx = new TransactionTemplate(transacciones);
    }

    public Optional<RespuestaHacienda> transmitir(int idDte) {
        if (!hacienda.conectado()) return Optional.empty();
        try {
            return tx.execute(s -> enviar(idDte));
        } catch (RuntimeException e) {
            log.error("No se pudo transmitir el DTE {}: {}", idDte, e.getMessage());
            return Optional.empty();
        }
    }

    public int reintentarPendientes() {
        if (!hacienda.conectado()) return 0;
        int procesados = 0;
        for (int idDte : repo.porReintentar()) {
            if (transmitir(idDte).isPresent()) procesados++;
        }
        return procesados;
    }

    private Optional<RespuestaHacienda> enviar(int idDte) {
        Optional<Pendiente> bloqueado = repo.bloquearPendiente(idDte);
        if (bloqueado.isEmpty()) return Optional.empty();
        Pendiente d = bloqueado.get();
        String servicio = "RECEPCION";
        Optional<RespuestaHacienda> respuesta = Optional.empty();
        if (repo.yaSeIntento(idDte)) {
            respuesta = hacienda.consultar(d.ambiente(), d.tipoDte(), d.codigoGeneracion())
                    .filter(RespuestaHacienda::procesado)
                    .map(r -> conFirma(r, firmador.firmar(d.json())));
            if (respuesta.isPresent()) servicio = "CONSULTA";
        }
        if (respuesta.isEmpty()) {
            respuesta = hacienda.recibirDte(d.ambiente(), d.tipoDte(), d.version(), d.codigoGeneracion(), d.json());
        }
        if (respuesta.isEmpty()) {
            repo.registrarSinRespuesta(idDte, "Hacienda no respondió");
            return Optional.empty();
        }
        RespuestaHacienda r = respuesta.get();
        resultados.registrarTransmision(idDte, null, servicio, r,
                json.writeValueAsString(r.observaciones() == null ? List.of() : r.observaciones()));
        resultados.resultadoDte(idDte, r);
        bitacora.registrarSinSesion(null, BitacoraService.HACIENDA, r.procesado() ? "ACEPTADO" : "RECHAZADO", ENTIDAD,
                d.numeroControl(), r.procesado()
                        ? "Hacienda aceptó el documento " + d.numeroControl()
                        : "Hacienda rechazó el documento " + d.numeroControl() + ": " + Objects.toString(r.descripcionMsg(), "sin motivo"));
        return respuesta;
    }

    private static RespuestaHacienda conFirma(RespuestaHacienda r, String firmado) {
        return new RespuestaHacienda(r.httpStatus(), r.estado(), r.selloRecibido(), r.fhProcesamiento(), r.clasificaMsg(),
                r.codigoMsg(), r.descripcionMsg(), r.observaciones(), firmado);
    }
}
