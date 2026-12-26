package com.ligiamanzano.salon.caja.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.caja.dto.*;
import com.ligiamanzano.salon.caja.entity.CajaEntity;
import com.ligiamanzano.salon.caja.repository.CajaConsultaRepository;
import com.ligiamanzano.salon.caja.repository.CajaRepository;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.configuracion.entity.HorarioSalonEntity;
import com.ligiamanzano.salon.configuracion.repository.FormaPagoRepository;
import com.ligiamanzano.salon.configuracion.repository.HorarioSalonRepository;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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
    private static final Duration DESPUES_DEL_CIERRE = Duration.ofHours(1);

    public record CambioElCierre() {}

    private final CajaRepository repo;
    private final CajaConsultaRepository consultas;
    private final FormaPagoRepository formasPago;
    private final HorarioSalonRepository horarios;
    private final BitacoraService bitacora;
    private final ApplicationEventPublisher eventos;

    public CajaActualDTO actual() {
        return new CajaActualDTO(
                abierta().map(c -> resumen(c.getIdCaja())).orElse(null),
                consultas.porContar().stream().map(consultas::resumen).toList());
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
        eventos.publishEvent(new CambioElCierre());
        return resumen(c.getIdCaja());
    }

    @Transactional
    public CierreCajaDTO cerrar(int idCaja, CierreCajaRequest dto) {
        CajaEntity c = repo.findById(idCaja)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la caja."));
        boolean porContar = c.porContar();
        if (!porContar && !CajaEntity.ABIERTA.equals(c.getEstado())) {
            throw new ConflictoException("La caja ya está cerrada.", "CAJA_CERRADA", null);
        }
        BigDecimal esperado = consultas.efectivoEsperado(idCaja).setScale(2);
        BigDecimal contado = dto.efectivoContado().setScale(2);
        c.setEfectivoEsperado(esperado);
        c.setEfectivoContado(contado);
        c.setDiferencia(contado.subtract(esperado));
        c.setIdUsuarioCierre(UsuarioActual.id());
        if (!porContar) c.setCerradaEn(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        c.setEstado(CajaEntity.CERRADA);
        repo.saveAndFlush(c);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("efectivoEsperado", esperado);
        datos.put("efectivoContado", contado);
        datos.put("diferencia", c.getDiferencia());
        bitacora.registrarCambios(BitacoraService.CAJA, porContar ? "CONTAR" : "CERRAR", ENTIDAD, idCaja,
                (porContar ? "Contó el efectivo de la caja que se cerró sola: esperado $" : "Cerró la caja: esperado $")
                        + esperado.toPlainString() + ", contado $" + contado.toPlainString()
                        + ", diferencia $" + c.getDiferencia().toPlainString(),
                porContar ? null : Map.of("estado", CajaEntity.ABIERTA), datos);
        return new CierreCajaDTO(idCaja, esperado, contado, c.getDiferencia(), Fechas.local(c.getCerradaEn()));
    }

    //cierra la caja si ya pasó su hora; devuelve cuándo toca volver a revisar
    @Transactional
    public Optional<Instant> cerrarSiYaEsHora() {
        CajaEntity c = repo.bloquearAbierta().orElse(null);
        if (c == null) return Optional.empty();
        Instant hora = horaDeCierre(c.getAbiertaEn(), horarios.findAllByOrderByDiaSemanaAsc());
        Instant ahora = Instant.now();
        if (ahora.isBefore(hora)) return Optional.of(hora);
        BigDecimal esperado = consultas.efectivoEsperado(c.getIdCaja()).setScale(2);
        c.setEfectivoEsperado(esperado);
        c.setCerradaEn(ahora.truncatedTo(ChronoUnit.SECONDS));
        c.setEstado(CajaEntity.CERRADA);
        repo.saveAndFlush(c);
        bitacora.registrarCambios(BitacoraService.CAJA, "CERRAR", ENTIDAD, c.getIdCaja(),
                "La caja se cerró sola: quedan $" + esperado.toPlainString() + " en efectivo por contar",
                Map.of("estado", CajaEntity.ABIERTA), Map.of("efectivoEsperado", esperado));
        return Optional.empty();
    }

    //si ese día no abre el salón, o la caja se abrió después de la hora, se cierra a la medianoche
    static Instant horaDeCierre(Instant abiertaEn, List<HorarioSalonEntity> horarios) {
        LocalDate dia = abiertaEn.atZone(Fechas.ZONA).toLocalDate();
        return horarios.stream()
                .filter(h -> h.getDiaSemana() == dia.getDayOfWeek().getValue() && h.isAbierto() && h.getHoraCierra() != null)
                .map(h -> dia.atTime(h.getHoraCierra()).atZone(Fechas.ZONA).toInstant().plus(DESPUES_DEL_CIERRE))
                .filter(abiertaEn::isBefore)
                .findFirst()
                .orElseGet(() -> dia.plusDays(1).atStartOfDay(Fechas.ZONA).toInstant());
    }

    private CajaDTO resumen(int idCaja) {
        CajaDTO c = consultas.resumen(idCaja);
        OffsetDateTime hora = Fechas.local(horaDeCierre(c.abiertaEn().toInstant(), horarios.findAllByOrderByDiaSemanaAsc()));
        return c.conCierreAutomatico(hora);
    }
}
