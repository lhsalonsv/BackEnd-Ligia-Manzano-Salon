package com.ligiamanzano.salon.reportes.service;

import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.reportes.dto.*;
import com.ligiamanzano.salon.reportes.repository.ReporteVentasRepository;
import com.ligiamanzano.salon.reportes.repository.ReporteVentasRepository.Totales;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReporteService {

    private static final long DIAS_MAX = 366;
    private static final int MAS_VENDIDOS = 5;

    private final ReporteVentasRepository repo;

    public ReporteVentasDTO ventas(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) {
            throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS",
                    Map.of("hasta", "Tiene que ser igual o después de la fecha inicial."));
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > DIAS_MAX) {
            throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS",
                    Map.of("hasta", "El rango no puede pasar de 366 días."));
        }
        Totales t = repo.totales(desde, hasta);
        BigDecimal vendido = t.servicios().add(t.productos());
        BigDecimal ticket = t.numeroVentas() == 0 ? BigDecimal.ZERO.setScale(2)
                : vendido.divide(BigDecimal.valueOf(t.numeroVentas()), 2, RoundingMode.HALF_UP);
        LocalDate desdeAnterior = desde.minusMonths(1);
        LocalDate hastaAnterior = hasta.minusMonths(1);
        Totales anterior = repo.totales(desdeAnterior, hastaAnterior);
        return new ReporteVentasDTO(
                desde,
                hasta,
                vendido.subtract(t.reembolsos()),
                t.servicios(),
                t.productos(),
                t.reembolsos(),
                t.ganancia(),
                t.numeroVentas(),
                ticket,
                new ComparacionDTO(desdeAnterior, hastaAnterior, anterior.servicios().add(anterior.productos()).subtract(anterior.reembolsos())),
                repo.porDia(desde, hasta),
                repo.formasPago(desde, hasta),
                repo.porPersona(desde, hasta),
                new MasVendidosDTO(repo.masVendidos(true, desde, hasta, MAS_VENDIDOS), repo.masVendidos(false, desde, hasta, MAS_VENDIDOS)));
    }
}
