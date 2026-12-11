package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Documentos;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.ReenvioRequest;
import com.ligiamanzano.salon.facturacion.repository.DteConsultaRepository;
import com.ligiamanzano.salon.facturacion.repository.ReenvioRepository;
import com.ligiamanzano.salon.facturacion.repository.ReenvioRepository.ParaReenviar;
import com.ligiamanzano.salon.ventas.repository.VentaConsultaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ReenvioService {

    private static final String FACTURA = "01";
    private static final Set<String> RELEEN_LA_FICHA = Set.of(DteService.CREDITO_FISCAL, DteService.NOTA_CREDITO);
    private static final String DUI = "13";
    private static final String NIT = "36";
    private static final Set<String> TIPOS_FACTURA = Set.of(NIT, DUI, "02", "03", "37");
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern NIT_DIGITOS = Pattern.compile("^(\\d{9}|\\d{14})$");

    private final ReenvioRepository repo;
    private final DteConsultaRepository consultas;
    private final BitacoraService bitacora;
    private final JsonMapper json;
    private final DocumentoReceptor documentos;
    private final DteService dtes;
    private final VentaConsultaRepository ventas;
    private final ContingenciaService contingencias;

    @Transactional
    public int corregir(int idDte, ReenvioRequest dto) {
        ParaReenviar d = repo.bloquear(idDte).orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento."));
        if (!"RECHAZADO".equals(d.estado())) {
            throw new ConflictoException("Solo se reenvía un documento rechazado por Hacienda.", "ESTADO_INVALIDO", null);
        }
        if (vencido(idDte)) {
            throw new ConflictoException("Venció el plazo para corregir este documento (24 h).", "FUERA_DE_PLAZO", null);
        }
        if (ContingenciaService.enContingencia(json.readTree(d.json()))) {
            contingencias.alEnvioNormal(idDte, d.json());
            d = repo.bloquear(idDte).orElseThrow();
        }
        if (DteService.NOTA_CREDITO.equals(d.tipoDte())) {
            ObjectNode raiz = (ObjectNode) json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(d.json());
            if (DteService.ivaSoloEnTributos(raiz)) {
                repo.cambiarJson(idDte, json.writeValueAsString(raiz));
                d = repo.bloquear(idDte).orElseThrow();
            }
        }
        aplicar(d, dto);
        bitacora.registrar(BitacoraService.HACIENDA, "REENVIAR", "DTE", d.numeroControl(),
                "Se corrigió y se reenvió a Hacienda el documento " + d.numeroControl());
        return idDte;
    }

    @Transactional
    public int emitirNuevo(int idDte, ReenvioRequest dto) {
        ParaReenviar d = repo.bloquear(idDte).orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento."));
        if (!"RECHAZADO".equals(d.estado())) {
            throw new ConflictoException("Solo se emite de nuevo un documento rechazado por Hacienda.", "ESTADO_INVALIDO", null);
        }
        if (DteService.NOTA_CREDITO.equals(d.tipoDte())) {
            throw new ConflictoException("Solo una factura o un crédito fiscal se emite de nuevo.", "ESTADO_INVALIDO", null);
        }
        consultas.emitidoDeNuevo(idDte).ifPresent(nuevo -> {
            throw new ConflictoException("Ya se emitió de nuevo como " + nuevo.numeroControl() + ".", "ESTADO_INVALIDO", null);
        });
        if (!vencido(idDte)) {
            throw new ConflictoException("Todavía está a tiempo de corregirlo: use «Corregir y reenviar».", "EN_PLAZO", null);
        }
        DteService.Emitido nuevo = dtes.emitirDeNuevo(idDte);
        aplicar(repo.bloquear(nuevo.idDte()).orElseThrow(), dto);
        bitacora.registrar(BitacoraService.HACIENDA, "EMITIR_NUEVO", "DTE", nuevo.numeroControl(),
                "Se emitió de nuevo el documento rechazado " + d.numeroControl() + " como " + nuevo.numeroControl());
        return nuevo.idDte();
    }

    private boolean vencido(int idDte) {
        return consultas.rechazo(idDte).map(DteDetalleDTO.Rechazo::corregirHasta)
                .filter(hasta -> hasta != null && hasta.isBefore(OffsetDateTime.now()))
                .isPresent();
    }

    private void aplicar(ParaReenviar d, ReenvioRequest dto) {
        int idDte = d.idDte();
        ReenvioRequest.Receptor r = dto == null ? null : dto.receptor();
        if (r == null && RELEEN_LA_FICHA.contains(d.tipoDte()) && d.idCliente() != null) {
            releerCliente(d);
        } else if (r == null) {
            repo.volverAPendiente(idDte);
        } else {
            boolean factura = FACTURA.equals(d.tipoDte());
            String nombre = Texto.limpio(r.nombre());
            String tipo = Texto.limpio(r.tipoDocumento());
            String numero = Texto.limpio(r.numDocumento());
            String correo = Texto.limpio(r.correo());
            validar(factura, nombre, tipo, numero, correo);
            JsonNode raiz = json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(d.json());
            ObjectNode receptor = raiz.get("receptor") instanceof ObjectNode o ? o : nuevoReceptor((ObjectNode) raiz);
            receptor.put("nombre", nombre);
            receptor.put("correo", correo);
            String tipoEnviado = factura ? documentos.tipo(tipo) : null;
            String numeroEnviado = factura ? documentos.numero(tipo, numero) : numero;
            if (factura) {
                receptor.put("tipoDocumento", tipoEnviado);
                receptor.put("numDocumento", numeroEnviado);
            } else {
                receptor.put("nit", numeroEnviado);
            }
            repo.corregir(idDte, json.writeValueAsString(raiz), tipoEnviado, numeroEnviado, null, nombre, correo);
        }
    }

    private void releerCliente(ParaReenviar d) {
        VentaConsultaRepository.Cliente cliente = ventas.cliente(d.idCliente()).orElseThrow();
        String problema = cliente.documentoInvalido() != null
                ? "El " + cliente.documentoInvalido() + " de " + cliente.nombre() + " no existe: corríjalo en Clientes antes de reenviar."
                : cliente.faltanParaCredito().isEmpty() ? null
                : cliente.nombre() + " no tiene " + Texto.enumerar(cliente.faltanParaCredito()) + ": complételos en Clientes.";
        if (problema != null) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", Map.of("cliente", problema));
        }
        boolean nota = DteService.NOTA_CREDITO.equals(d.tipoDte());
        Map<String, Object> receptor = (nota ? dtes.receptorNotaCreditoDe(d.idCliente()) : dtes.receptorCreditoDe(d.idCliente()))
                .orElseThrow();
        ObjectNode raiz = (ObjectNode) json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(d.json());
        raiz.set("receptor", json.valueToTree(receptor));
        repo.corregir(d.idDte(), json.writeValueAsString(raiz), nota ? NIT : null,
                (String) receptor.get(nota ? "numDocumento" : "nit"), (String) receptor.get("nrc"),
                (String) receptor.get("nombre"), (String) receptor.get("correo"));
    }

    private void validar(boolean factura, String nombre, String tipo, String numero, String correo) {
        Map<String, String> campos = new LinkedHashMap<>();
        if (nombre == null && !factura) campos.put("receptor-nombre", "Escriba el nombre o la razón social.");
        else if (nombre != null && nombre.length() > 250) campos.put("receptor-nombre", "Máximo 250 caracteres.");
        if (factura) {
            if ((tipo == null) != (numero == null)) {
                campos.put(tipo == null ? "receptor-tipo" : "receptor-numero", "El tipo y el número de documento van juntos.");
            } else if (tipo != null && !TIPOS_FACTURA.contains(tipo)) {
                campos.put("receptor-tipo", "Ese tipo de documento no existe.");
            }
        } else if (!NIT.equals(tipo)) {
            campos.put("receptor-tipo", "El crédito fiscal y la nota de crédito van con el NIT.");
        }
        if (!campos.containsKey("receptor-tipo") && numero != null) {
            if (DUI.equals(tipo) && !duiConOSinGuion(numero)) {
                campos.put("receptor-numero", numero.matches("^\\d{8}-?\\d$") ? Documentos.DUI_INVALIDO : "DUI con formato 00000000-0 o 000000000");
            } else if (NIT.equals(tipo) && !NIT_DIGITOS.matcher(numero).matches()) {
                campos.put("receptor-numero", "El NIT va sin guiones, con 14 o 9 dígitos.");
            } else if (NIT.equals(tipo) && !Documentos.nitHomologadoValido(numero)) {
                campos.put("receptor-numero", Documentos.NIT_INVALIDO);
            } else if (numero.length() > 25) {
                campos.put("receptor-numero", "Máximo 25 caracteres.");
            }
        } else if (!factura && numero == null && !campos.containsKey("receptor-tipo")) {
            campos.put("receptor-numero", "Escriba el NIT.");
        }
        if (correo != null && (correo.length() > 100 || !CORREO.matcher(correo).matches())) {
            campos.put("receptor-correo", "Ese correo no es válido.");
        }
        if (!campos.isEmpty()) throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", campos);
    }

    private static boolean duiConOSinGuion(String numero) {
        return numero.matches("^\\d{9}$")
                ? Documentos.duiValido(numero.substring(0, 8) + "-" + numero.charAt(8))
                : Documentos.duiValido(numero);
    }

    private static ObjectNode nuevoReceptor(ObjectNode raiz) {
        ObjectNode r = raiz.putObject("receptor");
        for (String campo : new String[]{"tipoDocumento", "numDocumento", "nrc", "nombre", "codActividad", "descActividad", "direccion",
                "telefono", "correo"}) {
            r.putNull(campo);
        }
        return r;
    }
}
