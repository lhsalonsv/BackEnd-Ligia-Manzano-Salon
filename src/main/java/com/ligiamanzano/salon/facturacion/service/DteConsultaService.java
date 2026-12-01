package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.facturacion.dto.DocumentoDteDTO;
import com.ligiamanzano.salon.facturacion.dto.DtesDTO;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DteConsultaService {

    private static final int LETRAS_MINIMAS = 3;
    private static final int MAXIMO_BUSQUEDA = 50;

    private final DteConsultaRepository consultas;

    public DtesDTO listar(LocalDate fecha, String buscar) {
        String texto = Texto.limpio(buscar);
        LocalDate dia = null;
        List<DocumentoDteDTO> documentos;
        if (texto != null) {
            if (texto.length() < LETRAS_MINIMAS) {
                throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS",
                        Map.of("buscar", "Escribe al menos 3 letras."));
            }
            documentos = consultas.buscar(texto, MAXIMO_BUSQUEDA);
        } else {
            dia = fecha == null ? Fechas.hoy() : fecha;
            documentos = consultas.delDia(dia);
        }
        return new DtesDTO(dia, documentos, consultas.hacienda(), consultas.contingenciaAbierta().orElse(null), consultas.rechazados());
    }
}
