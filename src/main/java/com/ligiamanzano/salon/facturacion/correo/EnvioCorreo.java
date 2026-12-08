package com.ligiamanzano.salon.facturacion.correo;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.util.List;

@Component
public class EnvioCorreo {

    public record Adjunto(String nombre, String tipo, byte[] contenido) {}

    private final ObjectProvider<JavaMailSender> mail;
    private final String host;
    private final String remitente;

    public EnvioCorreo(ObjectProvider<JavaMailSender> mail, @Value("${spring.mail.host:}") String host,
                       @Value("${salon.correo.remitente:}") String remitente) {
        this.mail = mail;
        this.host = host == null ? "" : host.trim();
        this.remitente = remitente == null ? "" : remitente.trim();
    }

    public boolean disponible() {
        return !host.isEmpty() && !remitente.isEmpty() && mail.getIfAvailable() != null;
    }

    public void enviar(String para, String nombreRemitente, String asunto, String texto, List<Adjunto> adjuntos) {
        JavaMailSender sender = mail.getObject();
        try {
            MimeMessage mensaje = sender.createMimeMessage();
            MimeMessageHelper m = new MimeMessageHelper(mensaje, true, "UTF-8");
            m.setFrom(remitente, nombreRemitente);
            m.setTo(para);
            m.setSubject(asunto);
            m.setText(texto, false);
            for (Adjunto a : adjuntos) {
                m.addAttachment(a.nombre(), new ByteArrayResource(a.contenido()), a.tipo());
            }
            sender.send(mensaje);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("No se pudo armar el correo: " + e.getMessage(), e);
        } catch (MailException e) {
            throw new IllegalStateException("El servidor de correo no lo aceptó: " + e.getMessage(), e);
        }
    }
}
