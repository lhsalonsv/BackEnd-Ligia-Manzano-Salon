package com.ligiamanzano.salon;

import com.ligiamanzano.salon.caja.service.CajaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.mockito.Mockito.*;

//CajaService es simulado: no se cierra la caja que esté abierta en development
@SpringBootTest(properties = "salon.caja.cierre-automatico=true")
class CierreCajaJobIT {

    @MockitoBean CajaService cajas;
    @Autowired ApplicationEventPublisher eventos;
    @Autowired PlatformTransactionManager transacciones;

    @Test
    void revisaAlAbrirLaCajaSoloSiSeGuardo() {
        clearInvocations(cajas);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        tx.executeWithoutResult(s -> {
            eventos.publishEvent(new CajaService.CambioElCierre());
            s.setRollbackOnly();
        });
        verify(cajas, after(500).never()).cerrarSiYaEsHora();
        tx.executeWithoutResult(s -> eventos.publishEvent(new CajaService.CambioElCierre()));
        verify(cajas, timeout(5000)).cerrarSiYaEsHora();
    }
}
