package com.ligiamanzano.salon.planilla.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.configuracion.service.EmisorService;
import com.ligiamanzano.salon.configuracion.service.ParametroService;
import com.ligiamanzano.salon.planilla.dto.AjustePlanillaDTO;
import com.ligiamanzano.salon.planilla.dto.AjustePlanillaRequest;
import com.ligiamanzano.salon.planilla.dto.ComisionMovimientoDTO;
import com.ligiamanzano.salon.planilla.dto.FilaPlanillaDTO;
import com.ligiamanzano.salon.planilla.dto.QuincenaPlanillaDTO;
import com.ligiamanzano.salon.planilla.dto.RevisionPlanillaDTO;
import com.ligiamanzano.salon.planilla.dto.TotalesPlanillaDTO;
import com.ligiamanzano.salon.planilla.entity.ComisionEntity;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Comision;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Detalle;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Empleado;
import com.ligiamanzano.salon.planilla.repository.PlanillaConsultaRepository.Planilla;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Ajuste;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Linea;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Reglas;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PlanillaService {

    private static final String ENTIDAD = "tb_planillas";
    private static final int LARGO_MOTIVO = 150;
    private static final BigDecimal CERO = new BigDecimal("0.00");

    private final PlanillaConsultaRepository repo;
    private final ParametroService parametros;
    private final EmisorService emisor;
    private final BitacoraService bitacora;

    private record Calculo(List<FilaPlanillaDTO> filas, List<Integer> comisiones) {}

    @Transactional(readOnly = true)
    public QuincenaPlanillaDTO quincena(LocalDate pedida) {
        LocalDate porCerrar = porCerrar();
        LocalDate hoy = Fechas.hoy();
        LocalDate inicio = pedida != null ? pedida
                : porCerrar != null && !porCerrar.isAfter(hoy) ? porCerrar : CalculoDescuentosLey.inicioDeQuincena(hoy);
        exigirInicio(inicio);
        return vista(inicio, porCerrar);
    }

    @Transactional(readOnly = true)
    public List<ComisionMovimientoDTO> comisiones(LocalDate inicio, int idEmpleado) {
        exigirInicio(inicio);
        LocalDate fin = CalculoDescuentosLey.finDeQuincena(inicio);
        Optional<Planilla> planilla = repo.planilla(inicio);
        List<Comision> todas = planilla.filter(Planilla::cerrada)
                .map(p -> repo.comisionesDe(p.idPlanilla()))
                .orElseGet(() -> pendientes(inicio, fin, porCerrar()));
        return todas.stream()
                .filter(c -> c.idEmpleado() == idEmpleado)
                .map(PlanillaService::convertirADTO)
                .toList();
    }

    @Transactional
    public QuincenaPlanillaDTO ajustar(LocalDate inicio, int idEmpleado, AjustePlanillaRequest request) {
        exigirInicio(inicio);
        Ajuste nuevo = validarAjuste(request);
        Optional<Planilla> existente = repo.planilla(inicio);
        if (existente.filter(Planilla::cerrada).isPresent()) throw cerrada();
        Empleado empleado = repo.empleados().stream().filter(e -> e.idEmpleado() == idEmpleado).findFirst()
                .orElseThrow(() -> new OperacionInvalidaException("Esa persona no está en la planilla.", "DATOS_INVALIDOS",
                        Map.of("idEmpleado", "No existe.")));
        int idPlanilla = repo.crearAbierta(inicio, CalculoDescuentosLey.finDeQuincena(inicio));
        Ajuste anterior = repo.ajustes(idPlanilla).get(idEmpleado);
        if (vacio(nuevo)) repo.borrarAjuste(idPlanilla, idEmpleado);
        else repo.guardarAjuste(idPlanilla, idEmpleado, nuevo, UsuarioActual.id());
        bitacora.registrarCambios(BitacoraService.PLANILLA, "AJUSTAR", ENTIDAD, idPlanilla,
                "Ajustó la quincena del " + inicio + " de " + empleado.nombre(), datos(anterior), datos(vacio(nuevo) ? null : nuevo));
        return vista(inicio, porCerrar());
    }

    @Transactional
    public QuincenaPlanillaDTO cerrar(LocalDate inicio, BigDecimal totalLiquido) {
        exigirInicio(inicio);
        LocalDate fin = CalculoDescuentosLey.finDeQuincena(inicio);
        int idPlanilla = repo.crearAbierta(inicio, fin);
        if (repo.planilla(inicio).filter(Planilla::cerrada).isPresent()) throw cerrada();
        LocalDate porCerrar = porCerrar();
        if (porCerrar != null && !porCerrar.equals(inicio)) {
            throw new ConflictoException("Las quincenas se cierran en orden: cierre primero la del " + porCerrar + ".", "PLANILLA_EN_ORDEN", null);
        }
        Calculo calculo = calcular(inicio, fin, porCerrar, repo.ajustes(idPlanilla));
        List<FilaPlanillaDTO> filas = calculo.filas();
        if (filas.isEmpty()) throw new ConflictoException("La planilla no tiene empleados.", "PLANILLA_VACIA", null);
        filas.stream().filter(f -> f.liquido().signum() < 0).findFirst().ifPresent(f -> {
            throw new ConflictoException("A " + f.nombre() + " los descuentos le pasan de lo devengado: revise sus ajustes.", "LIQUIDO_NEGATIVO", null);
        });
        TotalesPlanillaDTO totales = totales(filas);
        //El frontend manda el total que la persona revisó; si ya no cuadra es que algo cambió, y no se cierra a ciegas
        if (totales.liquido().compareTo(totalLiquido) != 0) {
            throw new ConflictoException("La planilla cambió mientras la revisaba (una venta o una anulación). Revise los montos nuevos y cierre otra vez.",
                    "PLANILLA_CAMBIO", null);
        }
        for (FilaPlanillaDTO f : filas) {
            repo.insertarDetalle(idPlanilla, f.idEmpleado(), convertirAEntity(f), f.ajuste() == null ? null : f.ajuste().motivo());
        }
        repo.marcarComisiones(idPlanilla, calculo.comisiones());
        repo.cerrar(idPlanilla, totales.devengado(), totales.liquido(), UsuarioActual.id());
        bitacora.registrar(BitacoraService.PLANILLA, "CERRAR_QUINCENA", ENTIDAD, idPlanilla,
                "Cerró la quincena del " + inicio + " al " + fin + ": " + filas.size() + " personas, líquido $" + totales.liquido());
        return vista(inicio, porCerrar());
    }

    @Transactional
    public QuincenaPlanillaDTO reabrir(LocalDate inicio, String motivo) {
        exigirInicio(inicio);
        String texto = Texto.limpio(motivo);
        if (texto == null) throw new OperacionInvalidaException("Escriba el motivo.", "DATOS_INVALIDOS", Map.of("motivo", "Escriba el motivo."));
        Planilla planilla = repo.planilla(inicio).filter(Planilla::cerrada)
                .orElseThrow(() -> new ConflictoException("Esa quincena no está cerrada.", "REGLA_DE_LA_BASE", null));
        repo.reabrir(planilla.idPlanilla());
        bitacora.registrar(BitacoraService.PLANILLA, "REABRIR_QUINCENA", ENTIDAD, planilla.idPlanilla(),
                "Reabrió la quincena del " + inicio + " al " + planilla.fin() + ". Motivo: " + texto);
        return vista(inicio, porCerrar());
    }

    private QuincenaPlanillaDTO vista(LocalDate inicio, LocalDate porCerrar) {
        LocalDate fin = CalculoDescuentosLey.finDeQuincena(inicio);
        Optional<Planilla> planilla = repo.planilla(inicio);
        Map<Integer, Ajuste> ajustes = planilla.map(p -> repo.ajustes(p.idPlanilla())).orElse(Map.of());
        List<FilaPlanillaDTO> filas = planilla.filter(Planilla::cerrada)
                .map(p -> cerradas(p, ajustes))
                .orElseGet(() -> calcular(inicio, fin, porCerrar, ajustes).filas());
        boolean cerrada = planilla.filter(Planilla::cerrada).isPresent();
        boolean contabilizada = planilla.map(Planilla::contabilizada).orElse(false);
        boolean reabrible = cerrada && !contabilizada && repo.inicioUltimaCerrada().filter(inicio::equals).isPresent();
        return new QuincenaPlanillaDTO(
                planilla.map(Planilla::idPlanilla).orElse(null),
                inicio,
                fin,
                cerrada ? "CERRADA" : "ABIERTA",
                planilla.map(Planilla::cerradaPor).orElse(null),
                planilla.map(Planilla::cerradaEn).map(Fechas::local).orElse(null),
                contabilizada,
                reabrible,
                porCerrar,
                new RevisionPlanillaDTO(repo.facturasRechazadas(inicio, fin), repo.cajaAbierta(inicio, fin).orElse(null)),
                emisor.encabezado(),
                filas,
                totales(filas));
    }

    private Calculo calcular(LocalDate inicio, LocalDate fin, LocalDate porCerrar, Map<Integer, Ajuste> ajustes) {
        Reglas reglas = reglas();
        Map<Integer, List<Comision>> porEmpleado = pendientes(inicio, fin, porCerrar).stream()
                .collect(Collectors.groupingBy(Comision::idEmpleado));
        List<FilaPlanillaDTO> filas = new ArrayList<>();
        List<Integer> comisiones = new ArrayList<>();
        for (Empleado e : repo.empleados()) {
            List<Comision> suyas = porEmpleado.getOrDefault(e.idEmpleado(), List.of());
            BigDecimal servicios = suma(suyas, ComisionEntity.SERVICIO, Comision::monto);
            BigDecimal productos = suma(suyas, ComisionEntity.PRODUCTO, Comision::monto);
            BigDecimal monto = servicios.add(productos);
            Ajuste ajuste = ajustes.get(e.idEmpleado());
            Linea l = CalculoDescuentosLey.linea(calculoDe(e), monto, ajuste, inicio, fin, reglas);
            boolean conSueldo = e.sueldoBaseMensual().signum() > 0 && l.diasSistema() > 0;
            if (!conSueldo && monto.signum() <= 0) continue;
            suyas.forEach(c -> comisiones.add(c.idComision()));
            filas.add(fila(e, suyas, l, ajuste));
        }
        filas.sort(POR_NOMBRE);
        return new Calculo(filas, comisiones);
    }

    private List<FilaPlanillaDTO> cerradas(Planilla planilla, Map<Integer, Ajuste> ajustes) {
        Map<Integer, Empleado> empleados = repo.empleadosTodos().stream()
                .collect(Collectors.toMap(Empleado::idEmpleado, Function.identity()));
        Map<Integer, List<Comision>> porEmpleado = repo.comisionesDe(planilla.idPlanilla()).stream()
                .collect(Collectors.groupingBy(Comision::idEmpleado));
        List<FilaPlanillaDTO> filas = new ArrayList<>();
        for (Detalle d : repo.detalle(planilla.idPlanilla())) {
            Empleado e = empleados.get(d.idEmpleado());
            int diasSistema = CalculoDescuentosLey.diasTrabajados(e.fechaIngreso(), e.fechaBaja(), planilla.inicio(), planilla.fin());
            BigDecimal rentaSistema = CalculoDescuentosLey.rentaQuincenal(d.devengado().max(BigDecimal.ZERO).subtract(d.isss()).subtract(d.afp()));
            Linea l = new Linea(diasSistema, d.diasTrabajados(), d.salario(), d.vacacion(), d.comisiones(), d.devengado(), d.isss(), d.afp(),
                    d.renta(), rentaSistema, d.rentaManual(), d.otrosDescuentos(), d.liquido());
            filas.add(fila(e, porEmpleado.getOrDefault(e.idEmpleado(), List.of()), l, ajustes.get(e.idEmpleado()), d.afpAdministradora()));
        }
        filas.sort(POR_NOMBRE);
        return filas;
    }

    private static final Comparator<FilaPlanillaDTO> POR_NOMBRE = Comparator.comparing(FilaPlanillaDTO::nombre, collator())
            .thenComparing(FilaPlanillaDTO::idEmpleado);

    static Collator collator() {
        Collator c = Collator.getInstance(Locale.forLanguageTag("es-SV"));
        c.setStrength(Collator.SECONDARY);
        return c;
    }

    private FilaPlanillaDTO fila(Empleado e, List<Comision> suyas, Linea l, Ajuste ajuste) {
        return fila(e, suyas, l, ajuste, Texto.limpio(e.afpAdministradora()) == null ? null : e.afpAdministradora());
    }

    private FilaPlanillaDTO fila(Empleado e, List<Comision> suyas, Linea l, Ajuste ajuste, String afpAdministradora) {
        int unidades = suyas.stream()
                .filter(c -> ComisionEntity.PRODUCTO.equals(c.tipo()))
                .mapToInt(c -> c.monto().signum() < 0 ? -c.cantidad() : c.cantidad())
                .sum();
        return new FilaPlanillaDTO(
                e.idEmpleado(),
                e.nombre(),
                e.puesto(),
                e.sueldoBaseMensual(),
                calculoDe(e).cotizaIsss(),
                suma(suyas, ComisionEntity.SERVICIO, Comision::baseSinIva),
                suma(suyas, ComisionEntity.SERVICIO, Comision::monto),
                unidades,
                suma(suyas, ComisionEntity.PRODUCTO, Comision::monto),
                l.diasSistema(),
                l.diasTrabajados(),
                l.salario(),
                l.vacacion(),
                l.comisiones(),
                l.devengado(),
                l.isss(),
                l.afp(),
                afpAdministradora,
                l.renta(),
                l.rentaSistema(),
                l.rentaManual(),
                l.otrosDescuentos(),
                l.liquido(),
                ajuste == null ? null : new AjustePlanillaDTO(ajuste.diasTrabajados(), ajuste.conVacacion(),
                        CalculoDescuentosLey.centavos(ajuste.otrosDescuentos()),
                        ajuste.renta() == null ? null : CalculoDescuentosLey.centavos(ajuste.renta()), ajuste.motivo()));
    }

    private static BigDecimal suma(List<Comision> comisiones, String tipo, Function<Comision, BigDecimal> campo) {
        return comisiones.stream().filter(c -> tipo.equals(c.tipo())).map(campo).reduce(CERO, BigDecimal::add);
    }

    static TotalesPlanillaDTO totales(List<FilaPlanillaDTO> filas) {
        return new TotalesPlanillaDTO(
                sumar(filas, FilaPlanillaDTO::serviciosSinIva),
                sumar(filas, FilaPlanillaDTO::comisionServicios),
                filas.stream().mapToInt(FilaPlanillaDTO::productosVendidos).sum(),
                sumar(filas, FilaPlanillaDTO::comisionProductos),
                sumar(filas, FilaPlanillaDTO::salario),
                sumar(filas, FilaPlanillaDTO::vacacion),
                sumar(filas, FilaPlanillaDTO::comisiones),
                sumar(filas, FilaPlanillaDTO::devengado),
                sumar(filas, FilaPlanillaDTO::isss),
                sumar(filas, FilaPlanillaDTO::afp),
                sumar(filas, FilaPlanillaDTO::renta),
                sumar(filas, FilaPlanillaDTO::otrosDescuentos),
                sumar(filas, FilaPlanillaDTO::liquido));
    }

    private static BigDecimal sumar(List<FilaPlanillaDTO> filas, Function<FilaPlanillaDTO, BigDecimal> campo) {
        return filas.stream().map(campo).reduce(CERO, BigDecimal::add);
    }

    private List<Comision> pendientes(LocalDate inicio, LocalDate fin, LocalDate porCerrar) {
        boolean conAtrasadas = porCerrar == null || !inicio.isAfter(porCerrar);
        return repo.comisionesPendientes(inicio, fin, conAtrasadas);
    }

    private LocalDate porCerrar() {
        return repo.ultimaCerrada().map(f -> f.plusDays(1)).orElse(null);
    }

    private Reglas reglas() {
        return new Reglas(parametros.numero(ParametroService.ISSS_EMPLEADO_PCT), parametros.numero(ParametroService.ISSS_TOPE_MENSUAL),
                parametros.numero(ParametroService.AFP_EMPLEADO_PCT));
    }

    static void exigirInicio(LocalDate inicio) {
        if (inicio == null || (inicio.getDayOfMonth() != 1 && inicio.getDayOfMonth() != 16)) {
            throw new OperacionInvalidaException("La quincena empieza el 1 o el 16.", "DATOS_INVALIDOS", Map.of("inicio", "Use el 1 o el 16 del mes."));
        }
        if (inicio.isAfter(Fechas.hoy())) {
            throw new OperacionInvalidaException("Esa quincena todavía no empieza.", "DATOS_INVALIDOS", Map.of("inicio", "Todavía no empieza."));
        }
    }

    static Ajuste validarAjuste(AjustePlanillaRequest r) {
        Map<String, String> campos = new LinkedHashMap<>();
        Integer dias = null;
        if (r.diasTrabajados() != null) {
            BigDecimal d = r.diasTrabajados();
            if (d.stripTrailingZeros().scale() > 0 || d.compareTo(BigDecimal.ZERO) < 0 || d.compareTo(BigDecimal.valueOf(15)) > 0) {
                campos.put("diasTrabajados", "De 0 a 15 días, sin decimales.");
            } else {
                dias = d.intValue();
            }
        }
        BigDecimal otros = r.otrosDescuentos() == null ? BigDecimal.ZERO : r.otrosDescuentos();
        if (!montoValido(otros)) campos.put("otrosDescuentos", "Un monto de 0 en adelante, con 2 decimales como máximo.");
        if (r.renta() != null && !montoValido(r.renta())) campos.put("renta", "Un monto de 0 en adelante, con 2 decimales como máximo.");
        String motivo = Texto.limpio(r.motivo());
        if (motivo != null && motivo.length() > LARGO_MOTIVO) campos.put("motivo", "Hasta 150 caracteres.");
        if (motivo == null && (r.diasTrabajados() != null || r.renta() != null || otros.signum() > 0)) {
            campos.put("motivo", "Escriba por qué se cambia.");
        }
        if (!campos.isEmpty()) throw new OperacionInvalidaException("Revise los datos marcados.", "DATOS_INVALIDOS", campos);
        return new Ajuste(dias, Boolean.TRUE.equals(r.conVacacion()), CalculoDescuentosLey.centavos(otros),
                r.renta() == null ? null : CalculoDescuentosLey.centavos(r.renta()), motivo);
    }

    private static boolean montoValido(BigDecimal monto) {
        return monto.signum() >= 0 && monto.stripTrailingZeros().scale() <= 2;
    }

    private static boolean vacio(Ajuste a) {
        return a.diasTrabajados() == null && a.renta() == null && a.otrosDescuentos().signum() == 0 && !a.conVacacion();
    }

    private static Map<String, Object> datos(Ajuste a) {
        if (a == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("diasTrabajados", a.diasTrabajados());
        m.put("conVacacion", a.conVacacion());
        m.put("otrosDescuentos", a.otrosDescuentos());
        m.put("renta", a.renta());
        m.put("motivo", a.motivo());
        return m;
    }

    private static ConflictoException cerrada() {
        return new ConflictoException("Esa quincena ya está cerrada: reábrala primero.", "PLANILLA_CERRADA", null);
    }

    private static CalculoDescuentosLey.Empleado calculoDe(Empleado e) {
        return new CalculoDescuentosLey.Empleado(e.sueldoBaseMensual(), e.fechaIngreso(), e.fechaBaja(), e.afpAdministradora(), e.numeroIsss());
    }

    private static ComisionMovimientoDTO convertirADTO(Comision c) {
        return new ComisionMovimientoDTO(c.idComision(), Fechas.local(c.fecha()), c.descripcion(), c.tipo(), c.motivo(), c.cantidad(),
                c.baseSinIva(), c.porcentaje(), c.monto());
    }

    private static Detalle convertirAEntity(FilaPlanillaDTO f) {
        return new Detalle(f.idEmpleado(), f.diasTrabajados(), f.salario(), f.vacacion(), f.comisiones(), f.devengado(), f.isss(), f.afp(),
                f.afpAdministradora(), f.renta(), f.rentaManual(), f.otrosDescuentos(), f.liquido());
    }
}
