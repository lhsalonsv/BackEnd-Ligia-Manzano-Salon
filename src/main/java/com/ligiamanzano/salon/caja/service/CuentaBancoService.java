package com.ligiamanzano.salon.caja.service;

import com.ligiamanzano.salon.caja.dto.CuentaBancoDTO;
import com.ligiamanzano.salon.caja.repository.CuentaBancoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CuentaBancoService {

    private static final Pattern DESPUES_DEL_BANCO = Pattern.compile("(?i)\\s*(cta\\.?\\s*cte\\.?|cuenta\\b|#).*$");

    private final CuentaBancoRepository repo;

    public List<CuentaBancoDTO> listar() {
        return repo.activas().stream().map(CuentaBancoService::convertirADTO).toList();
    }

    public Set<String> codigos() {
        return repo.activas().stream().map(CuentaBancoRepository.Cuenta::codigo).collect(Collectors.toSet());
    }

    static CuentaBancoDTO convertirADTO(CuentaBancoRepository.Cuenta c) {
        String nombre = DESPUES_DEL_BANCO.matcher(c.nombre()).replaceFirst("").trim();
        int numeral = c.nombre().indexOf('#');
        String digitos = (numeral < 0 ? "" : c.nombre().substring(numeral + 1)).replaceAll("\\D", "");
        String numero = digitos.length() < 4 ? null : "••••" + digitos.substring(digitos.length() - 4);
        return new CuentaBancoDTO(c.codigo(), nombre.isEmpty() ? c.nombre() : nombre, numero);
    }
}
