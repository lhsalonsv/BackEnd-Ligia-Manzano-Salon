package com.ligiamanzano.salon.planilla.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.configuracion.service.EmisorService;
import com.ligiamanzano.salon.planilla.dto.PagoPrestacionRequest;
import com.ligiamanzano.salon.planilla.dto.PrestacionFilaDTO;
import com.ligiamanzano.salon.planilla.dto.PrestacionesDTO;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Empleado;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Pagada;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Prestacion;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PrestacionService {

    public static final String AGUINALDO = "AGUINALDO";
    public static final String QUINCENA_25 = "QUINCENA_25";

    private static final String CALCULADA = "CALCULADA";
    private static final String PAGADA = "PAGADA";
    private static final BigDecimal CERO = new BigDecimal("0.00");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PlanillaConsultaRepository repo;
    private final EmisorService emisor;
    private final BitacoraService bitacora;

    record FechasPago(LocalDate corte, LocalDate pagoDesde, LocalDate pagoHasta) {}

    private record Fila(PrestacionFilaDTO dto, Prestacion calculo) {}

    @Transactional(readOnly = true)
    public PrestacionesDTO consultar(String tipo, Integer anio) {
        exigir(tipo, anio);
        return vista(tipo, anio, filas(tipo, anio));
    }

    @Transactional
    public PrestacionesDTO pagar(PagoPrestacionRequest r) {
        exigir(r.tipo(), r.anio());
        FechasPago fechas = fechas(r.tipo(), r.anio());
        if (r.fechaPago().isBefore(fechas.pagoDesde()) || r.fechaPago().isAfter(Fechas.hoy())) {
            throw new OperacionInvalidaException("Revise la fecha de pago.", "DATOS_INVALIDOS",
                    Map.of("fechaPago", "Desde el " + fechas.pagoDesde().format(DIA) + " y no después de hoy."));
        }
        repo.bloquearPrestacion(r.tipo(), r.anio());
        List<Fila> filas = filas(r.tipo(), r.anio());
        List<Fila> faltan = filas.stream().filter(f -> f.dto().aplica() && CALCULADA.equals(f.dto().estado())).toList();
        if (faltan.isEmpty()) throw new ConflictoException("Ya está marcada como pagada.", "PRESTACION_PAGADA", null);
        if (vista(r.tipo(), r.anio(), filas).totalPendiente().compareTo(r.total()) != 0) {
            throw new ConflictoException("Los montos cambiaron mientras los revisaba. Revíselos y márquelos otra vez.", "PRESTACION_CAMBIO", null);
        }
        int idUsuario = UsuarioActual.id();
        BigDecimal pagado = CERO;
        for (Fila f : faltan) {
            Prestacion c = f.calculo();
            boolean exentoRenta = QUINCENA_25.equals(r.tipo()) || c.monto().compareTo(CalculoDescuentosLey.AGUINALDO_EXENTO) <= 0;
            repo.insertarPrestacion(f.dto().idEmpleado(), r.tipo(), r.anio(), c.periodoDesde(), c.periodoHasta(), c.diasComputados(),
                    f.dto().sueldoBaseMensual(), c.factor(), c.monto(), exentoRenta, r.fechaPago(), idUsuario);
            pagado = pagado.add(c.monto());
        }
        bitacora.registrar(BitacoraService.PLANILLA, "PAGAR_PRESTACION", "tb_prestaciones", r.tipo() + "/" + r.anio(),
                "Marcó como pagado " + (AGUINALDO.equals(r.tipo()) ? "el aguinaldo " : "la Quincena 25 ") + "de " + r.anio() + " el "
                        + r.fechaPago().format(DIA) + ": " + faltan.size() + " personas, $" + pagado);
        return vista(r.tipo(), r.anio(), filas(r.tipo(), r.anio()));
    }

    private List<Fila> filas(String tipo, int anio) {
        FechasPago fechas = fechas(tipo, anio);
        Map<Integer, Pagada> pagadas = repo.pagadas(tipo, anio).stream()
                .collect(Collectors.toMap(Pagada::idEmpleado, Function.identity(), (a, b) -> a));
        List<Fila> filas = new ArrayList<>();
        for (Empleado e : repo.empleadosTodos()) {
            Pagada pagada = pagadas.get(e.idEmpleado());
            boolean sigue = e.fechaBaja() == null || e.fechaBaja().isAfter(fechas.corte());
            if (pagada == null && !(e.sueldoBaseMensual().signum() > 0 && sigue)) continue;
            Prestacion c = AGUINALDO.equals(tipo)
                    ? CalculoDescuentosLey.aguinaldo(e.fechaIngreso(), e.sueldoBaseMensual(), anio)
                    : CalculoDescuentosLey.quincena25(e.fechaIngreso(), e.sueldoBaseMensual(), anio);
            if (pagada != null) {
                filas.add(new Fila(new PrestacionFilaDTO(e.idEmpleado(), e.nombre(), e.puesto(), e.fechaIngreso(), pagada.salarioBaseMensual(),
                        pagada.diasComputados(), factor(pagada.factor()), c != null && c.completo(), pagada.monto(), true, PAGADA,
                        pagada.fechaPago()), c));
                continue;
            }
            if (c == null && e.fechaIngreso().isAfter(fechas.corte())) continue;
            filas.add(new Fila(new PrestacionFilaDTO(e.idEmpleado(), e.nombre(), e.puesto(), e.fechaIngreso(), e.sueldoBaseMensual(),
                    c == null ? 0 : c.diasComputados(), c == null ? BigDecimal.ZERO : factor(c.factor()), c != null && c.completo(),
                    c == null ? CERO : c.monto(), c != null, CALCULADA, null), c));
        }
        filas.sort(Comparator.comparing((Fila f) -> f.dto().nombre(), PlanillaService.collator()).thenComparing(f -> f.dto().idEmpleado()));
        return filas;
    }

    private PrestacionesDTO vista(String tipo, int anio, List<Fila> filas) {
        FechasPago fechas = fechas(tipo, anio);
        List<PrestacionFilaDTO> empleados = filas.stream().map(Fila::dto).toList();
        BigDecimal total = empleados.stream().map(PrestacionFilaDTO::monto).reduce(CERO, BigDecimal::add);
        BigDecimal pendiente = empleados.stream().filter(e -> CALCULADA.equals(e.estado())).map(PrestacionFilaDTO::monto)
                .reduce(CERO, BigDecimal::add);
        return new PrestacionesDTO(tipo, anio, fechas.corte(), fechas.pagoDesde(), fechas.pagoHasta(), emisor.encabezado(), empleados,
                total, pendiente);
    }

    static FechasPago fechas(String tipo, int anio) {
        return AGUINALDO.equals(tipo)
                ? new FechasPago(LocalDate.of(anio, 12, 12), LocalDate.of(anio, 12, 12), LocalDate.of(anio, 12, 20))
                : new FechasPago(LocalDate.of(anio, 1, 14), LocalDate.of(anio, 1, 15), LocalDate.of(anio, 1, 25));
    }

    private static BigDecimal factor(BigDecimal factor) {
        BigDecimal sinCeros = factor.stripTrailingZeros();
        return sinCeros.scale() < 0 ? sinCeros.setScale(0) : sinCeros;
    }

    private static void exigir(String tipo, Integer anio) {
        if (!AGUINALDO.equals(tipo) && !QUINCENA_25.equals(tipo)) {
            throw new OperacionInvalidaException("Revise el tipo.", "DATOS_INVALIDOS", Map.of("tipo", "Elija AGUINALDO o QUINCENA_25."));
        }
        if (anio == null || anio < 2000 || anio > Fechas.hoy().getYear() + 1) {
            throw new OperacionInvalidaException("Revise el año.", "DATOS_INVALIDOS", Map.of("anio", "Escriba un año válido."));
        }
    }
}
