package com.ligiamanzano.salon.promociones.service;

import com.ligiamanzano.salon.promociones.entity.PromocionEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class PromocionCalculo {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    public record Promocion(int idPromocion, String nombre, String tipo, BigDecimal valor, Short lleva, Short paga,
                            String alcance, Set<Integer> ids) {

        public boolean cubre(Articulo a) {
            Integer id = switch (alcance) {
                case PromocionEntity.PRODUCTO -> a.idProducto();
                case PromocionEntity.MARCA -> a.idMarca();
                case PromocionEntity.SERVICIO -> a.idServicio();
                default -> a.idEspecialidad();
            };
            return id != null && ids.contains(id);
        }
    }

    public record Articulo(Integer idProducto, Integer idMarca, Integer idServicio, Integer idEspecialidad) {}

    public record Linea(BigDecimal precioUnitario, BigDecimal precioCatalogo, int cantidad) {

        BigDecimal importe() {
            return precioUnitario.multiply(BigDecimal.valueOf(cantidad));
        }
    }

    private PromocionCalculo() {}

    //las líneas tienen que ser del mismo artículo; los montos van con IVA
    public static List<BigDecimal> descuentos(Promocion p, List<Linea> lineas) {
        if (PromocionEntity.LLEVA_PAGA.equals(p.tipo())) return repartirLoGratis(p, lineas);
        return lineas.stream().map(l -> dos(switch (p.tipo()) {
            case PromocionEntity.PORCENTAJE -> l.importe().multiply(p.valor()).divide(CIEN, 10, RoundingMode.HALF_UP);
            case PromocionEntity.MONTO -> l.precioUnitario().compareTo(p.valor()) > 0
                    ? p.valor().multiply(BigDecimal.valueOf(l.cantidad())) : CERO;
            //un servicio con precio "desde" rebaja lo mismo aunque se cobre más
            default -> l.precioCatalogo().subtract(p.valor()).max(CERO).multiply(BigDecimal.valueOf(l.cantidad()));
        })).toList();
    }

    //salen gratis las unidades más baratas y se reparten entre las líneas, así ninguna va a Hacienda en $0
    private static List<BigDecimal> repartirLoGratis(Promocion p, List<Linea> lineas) {
        int unidades = lineas.stream().mapToInt(Linea::cantidad).sum();
        int porRegalar = unidades / p.lleva() * (p.lleva() - p.paga());
        BigDecimal gratis = CERO;
        for (Linea l : lineas.stream().sorted(Comparator.comparing(Linea::precioUnitario)).toList()) {
            int deEsta = Math.min(porRegalar, l.cantidad());
            gratis = gratis.add(l.precioUnitario().multiply(BigDecimal.valueOf(deEsta)));
            porRegalar -= deEsta;
        }
        BigDecimal total = lineas.stream().map(Linea::importe).reduce(CERO, BigDecimal::add);
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal usado = CERO;
        for (int i = 0; i < lineas.size(); i++) {
            BigDecimal resto = gratis.subtract(usado);
            BigDecimal parte = i == lineas.size() - 1 || total.signum() == 0 ? resto
                    : dos(gratis.multiply(lineas.get(i).importe()).divide(total, 10, RoundingMode.HALF_UP)).min(resto);
            partes.add(dos(parte));
            usado = usado.add(parte);
        }
        return partes;
    }

    private static BigDecimal dos(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
