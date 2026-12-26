package com.ligiamanzano.salon.caja.job;

import com.ligiamanzano.salon.caja.service.CajaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ScheduledFuture;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CierreCajaJobTest {

    CajaService cajas = mock(CajaService.class);
    TaskScheduler programador = mock(TaskScheduler.class);
    ScheduledFuture<?> tarea = mock(ScheduledFuture.class);
    CierreCajaJob job = new CierreCajaJob(cajas, programador);

    @BeforeEach
    void preparar() {
        doReturn(tarea).when(programador).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void sinCajaAbiertaNoQuedaNadaProgramado() {
        when(cajas.cerrarSiYaEsHora()).thenReturn(Optional.empty());
        job.revisar();
        verifyNoInteractions(programador);
    }

    @Test
    void conCajaAbiertaVuelveALaHoraDelCierre() {
        Instant hora = Instant.now().plusSeconds(3600);
        when(cajas.cerrarSiYaEsHora()).thenReturn(Optional.of(hora));
        job.revisar();
        verify(programador).schedule(any(Runnable.class), eq(hora));
    }

    @Test
    void siLaBaseFallaVuelveAIntentar() {
        when(cajas.cerrarSiYaEsHora()).thenThrow(new IllegalStateException("sin conexión"));
        job.revisar();
        ArgumentCaptor<Instant> cuando = ArgumentCaptor.forClass(Instant.class);
        verify(programador).schedule(any(Runnable.class), cuando.capture());
        assertTrue(cuando.getValue().isAfter(Instant.now().plusSeconds(240)));
    }

    @Test
    void alAbrirLaCajaSeReemplazaLaRevisionAnterior() {
        job.alArrancar();
        job.alCambiar(new CajaService.CambioElCierre());
        verify(tarea).cancel(false);
        verify(programador, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }
}
