package com.ligiamanzano.salon.inventario.service;

final class UsoDeCatalogo {

    private UsoDeCatalogo() {}

    static String productos(long cuantos) {
        return cuantos == 1 ? "La usa 1 producto" : "La usan " + cuantos + " productos";
    }
}
