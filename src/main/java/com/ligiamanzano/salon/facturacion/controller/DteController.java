package com.ligiamanzano.salon.facturacion.controller;

import com.ligiamanzano.salon.facturacion.dto.CorreoEnviadoDTO;
import com.ligiamanzano.salon.facturacion.dto.CorreoRequest;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.DtesDTO;
import com.ligiamanzano.salon.facturacion.dto.InvalidacionRequest;
import com.ligiamanzano.salon.facturacion.dto.NotaCreditoRequest;
import com.ligiamanzano.salon.facturacion.dto.ReenvioRequest;
import com.ligiamanzano.salon.facturacion.service.CorreoDteService;
import com.ligiamanzano.salon.facturacion.service.DteConsultaService;
import com.ligiamanzano.salon.facturacion.service.InvalidacionService;
import com.ligiamanzano.salon.facturacion.service.NotaCreditoService;
import com.ligiamanzano.salon.facturacion.service.ReenvioService;
import com.ligiamanzano.salon.facturacion.service.TransmisionService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dtes")
@PreAuthorize(Permisos.TODOS)
@RequiredArgsConstructor
public class DteController {

    private final DteConsultaService service;
    private final NotaCreditoService notasCredito;
    private final InvalidacionService invalidaciones;
    private final TransmisionService transmision;
    private final ReenvioService reenvios;
    private final CorreoDteService correos;

    @GetMapping
    public DtesDTO listar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                          @RequestParam(required = false) String buscar) {
        return service.listar(fecha, desde, hasta, buscar);
    }

    @GetMapping("/{id}")
    public DteDetalleDTO obtener(@PathVariable int id) {
        return service.obtener(id);
    }

    @PostMapping("/{id}/invalidar")
    @PreAuthorize(Permisos.RECEPCION)
    public DteDetalleDTO invalidar(@PathVariable int id, @RequestBody InvalidacionRequest dto) {
        return invalidaciones.invalidar(id, dto);
    }

    @PostMapping("/{id}/nota-credito")
    @PreAuthorize(Permisos.NOTA_CREDITO)
    public ResponseEntity<DteDetalleDTO> notaCredito(@PathVariable int id, @RequestBody NotaCreditoRequest dto) {
        DteDetalleDTO nc = notasCredito.emitir(id, dto);
        DteDetalleDTO respuesta = transmision.transmitir(nc.idDte()).isPresent() ? service.obtener(nc.idDte()) : nc;
        correos.enviarAlEmitir(nc.idDte());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @PostMapping("/{id}/reenviar")
    @PreAuthorize(Permisos.FACTURACION)
    public DteDetalleDTO reenviar(@PathVariable int id, @RequestBody(required = false) ReenvioRequest dto) {
        transmision.transmitir(reenvios.corregir(id, dto));
        correos.enviarAlEmitir(id);
        return service.obtener(id);
    }

    @PostMapping("/{id}/emitir-nuevo")
    @PreAuthorize(Permisos.FACTURACION)
    public ResponseEntity<DteDetalleDTO> emitirNuevo(@PathVariable int id, @RequestBody(required = false) ReenvioRequest dto) {
        int nuevo = reenvios.emitirNuevo(id, dto);
        transmision.transmitir(nuevo);
        correos.enviarAlEmitir(nuevo);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.obtener(nuevo));
    }

    @PostMapping("/{id}/correo")
    @PreAuthorize(Permisos.FACTURACION)
    public CorreoEnviadoDTO correo(@PathVariable int id, @RequestBody(required = false) CorreoRequest dto) {
        return correos.enviar(id, dto);
    }
}
