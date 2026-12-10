package com.ligiamanzano.salon.facturacion.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record DteDetalleDTO(
        Integer idDte,
        String tipoDte,
        String numeroControl,
        String codigoGeneracion,
        String estado,
        LocalDate fecEmi,
        @JsonFormat(pattern = "HH:mm:ss") LocalTime horEmi,
        String receptorNombre,
        BigDecimal totalPagar,
        Integer idVenta,
        Integer idDteRelacionado,
        Integer idCliente,
        String ambiente,
        String selloRecibido,
        OffsetDateTime fhProcesamiento,
        String receptorCorreo,
        OffsetDateTime correoEnviadoEn,
        String cobradoPor,
        BigDecimal totalGravada,
        BigDecimal totalIva,
        BigDecimal ivaRetenido,
        List<Linea> lineas,
        List<Pago> pagos,
        Plazo anulacion,
        Plazo notaCredito,
        List<NotaCredito> notasCredito,
        Relacionado relacionado,
        Invalidacion invalidacion,
        Referencia reemplazaA,
        Rechazo rechazo,
        Referencia emitidoDeNuevo,
        Responsable responsable,
        Ubicacion ubicacion,
        Map<String, Object> json
) {

    public record Linea(Integer idDetalleVenta, String tipo, String descripcion, BigDecimal cantidad, BigDecimal precioUni,
                        BigDecimal montoDescu, BigDecimal venta, String empleado, long acreditada) {}

    public record Pago(Short idFormaPago, String nombre, BigDecimal monto, boolean pideReferencia) {}

    public record Plazo(LocalDate hasta, String bloqueo) {}

    public record NotaCredito(Integer idDte, String numeroControl, String estado, LocalDate fecEmi, BigDecimal totalPagar) {}

    public record Relacionado(Integer idDte, String tipoDte, String numeroControl, String codigoGeneracion, LocalDate fecEmi) {}

    public record Referencia(Integer idDte, String numeroControl) {}

    public record Invalidacion(Short tipoAnulacion, String motivo, String estado, OffsetDateTime fecha, String responsable,
                               String solicitante, Referencia reemplazo) {}

    public record Rechazo(String descripcionMsg, List<String> observaciones, OffsetDateTime rechazadoEn, OffsetDateTime corregirHasta) {}

    public record Responsable(String nombre, String tipoDocumento, String numDocumento) {}

    public record Ubicacion(String emisor, String receptor) {}
}
