package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.util.Documentos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DocumentoReceptor {

    private final boolean duiComoNit;

    public DocumentoReceptor(@Value("${hacienda.dui-como-nit:true}") boolean duiComoNit) {
        this.duiComoNit = duiComoNit;
    }

    public String tipo(String tipo) {
        return duiComoNit && Documentos.TIPO_DUI.equals(tipo) ? Documentos.TIPO_NIT : tipo;
    }

    public String numero(String tipo, String numero) {
        return Documentos.TIPO_DUI.equals(tipo) && numero != null ? numero.replace("-", "") : numero;
    }
}
