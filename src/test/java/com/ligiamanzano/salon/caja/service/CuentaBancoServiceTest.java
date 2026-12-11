package com.ligiamanzano.salon.caja.service;

import com.ligiamanzano.salon.caja.dto.CuentaBancoDTO;
import com.ligiamanzano.salon.caja.repository.CuentaBancoRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CuentaBancoServiceTest {

    CuentaBancoDTO de(String nombre) {
        return CuentaBancoService.convertirADTO(new CuentaBancoRepository.Cuenta("1101030101", nombre));
    }

    @Test
    void elNombreVaSinLaCuentaYElNumeroSoloConLosUltimosCuatro() {
        assertEquals(new CuentaBancoDTO("1101030101", "Banco Agrícola", "••••1331"), de("Banco Agrícola Cta. Cte. #0000 0000 1331"));
        assertEquals(new CuentaBancoDTO("1101030101", "Banco BAC", "••••5758"), de("Banco BAC Cta. Cte. #12345-5758"));
        assertEquals(new CuentaBancoDTO("1101030101", "Banco Cuscatlán", "••••8140"), de("Banco Cuscatlán #01830100068140"));
    }

    @Test
    void sinNumeroNoInventaUno() {
        assertEquals(new CuentaBancoDTO("1101030101", "Banco Promerica", null), de("Banco Promerica Cta. Cte."));
        assertEquals(new CuentaBancoDTO("1101030101", "Banco Azul", null), de("Banco Azul"));
    }
}
