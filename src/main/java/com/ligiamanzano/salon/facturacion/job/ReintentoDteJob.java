package com.ligiamanzano.salon.facturacion.job;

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

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT5M")
    public void reintentar() {
        try {
            int procesados = transmision.reintentarPendientes();
            if (procesados > 0) log.info("Reintento de DTE: {} con respuesta de Hacienda", procesados);
        } catch (RuntimeException e) {
            log.error("Falló el reintento de DTE: {}", e.getMessage());
        }
    }
}
