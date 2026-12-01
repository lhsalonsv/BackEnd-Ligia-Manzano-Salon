package com.ligiamanzano.salon.caja.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.caja.dto.*;
import com.ligiamanzano.salon.caja.entity.CajaEntity;
import com.ligiamanzano.salon.caja.repository.CajaConsultaRepository;
import com.ligiamanzano.salon.caja.repository.CajaRepository;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.configuracion.repository.FormaPagoRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CajaService {

    private static final String ENTIDAD = "CAJA";

    private final CajaRepository repo;
    private final CajaConsultaRepository consultas;
    private final FormaPagoRepository formasPago;
    private final BitacoraService bitacora;

    public CajaActualDTO actual() {
        return new CajaActualDTO(abierta().map(c -> consultas.resumen(c.getIdCaja())).orElse(null));
    }

    public Optional<CajaEntity> abierta() {
        return repo.findFirstByEstado(CajaEntity.ABIERTA);
    }

    public List<FormaPagoActivaDTO> formasPago() {
        return formasPago.findAllByActivoTrueOrderByIdFormaPagoAsc().stream()
                .map(f -> new FormaPagoActivaDTO(f.getIdFormaPago(), f.getNombre(), f.getCodFormaPagoMh(), f.isPideReferencia()))
                .toList();
    }

    @Transactional
    public CajaDTO abrir(AperturaCajaRequest dto) {
        abierta().ifPresent(otra -> {
            throw new ConflictoException("Ya hay una caja abierta: ciérrela antes de abrir otra.", "CAJA_ABIERTA", null,
                    Map.of("idCajaAbierta", otra.getIdCaja()));
        });
        CajaEntity c = new CajaEntity();
        c.setIdUsuarioApertura(UsuarioActual.id());
        c.setFondoInicial(dto.fondoInicial().setScale(2));
        c.setEstado(CajaEntity.ABIERTA);
        repo.saveAndFlush(c);
        bitacora.registrarCambios(BitacoraService.CAJA, "ABRIR", ENTIDAD, c.getIdCaja(),
                "Abrió la caja con un fondo de $" + c.getFondoInicial().toPlainString(),
                null, Map.of("fondoInicial", c.getFondoInicial()));
        return consultas.resumen(c.getIdCaja());
    }

    @Transactional
    public CierreCajaDTO cerrar(int idCaja, CierreCajaRequest dto) {
        CajaEntity c = repo.findById(idCaja)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la caja."));
        if (!CajaEntity.ABIERTA.equals(c.getEstado())) {
            throw new ConflictoException("La caja ya está cerrada.", "CAJA_CERRADA", null);
        }
        BigDecimal esperado = consultas.efectivoEsperado(idCaja).setScale(2);
        BigDecimal contado = dto.efectivoContado().setScale(2);
        c.setEfectivoEsperado(esperado);
        c.setEfectivoContado(contado);
        c.setDiferencia(contado.subtract(esperado));
        c.setIdUsuarioCierre(UsuarioActual.id());
        c.setCerradaEn(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        c.setEstado(CajaEntity.CERRADA);
        repo.saveAndFlush(c);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("efectivoEsperado", esperado);
        datos.put("efectivoContado", contado);
        datos.put("diferencia", c.getDiferencia());
        bitacora.registrarCambios(BitacoraService.CAJA, "CERRAR", ENTIDAD, idCaja,
                "Cerró la caja: esperado $" + esperado.toPlainString() + ", contado $" + contado.toPlainString()
                        + ", diferencia $" + c.getDiferencia().toPlainString(),
                Map.of("estado", CajaEntity.ABIERTA), datos);
        return new CierreCajaDTO(idCaja, esperado, contado, c.getDiferencia(), Fechas.local(c.getCerradaEn()));
    }
}
