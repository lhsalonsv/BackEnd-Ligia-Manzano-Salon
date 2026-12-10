package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.RangoFechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.facturacion.dto.DocumentoDteDTO;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO.Plazo;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository.Fila;
import com.ligiamanzano.salon.security.UsuarioActual;
import tools.jackson.databind.json.JsonMapper;
import com.ligiamanzano.salon.facturacion.dto.DtesDTO;
import com.ligiamanzano.salon.facturacion.dto.EstadoHaciendaDTO;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DteConsultaService {

    private static final int LETRAS_MINIMAS = 3;
    private static final long DIAS_MAXIMOS = 31;
    private static final int MAXIMO_BUSQUEDA = 50;
    private static final String CREDITO_FISCAL = "03";
    private static final String NOTA_CREDITO = "05";
    private static final String PROCESADO = "PROCESADO";
    private static final String INVALIDADO = "INVALIDADO";

    private final DteConsultaRepository consultas;
    private final JsonMapper json;
    private final ContingenciaService contingencias;

    public DtesDTO listar(LocalDate fecha, LocalDate desde, LocalDate hasta, String buscar) {
        String texto = Texto.limpio(buscar);
        RangoFechas rango = null;
        List<DocumentoDteDTO> documentos;
        if (texto != null) {
            if (texto.length() < LETRAS_MINIMAS) {
                throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS",
                        Map.of("buscar", "Escriba al menos 3 letras."));
            }
            documentos = consultas.buscar(texto, MAXIMO_BUSQUEDA);
        } else {
            rango = RangoFechas.de(fecha, desde, hasta, DIAS_MAXIMOS, Fechas.hoy());
            documentos = consultas.entre(rango.desde(), rango.hasta());
        }
        EstadoHaciendaDTO estado = contingencias.estado();
        return new DtesDTO(rango != null && rango.unDia() ? rango.desde() : null,
                rango == null ? null : rango.desde(), rango == null ? null : rango.hasta(),
                documentos, estado.hacienda(), estado.contingencia(), consultas.rechazados());
    }

    public DteDetalleDTO obtener(int idDte) {
        Fila f = consultas.fila(idDte).orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento."));
        DocumentoDteDTO d = f.documento();
        boolean credito = CREDITO_FISCAL.equals(d.tipoDte());
        boolean nota = NOTA_CREDITO.equals(d.tipoDte());
        List<DteDetalleDTO.Linea> lineas = consultas.lineas(idDte, d.idVenta(), d.tipoDte(), credito);
        boolean anulado = INVALIDADO.equals(d.estado()) || consultas.tieneInvalidacionViva(idDte);
        boolean procesado = PROCESADO.equals(d.estado());
        LocalDate hoy = Fechas.hoy();

        LocalDate hastaAnular = f.fhProcesamiento() == null ? null : PlazosDte.anulacion(d.tipoDte(), f.fhProcesamiento().toLocalDate());
        String bloqueoAnular = nota ? "NOTA_CREDITO"
                : anulado ? "ANULADO"
                : !procesado ? "SIN_SELLO"
                : credito && consultas.tieneNotaCreditoVigente(idDte) ? "TIENE_NC"
                : hoy.isAfter(hastaAnular) ? "FUERA_DE_PLAZO"
                : null;

        Plazo notaCredito = null;
        if (credito) {
            LocalDate hasta = PlazosDte.notaCredito(d.fecEmi());
            boolean todoAcreditado = !lineas.isEmpty()
                    && lineas.stream().allMatch(l -> l.acreditada() >= l.cantidad().longValue());
            notaCredito = new Plazo(hasta, anulado ? "ANULADO"
                    : !procesado ? "SIN_SELLO"
                    : todoAcreditado ? "TODO_ACREDITADO"
                    : hoy.isAfter(hasta) ? "FUERA_DE_PLAZO"
                    : null);
        }

        Map<String, Object> documento = json.readValue(f.json(), LinkedHashMap.class);
        return new DteDetalleDTO(d.idDte(), d.tipoDte(), d.numeroControl(), d.codigoGeneracion(), d.estado(), d.fecEmi(), d.horEmi(),
                d.receptorNombre(), d.totalPagar(), d.idVenta(), d.idDteRelacionado(), f.idCliente(), f.ambiente(), f.selloRecibido(),
                f.fhProcesamiento(), f.receptorCorreo(), f.correoEnviadoEn(), f.cobradoPor(), f.totalGravada(), f.totalIva(),
                f.ivaRetenido(), lineas,
                nota || d.idVenta() == null ? List.of() : consultas.pagos(d.idVenta()),
                new Plazo(hastaAnular, bloqueoAnular),
                notaCredito,
                credito ? consultas.notasCredito(idDte) : List.of(),
                nota && d.idDteRelacionado() != null ? consultas.relacionado(d.idDteRelacionado()).orElse(null) : null,
                consultas.invalidacion(idDte).orElse(null),
                consultas.reemplazaA(idDte).orElse(null),
                "RECHAZADO".equals(d.estado()) ? consultas.rechazo(idDte).orElse(null) : null,
                "RECHAZADO".equals(d.estado()) ? consultas.emitidoDeNuevo(idDte).orElse(null) : null,
                UsuarioActual.buscar().flatMap(consultas::responsable).orElse(null),
                new DteDetalleDTO.Ubicacion(lugar(documento.get("emisor")), lugar(documento.get("receptor"))),
                entregable(documento, f));
    }

    private String lugar(Object parte) {
        if (!(parte instanceof Map<?, ?> m) || !(m.get("direccion") instanceof Map<?, ?> dir)) return null;
        Object dep = dir.get("departamento");
        Object mun = dir.get("municipio");
        Object dis = dir.get("distrito");
        if (dep == null || mun == null || dis == null) return null;
        return consultas.lugar(dep.toString(), mun.toString(), dis.toString()).orElse(null);
    }

    private static Map<String, Object> entregable(Map<String, Object> documento, Fila f) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String llave : List.of("identificacion", "documentoRelacionado", "emisor", "receptor", "otrosDocumentos", "ventaTercero",
                "cuerpoDocumento", "resumen", "apendice")) {
            if (documento.containsKey(llave)) m.put(llave, documento.get(llave));
        }
        documento.forEach(m::putIfAbsent);
        m.put("firmaElectronica", f.dteFirmado());
        m.put("selloRecibido", f.selloRecibido());
        return m;
    }
}
