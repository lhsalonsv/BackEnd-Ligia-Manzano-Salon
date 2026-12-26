package com.ligiamanzano.salon.caja.job;

import com.ligiamanzano.salon.caja.service.CajaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ScheduledFuture;

@Slf4j
@Component
@ConditionalOnProperty(name = "salon.caja.cierre-automatico", matchIfMissing = true)
@RequiredArgsConstructor
public class CierreCajaJob {

    private static final Duration SI_FALLA = Duration.ofMinutes(5);

    private final CajaService cajas;
    private final TaskScheduler programador;
    private ScheduledFuture<?> siguiente;

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        programar(Instant.now());
    }

    //al abrir la caja o cambiar el horario se calcula la hora otra vez, ya guardado el cambio
    @TransactionalEventListener
    public void alCambiar(CajaService.CambioElCierre evento) {
        programar(Instant.now());
    }

    void revisar() {
        try {
            cajas.cerrarSiYaEsHora().ifPresent(this::programar);
        } catch (RuntimeException e) {
            log.error("Falló el cierre automático de la caja: {}", e.getMessage());
            programar(Instant.now().plus(SI_FALLA));
        }
    }

    //solo queda una revisión pendiente: así la base se consulta una vez y no cada pocos minutos
    private synchronized void programar(Instant hora) {
        if (siguiente != null) siguiente.cancel(false);
        siguiente = programador.schedule(this::revisar, hora);
    }
}
