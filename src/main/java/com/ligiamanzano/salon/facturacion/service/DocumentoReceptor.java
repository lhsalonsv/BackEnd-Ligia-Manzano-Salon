package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.util.Documentos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DocumentoReceptor {

    private final boolean duiComoNit;
    private final boolean conGuion;

    public DocumentoReceptor(@Value("${hacienda.dui-como-nit:false}") boolean duiComoNit,
                             @Value("${hacienda.dui-con-guion:false}") boolean conGuion) {
        this.duiComoNit = duiComoNit;
        this.conGuion = conGuion;
    }

    public String tipo(String tipo) {
        return duiComoNit && Documentos.TIPO_DUI.equals(tipo) ? Documentos.TIPO_NIT : tipo;
    }

    public String numero(String tipo, String numero) {
        if (!Documentos.TIPO_DUI.equals(tipo) || numero == null) return numero;
        String digitos = numero.replace("-", "");
        return !duiComoNit && conGuion && digitos.length() == 9 ? digitos.substring(0, 8) + "-" + digitos.substring(8) : digitos;
    }
}
