package com.ligiamanzano.salon.facturacion.firma;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;

@Slf4j
@Component
public class FirmadorDte {

    private static final String CABECERA = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"RS512\"}".getBytes(StandardCharsets.UTF_8));

    private final String ruta;
    private final String clave;
    private volatile Certificado certificado;
    private volatile String error;

    public FirmadorDte(@Value("${hacienda.certificado-ruta:}") String ruta, @Value("${hacienda.clave-privada:}") String clave) {
        this.ruta = ruta == null ? "" : ruta.trim();
        this.clave = clave == null ? "" : clave;
    }

    public record Certificado(String nit, PrivateKey llave) {}

    public boolean disponible() {
        if (ruta.isEmpty() || clave.isEmpty()) return false;
        try {
            certificado();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public String nit() {
        return certificado().nit();
    }

    public String firmar(String json) {
        String cuerpo = Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        String datos = CABECERA + "." + cuerpo;
        try {
            Signature firma = Signature.getInstance("SHA512withRSA");
            firma.initSign(certificado().llave());
            firma.update(datos.getBytes(StandardCharsets.US_ASCII));
            return datos + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(firma.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo firmar el documento con el certificado.", e);
        }
    }

    private Certificado certificado() {
        Certificado c = certificado;
        if (c != null) return c;
        synchronized (this) {
            if (certificado != null) return certificado;
            if (error != null) throw new IllegalStateException(error);
            try {
                certificado = leer();
                log.info("Certificado de Hacienda cargado para el NIT {}", certificado.nit());
                return certificado;
            } catch (IllegalStateException e) {
                error = e.getMessage();
                log.error("Certificado de Hacienda: {}", error);
                throw e;
            }
        }
    }

    private Certificado leer() {
        Document xml;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setExpandEntityReferences(false);
            xml = f.newDocumentBuilder().parse(Files.newInputStream(Path.of(ruta)));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo leer el archivo del certificado.");
        }
        Element raiz = xml.getDocumentElement();
        Element privada = hijo(raiz, "privateKey");
        String nit = texto(hijo(raiz, "nit"));
        String llave = texto(hijo(privada, "encodied"));
        String hash = texto(hijo(privada, "clave"));
        if (nit.isEmpty() || llave.isEmpty() || hash.isEmpty()) {
            throw new IllegalStateException("El archivo no tiene el formato del certificado de Hacienda.");
        }
        if (!"true".equalsIgnoreCase(texto(hijo(raiz, "activo")))) {
            throw new IllegalStateException("Hacienda tiene el certificado como inactivo.");
        }
        if (!sha512(clave).equalsIgnoreCase(hash)) {
            throw new IllegalStateException("La contraseña de la llave privada no coincide con el certificado.");
        }
        try {
            byte[] der = Base64.getMimeDecoder().decode(llave);
            return new Certificado(nit, KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der)));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("La llave privada del certificado no es válida.");
        }
    }

    static String sha512(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Element hijo(Element padre, String nombre) {
        if (padre == null) return null;
        for (Node n = padre.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && nombre.equals(e.getTagName())) return e;
        }
        return null;
    }

    private static String texto(Element e) {
        return e == null ? "" : e.getTextContent().trim();
    }
}
