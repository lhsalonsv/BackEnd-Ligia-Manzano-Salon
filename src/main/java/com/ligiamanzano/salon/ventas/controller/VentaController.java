package com.ligiamanzano.salon.ventas.controller;

import com.ligiamanzano.salon.facturacion.service.CorreoDteService;
import com.ligiamanzano.salon.facturacion.service.TransmisionService;
import com.ligiamanzano.salon.facturacion.service.TransmisionService.Resultado;
import com.ligiamanzano.salon.security.Permisos;
import com.ligiamanzano.salon.ventas.dto.DteVentaDTO;
import com.ligiamanzano.salon.ventas.dto.VentaDTO;
import com.ligiamanzano.salon.ventas.dto.VentaRequest;
import com.ligiamanzano.salon.ventas.service.VentaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ventas")
@PreAuthorize(Permisos.CAJA)
@RequiredArgsConstructor
public class VentaController {

    private final VentaService service;
    private final TransmisionService transmision;
    private final CorreoDteService correos;

    @PostMapping
    public ResponseEntity<VentaDTO> cobrar(@RequestBody VentaRequest dto) {
        VentaDTO venta = service.cobrar(dto);
        VentaDTO respuesta = transmision.transmitir(venta.dte().idDte())
                .map(r -> conRespuesta(venta, r))
                .orElse(venta);
        correos.enviarAlEmitir(venta.dte().idDte());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    private static VentaDTO conRespuesta(VentaDTO v, Resultado r) {
        DteVentaDTO d = v.dte();
        return new VentaDTO(v.idVenta(), v.tipoDte(), v.subtotalSinIva(), v.iva(), v.descuento(), v.total(), v.cambio(),
                new DteVentaDTO(d.idDte(), d.tipoDte(), d.numeroControl(), d.codigoGeneracion(), r.estado(),
                        r.selloRecibido(), d.fecEmi(), d.horEmi()));
    }
}
