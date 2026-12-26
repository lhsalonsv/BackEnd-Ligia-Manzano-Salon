package com.ligiamanzano.salon.caja.service;

import com.ligiamanzano.salon.configuracion.entity.HorarioSalonEntity;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HoraDeCierreTest {

    //de lunes a viernes hasta las 6, el sábado hasta las 11:30 de la noche y el domingo cerrado
    private static final List<HorarioSalonEntity> HORARIOS = IntStream.rangeClosed(1, 7).mapToObj(dia -> {
        HorarioSalonEntity h = new HorarioSalonEntity();
        h.setDiaSemana((short) dia);
        h.setAbierto(dia < 7);
        if (dia < 7) {
            h.setHoraAbre(LocalTime.of(8, 0));
            h.setHoraCierra(dia == 6 ? LocalTime.of(23, 30) : LocalTime.of(18, 0));
        }
        return h;
    }).toList();

    private static void esperar(String abiertaEn, String cierre) {
        assertEquals(OffsetDateTime.parse(cierre + "-06:00").toInstant(),
                CajaService.horaDeCierre(OffsetDateTime.parse(abiertaEn + "-06:00").toInstant(), HORARIOS));
    }

    @Test
    void unaHoraDespuesDelCierreDeEseDia() {
        esperar("2026-12-23T07:45:00", "2026-12-23T19:00:00");
        esperar("2026-12-23T18:30:00", "2026-12-23T19:00:00");
        esperar("2026-12-26T08:00:00", "2026-12-27T00:30:00");
    }

    @Test
    void sinHoraDeCierreSeCierraALaMedianoche() {
        esperar("2026-12-27T09:00:00", "2026-12-28T00:00:00");
        esperar("2026-12-23T19:00:00", "2026-12-24T00:00:00");
        esperar("2026-12-23T21:15:00", "2026-12-24T00:00:00");
    }
}
