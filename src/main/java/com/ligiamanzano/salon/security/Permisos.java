package com.ligiamanzano.salon.security;

public final class Permisos {

    private Permisos() {}

    public static final String ADMIN            = "hasRole('ADMINISTRADOR')";
    public static final String TODOS            = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA','CONTADOR','AUDITOR')";
    public static final String CAJA             = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA')";
    public static final String RECEPCION        = "hasRole('RECEPCIONISTA')";
    public static final String PERSONAL_LECTURA = "hasAnyRole('ADMINISTRADOR','CONTADOR','AUDITOR')";
    public static final String AJUSTE_INVENTARIO = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA','CONTADOR')";
    public static final String AGENDA_LECTURA   = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA','AUDITOR')";
    public static final String REGISTRO_COMPRAS = "hasAnyRole('ADMINISTRADOR','CONTADOR')";
    public static final String CATALOGOS        = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA')";
    public static final String CONTABILIDAD     = "hasAnyRole('ADMINISTRADOR','CONTADOR','AUDITOR')";
    public static final String LECTURA_CONTABLE = "hasAnyRole('ADMINISTRADOR','CONTADOR','AUDITOR')";
    public static final String FACTURACION      = "hasAnyRole('ADMINISTRADOR','RECEPCIONISTA','CONTADOR')";
    public static final String NOTA_CREDITO     = "hasAnyRole('ADMINISTRADOR','CONTADOR')";
    public static final String REPORTES         = "hasAnyRole('ADMINISTRADOR','CONTADOR','AUDITOR')";
}
