package com.ligiamanzano.salon.promociones.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.promociones.dto.PromocionDTO;
import com.ligiamanzano.salon.promociones.dto.PromocionFechaDTO;
import com.ligiamanzano.salon.promociones.dto.PromocionFechaRequest;
import com.ligiamanzano.salon.promociones.dto.PromocionRequest;
import com.ligiamanzano.salon.promociones.entity.PromocionArticuloEntity;
import com.ligiamanzano.salon.promociones.entity.PromocionEntity;
import com.ligiamanzano.salon.promociones.entity.PromocionFechaEntity;
import com.ligiamanzano.salon.promociones.repository.PromocionArticuloRepository;
import com.ligiamanzano.salon.promociones.repository.PromocionConsultaRepository;
import com.ligiamanzano.salon.promociones.repository.PromocionConsultaRepository.Articulo;
import com.ligiamanzano.salon.promociones.repository.PromocionFechaRepository;
import com.ligiamanzano.salon.promociones.repository.PromocionRepository;
import com.ligiamanzano.salon.promociones.service.PromocionCalculo.Promocion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PromocionService {

    private static final String ENTIDAD = "PROMOCION";
    private static final int NOMBRE_MAX = 80;
    private static final int LLEVA_MAX = 12;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal VALOR_MAX = new BigDecimal("9999.99");
    private static final Set<String> TIPOS = Set.of(PromocionEntity.PORCENTAJE, PromocionEntity.MONTO,
            PromocionEntity.PRECIO_ESPECIAL, PromocionEntity.LLEVA_PAGA);
    private static final Set<String> ALCANCES = Set.of(PromocionEntity.PRODUCTO, PromocionEntity.MARCA,
            PromocionEntity.SERVICIO, PromocionEntity.ESPECIALIDAD);
    private static final String[] DIAS = {"lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"};

    private final PromocionRepository repo;
    private final PromocionArticuloRepository articuloRepo;
    private final PromocionFechaRepository fechaRepo;
    private final PromocionConsultaRepository consultas;
    private final BitacoraService bitacora;

    public List<PromocionDTO> listar() {
        return convertirADTO(repo.findAllByOrderByIdPromocion());
    }

    @Transactional
    public PromocionDTO crear(PromocionRequest dto) {
        List<Articulo> articulos = validar(dto);
        PromocionEntity p = new PromocionEntity();
        convertirAEntity(dto, p);
        p.setActivo(true);
        repo.saveAndFlush(p);
        guardarArticulos(p, dto.ids());
        bitacora.registrarCambios(BitacoraService.PROMOCIONES, "CREAR", ENTIDAD, p.getIdPromocion(),
                "Creó la promoción " + p.getNombre(), null, datosBitacora(p, articulos));
        return convertirADTO(p);
    }

    @Transactional
    public PromocionDTO actualizar(int idPromocion, PromocionRequest dto) {
        PromocionEntity p = buscar(idPromocion);
        List<Articulo> articulos = validar(dto);
        List<PromocionArticuloEntity> anteriores = articuloRepo.findByIdPromocionInOrderByIdPromocionArticulo(List.of(idPromocion));
        Map<String, Object> antes = datosBitacora(p, consultas.articulos(p.getAlcance(),
                anteriores.stream().map(PromocionArticuloEntity::idArticulo).toList()));
        //la llave foránea incluye el alcance: primero salen los artículos y después cambia la promoción
        articuloRepo.deleteAll(anteriores);
        articuloRepo.flush();
        convertirAEntity(dto, p);
        repo.saveAndFlush(p);
        guardarArticulos(p, dto.ids());
        bitacora.registrarCambios(BitacoraService.PROMOCIONES, "EDITAR", ENTIDAD, idPromocion,
                "Editó la promoción " + p.getNombre(), antes, datosBitacora(p, articulos));
        return convertirADTO(p);
    }

    @Transactional
    public PromocionDTO cambiarActivo(int idPromocion, boolean activo) {
        PromocionEntity p = buscar(idPromocion);
        if (p.isActivo() != activo) {
            p.setActivo(activo);
            bitacora.registrarCambios(BitacoraService.PROMOCIONES, activo ? "ACTIVAR" : "DESACTIVAR", ENTIDAD, idPromocion,
                    (activo ? "Activó la promoción " : "Desactivó la promoción ") + p.getNombre(),
                    Map.of("activo", !activo), Map.of("activo", activo));
        }
        return convertirADTO(p);
    }

    @Transactional
    public PromocionDTO agregarFechas(int idPromocion, PromocionFechaRequest dto) {
        PromocionEntity p = buscar(idPromocion);
        PromocionFechaEntity f = new PromocionFechaEntity();
        f.setIdPromocion(idPromocion);
        convertirAEntity(dto, f);
        fechaRepo.saveAndFlush(f);
        bitacora.registrarCambios(BitacoraService.PROMOCIONES, "PROGRAMAR", ENTIDAD, idPromocion,
                "Programó la promoción " + p.getNombre() + " " + textoFechas(f), null, datosBitacora(f));
        return convertirADTO(p);
    }

    @Transactional
    public PromocionDTO cambiarFechas(int idPromocion, int idFecha, PromocionFechaRequest dto) {
        PromocionEntity p = buscar(idPromocion);
        PromocionFechaEntity f = buscarFechas(idPromocion, idFecha);
        Map<String, Object> antes = datosBitacora(f);
        convertirAEntity(dto, f);
        fechaRepo.saveAndFlush(f);
        bitacora.registrarCambios(BitacoraService.PROMOCIONES, "PROGRAMAR", ENTIDAD, idPromocion,
                "Cambió las fechas de la promoción " + p.getNombre() + ": " + textoFechas(f), antes, datosBitacora(f));
        return convertirADTO(p);
    }

    @Transactional
    public PromocionDTO quitarFechas(int idPromocion, int idFecha) {
        PromocionEntity p = buscar(idPromocion);
        PromocionFechaEntity f = buscarFechas(idPromocion, idFecha);
        fechaRepo.delete(f);
        fechaRepo.flush();
        bitacora.registrarCambios(BitacoraService.PROMOCIONES, "QUITAR_FECHAS", ENTIDAD, idPromocion,
                "Quitó de la promoción " + p.getNombre() + " las fechas " + textoFechas(f), datosBitacora(f), null);
        return convertirADTO(p);
    }

    //entrega a VentaService las promociones pedidas que rigen ese día
    public Map<Integer, Promocion> vigentes(Collection<Integer> ids, LocalDate dia) {
        if (ids.isEmpty()) return Map.of();
        Set<Integer> hoy = fechaRepo.findByIdPromocionInOrderByDesdeAscIdFechaAsc(ids).stream()
                .filter(f -> f.rige(dia))
                .map(PromocionFechaEntity::getIdPromocion)
                .collect(Collectors.toSet());
        Map<Integer, List<Integer>> articulos = articulosDe(ids);
        return repo.findAllById(hoy).stream()
                .filter(PromocionEntity::isActivo)
                .collect(Collectors.toMap(PromocionEntity::getIdPromocion, p -> new Promocion(p.getIdPromocion(), p.getNombre(),
                        p.getTipo(), p.getValor(), p.getLleva(), p.getPaga(), p.getAlcance(),
                        Set.copyOf(articulos.getOrDefault(p.getIdPromocion(), List.of())))));
    }

    private PromocionEntity buscar(int idPromocion) {
        return repo.findById(idPromocion)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la promoción."));
    }

    private PromocionFechaEntity buscarFechas(int idPromocion, int idFecha) {
        return fechaRepo.findByIdFechaAndIdPromocion(idFecha, idPromocion)
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa promoción no tiene esas fechas."));
    }

    private void guardarArticulos(PromocionEntity p, List<Integer> ids) {
        articuloRepo.saveAllAndFlush(ids.stream()
                .map(id -> new PromocionArticuloEntity(p.getIdPromocion(), p.getAlcance(), id))
                .toList());
    }

    private List<Articulo> validar(PromocionRequest dto) {
        Map<String, String> campos = new LinkedHashMap<>();
        String nombre = Texto.limpio(dto.nombre());
        if (nombre == null) campos.put("nombre", "Escriba un nombre para reconocerla.");
        else if (nombre.length() > NOMBRE_MAX) campos.put("nombre", "Hasta 80 caracteres.");
        if (dto.tipo() == null || !TIPOS.contains(dto.tipo())) {
            campos.put("tipo", "Elija el tipo de promoción.");
        } else if (PromocionEntity.LLEVA_PAGA.equals(dto.tipo())) {
            boolean llevaValida = dto.lleva() != null && dto.lleva() >= 2 && dto.lleva() <= LLEVA_MAX;
            if (!llevaValida) campos.put("lleva", "De 2 a 12 unidades.");
            if (dto.paga() == null || dto.paga() < 1) campos.put("paga", "Al menos 1.");
            else if (llevaValida && dto.paga() >= dto.lleva()) campos.put("paga", "Tiene que pagar menos de las que lleva.");
        } else if (dto.valor() == null || dto.valor().signum() <= 0 || dto.valor().scale() > 2) {
            campos.put("valor", "Escriba un número mayor que cero, con dos decimales como máximo.");
        } else if (PromocionEntity.PORCENTAJE.equals(dto.tipo()) && dto.valor().compareTo(CIEN) >= 0) {
            campos.put("valor", "El porcentaje tiene que ser menor que 100.");
        } else if (dto.valor().compareTo(VALOR_MAX) > 0) {
            campos.put("valor", "Revise el monto: es demasiado alto.");
        }
        List<Articulo> articulos = List.of();
        if (dto.alcance() == null || !ALCANCES.contains(dto.alcance())) {
            campos.put("alcance", "Elija a qué se aplica.");
        } else if (dto.ids() == null || dto.ids().isEmpty()) {
            campos.put("ids", "Elija al menos uno.");
        } else if (dto.ids().contains(null) || new HashSet<>(dto.ids()).size() != dto.ids().size()) {
            campos.put("ids", "Hay artículos vacíos o repetidos.");
        } else {
            articulos = consultas.articulos(dto.alcance(), dto.ids());
            if (articulos.size() != dto.ids().size()) campos.put("ids", "Alguno de los elegidos ya no existe.");
        }
        revisar(campos);
        return articulos;
    }

    private static void revisar(Map<String, String> campos) {
        if (!campos.isEmpty()) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", campos);
        }
    }

    private static void convertirAEntity(PromocionRequest dto, PromocionEntity p) {
        boolean llevaPaga = PromocionEntity.LLEVA_PAGA.equals(dto.tipo());
        p.setNombre(Texto.limpio(dto.nombre()));
        p.setTipo(dto.tipo());
        p.setValor(llevaPaga ? null : dto.valor().setScale(2));
        p.setLleva(llevaPaga ? dto.lleva().shortValue() : null);
        p.setPaga(llevaPaga ? dto.paga().shortValue() : null);
        p.setAlcance(dto.alcance());
    }

    private static void convertirAEntity(PromocionFechaRequest dto, PromocionFechaEntity f) {
        Map<String, String> campos = new LinkedHashMap<>();
        List<Integer> dias = dto.dias() == null ? List.of() : dto.dias();
        if (dto.desde() == null) campos.put("desde", "Elija la fecha.");
        else if (dto.hasta() != null && dto.hasta().isBefore(dto.desde())) {
            campos.put("hasta", "Tiene que ser igual o después de la fecha de inicio.");
        }
        if (dias.stream().anyMatch(d -> d == null || d < 1 || d > 7) || new HashSet<>(dias).size() != dias.size()) {
            campos.put("dias", "Los días van de 1 (lunes) a 7 (domingo), sin repetir.");
        }
        revisar(campos);
        f.setDesde(dto.desde());
        f.setHasta(dto.hasta());
        f.setDias(dias.stream().sorted().map(String::valueOf).collect(Collectors.joining()));
        //en un rango corto puede no caer ninguno de los días: la promoción nunca saldría
        if (IntStream.range(0, 7).noneMatch(i -> f.rige(dto.desde().plusDays(i)))) {
            campos.put("dias", "En esas fechas no cae ninguno de los días elegidos.");
        }
        revisar(campos);
    }

    private Map<Integer, List<Integer>> articulosDe(Collection<Integer> ids) {
        return articuloRepo.findByIdPromocionInOrderByIdPromocionArticulo(ids).stream()
                .collect(Collectors.groupingBy(PromocionArticuloEntity::getIdPromocion,
                        Collectors.mapping(PromocionArticuloEntity::idArticulo, Collectors.toList())));
    }

    private PromocionDTO convertirADTO(PromocionEntity p) {
        return convertirADTO(List.of(p)).get(0);
    }

    private List<PromocionDTO> convertirADTO(List<PromocionEntity> promociones) {
        List<Integer> ids = promociones.stream().map(PromocionEntity::getIdPromocion).toList();
        if (ids.isEmpty()) return List.of();
        Map<Integer, List<Integer>> articulos = articulosDe(ids);
        Map<Integer, List<PromocionFechaDTO>> fechas = fechaRepo.findByIdPromocionInOrderByDesdeAscIdFechaAsc(ids).stream()
                .collect(Collectors.groupingBy(PromocionFechaEntity::getIdPromocion, Collectors.mapping(
                        f -> new PromocionFechaDTO(f.getIdFecha(), f.getDesde(), f.getHasta(), f.listaDias()), Collectors.toList())));
        return promociones.stream()
                .map(p -> new PromocionDTO(p.getIdPromocion(), p.getNombre(), p.getTipo(), p.getValor(), p.getLleva(), p.getPaga(),
                        p.getAlcance(), articulos.getOrDefault(p.getIdPromocion(), List.of()), p.isActivo(),
                        fechas.getOrDefault(p.getIdPromocion(), List.of())))
                .toList();
    }

    private static String textoFechas(PromocionFechaEntity f) {
        String rango = f.getHasta() == null ? "desde el " + f.getDesde() : "del " + f.getDesde() + " al " + f.getHasta();
        return f.getDias().isEmpty() ? rango
                : rango + " (" + Texto.enumerar(f.listaDias().stream().map(d -> DIAS[d - 1]).toList()) + ")";
    }

    private static Map<String, Object> datosBitacora(PromocionEntity p, List<Articulo> articulos) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("nombre", p.getNombre());
        datos.put("tipo", p.getTipo());
        datos.put("valor", p.getValor());
        datos.put("lleva", p.getLleva());
        datos.put("paga", p.getPaga());
        datos.put("alcance", p.getAlcance());
        datos.put("articulos", articulos.stream().map(Articulo::nombre).toList());
        return datos;
    }

    private static Map<String, Object> datosBitacora(PromocionFechaEntity f) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("desde", f.getDesde().toString());
        datos.put("hasta", f.getHasta() == null ? null : f.getHasta().toString());
        datos.put("dias", f.listaDias().stream().map(d -> DIAS[d - 1]).toList());
        return datos;
    }
}
