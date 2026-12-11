package com.powersystem.utilitario;

import java.math.BigDecimal;

/**
 * Convierte porcentajes a factor decimal de forma exacta (sin Float).
 * Ej: 2 -> 0.02, 13 -> 0.13, 1.75 -> 0.0175.
 */
public final class PorcentajeUtil {

    private static final BigDecimal CIEN = new BigDecimal("100");

    private PorcentajeUtil() {
    }

    public static BigDecimal factor(Object porcentaje) {
        return new BigDecimal(porcentaje.toString().trim()).divide(CIEN);
    }

    /**
     * Misma fórmula de antes (Float). Solo para recalcular documentos ya emitidos (anulaciones, notas) y que los montos
     * coincidan con los que quedaron guardados en la factura original.
     */
    public static BigDecimal factorHistorico(Object porcentaje) {
        return new BigDecimal(Float.parseFloat(porcentaje.toString()) / 100f);
    }

    public static BigDecimal factor(Object porcentaje, boolean historico) {
        return historico ? factorHistorico(porcentaje) : factor(porcentaje);
    }
}
