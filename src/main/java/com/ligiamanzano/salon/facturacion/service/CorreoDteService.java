package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.ServicioNoDisponibleException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.facturacion.correo.EnvioCorreo;
import com.ligiamanzano.salon.facturacion.correo.EnvioCorreo.Adjunto;
import com.ligiamanzano.salon.facturacion.dto.CorreoEnviadoDTO;
import com.ligiamanzano.salon.facturacion.dto.CorreoRequest;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.repository.CorreoDteRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@Slf4j
@Service
public class CorreoDteService {

    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Set<String> SE_ENTREGAN = Set.of("PROCESADO", "CONTINGENCIA");
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String NO_DISPONIBLE = "CORREO_NO_DISPONIBLE";

    private final DteConsultaService dtes;
    private final DtePdfService pdf;
    private final CorreoDteRepository repo;
    private final EnvioCorreo envio;
    private final JsonMapper json;
    private final ExecutorService segundoPlano = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "correo-dte");
        t.setDaemon(true);
        return t;
    });

    public CorreoDteService(DteConsultaService dtes, DtePdfService pdf, CorreoDteRepository repo, EnvioCorreo envio, JsonMapper json) {
        this.dtes = dtes;
        this.pdf = pdf;
        this.repo = repo;
        this.envio = envio;
        this.json = json;
    }

    public CorreoEnviadoDTO enviar(int idDte, CorreoRequest dto) {
        DteDetalleDTO d = dtes.obtener(idDte);
        if (!SE_ENTREGAN.contains(d.estado())) {
            throw new ConflictoException("Ese documento no se entrega: solo se mandan los aceptados por Hacienda o en contingencia.",
                    "ESTADO_INVALIDO", null);
        }
        String correo = Texto.limpio(dto == null ? null : dto.correo());
        if (correo == null) correo = Texto.limpio(d.receptorCorreo());
        if (correo == null) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", Map.of("correo", "Escriba el correo."));
        }
        if (correo.length() > 100 || !CORREO.matcher(correo).matches()) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", Map.of("correo", "Ese correo no es válido."));
        }
        if (!envio.disponible()) {
            throw new ServicioNoDisponibleException("El correo todavía no está configurado en el servidor.", NO_DISPONIBLE);
        }
        try {
            mandar(d, correo);
        } catch (RuntimeException e) {
            log.error("No se pudo mandar el correo del DTE {}: {}", idDte, e.getMessage());
            throw new ServicioNoDisponibleException("No se pudo enviar el correo. Intente de nuevo más tarde.", NO_DISPONIBLE);
        }
        return new CorreoEnviadoDTO(Fechas.local(repo.marcarEnviado(idDte)), correo);
    }

    public void enviarAlEmitir(int idDte) {
        if (!envio.disponible()) return;
        segundoPlano.execute(() -> {
            try {
                DteDetalleDTO d = dtes.obtener(idDte);
                String correo = Texto.limpio(d.receptorCorreo());
                if (!"PROCESADO".equals(d.estado()) || d.correoEnviadoEn() != null || correo == null || !CORREO.matcher(correo).matches()) {
                    return;
                }
                mandar(d, correo);
                repo.marcarEnviado(idDte);
            } catch (RuntimeException e) {
                log.warn("No se mandó el correo del DTE {} al emitirlo: {}", idDte, e.getMessage());
            }
        });
    }

    @PreDestroy
    void detener() {
        segundoPlano.shutdown();
    }

    private void mandar(DteDetalleDTO d, String correo) {
        Map<String, Object> emisor = d.json().get("emisor") instanceof Map<?, ?> m ? castear(m) : Map.of();
        String comercio = Texto.limpio(emisor.get("nombreComercial") == null ? null : emisor.get("nombreComercial").toString());
        if (comercio == null) comercio = String.valueOf(emisor.get("nombre"));
        String tipo = DtePdfService.NOMBRE_DTE.getOrDefault(d.tipoDte(), "Documento");
        String sello = d.selloRecibido() == null ? "pendiente: se asigna cuando Hacienda reciba el documento" : d.selloRecibido();
        String fecha = d.fecEmi() == null ? "" : d.fecEmi().format(DMY);
        String url = DtePdfService.urlConsulta(d.ambiente(), d.codigoGeneracion(), d.fecEmi() == null ? "" : d.fecEmi().toString());
        String saludo = Texto.limpio(d.receptorNombre()) == null ? "Hola:" : "Hola, " + d.receptorNombre().trim() + ":";
        String texto = saludo + "\n\n"
                + "Le enviamos su documento tributario electrónico (" + tipo + "), en PDF y en JSON.\n\n"
                + "Número de control: " + d.numeroControl() + "\n"
                + "Código de generación: " + d.codigoGeneracion() + "\n"
                + "Sello de recepción: " + sello + "\n"
                + "Fecha de emisión: " + fecha + "\n\n"
                + "Puede consultarlo en el Ministerio de Hacienda:\n" + url + "\n\n"
                + comercio + "\n";
        byte[] archivoPdf = pdf.generar(d, repo.unidades());
        byte[] archivoJson = json.writerWithDefaultPrettyPrinter().writeValueAsBytes(d.json());
        envio.enviar(correo, comercio, tipo + " " + d.numeroControl() + " · " + comercio, texto, List.of(
                new Adjunto(d.numeroControl() + ".pdf", "application/pdf", archivoPdf),
                new Adjunto(d.codigoGeneracion() + ".json", "application/json", archivoJson)));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castear(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }
}
