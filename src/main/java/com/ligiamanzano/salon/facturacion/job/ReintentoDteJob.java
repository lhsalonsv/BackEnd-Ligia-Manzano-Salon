package com.ligiamanzano.salon.facturacion.job;

import com.ligiamanzano.salon.facturacion.service.ContingenciaService;
import com.ligiamanzano.salon.facturacion.service.TransmisionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ReintentoDteJob {

    private final TransmisionService transmision;
    private final ContingenciaService contingencias;

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT5M")
    public void reintentar() {
        try {
            transmision.transmitirOlvidados();
            contingencias.procesar(false);
        } catch (RuntimeException e) {
            log.error("Falló el reintento de DTE: {}", e.getMessage());
        }
    }
}
