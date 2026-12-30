package com.ebs.modelos.cxc;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.Data;

/**
 * Indicadores de la cartera de crédito. Se calculan sumando los clientes con
 * saldo, así la cartera sale de una sola consulta.
 *
 * @author Jorge Quesada Arias
 */
@Data
public class ResumenCartera implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String[] NOMBRES_TRAMOS = {"Al día", "0-30 días", "31-60 días", "61-90 días", "+90 días", "Histórico"};

    private BigDecimal porCobrar = BigDecimal.ZERO;
    private BigDecimal vencido = BigDecimal.ZERO;
    private BigDecimal venceSieteDias = BigDecimal.ZERO;
    private BigDecimal rechazadas = BigDecimal.ZERO;
    private int cantidadRechazadas;
    private BigDecimal cobradoMes = BigDecimal.ZERO;
    private int clientes;
    private BigDecimal[] tramos = new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};

    public static ResumenCartera calcular(List<ClienteSaldo> clientes, BigDecimal cobradoMes) {
        ResumenCartera r = new ResumenCartera();
        r.cobradoMes = cobradoMes == null ? BigDecimal.ZERO : cobradoMes;
        for (ClienteSaldo c : clientes) {
            r.clientes++;
            r.porCobrar = r.porCobrar.add(c.getSaldo());
            r.vencido = r.vencido.add(c.getVencido());
            r.venceSieteDias = r.venceSieteDias.add(c.getVenceSieteDias());
            r.rechazadas = r.rechazadas.add(c.getRechazadas());
            r.cantidadRechazadas += c.getCantidadRechazadas();
            for (int i = 0; i < r.tramos.length; i++) {
                r.tramos[i] = r.tramos[i].add(c.getTramos()[i]);
            }
        }
        return r;
    }

    public BigDecimal getTramo(int tramo) {
        return tramos[tramo];
    }

    public String getNombreTramo(int tramo) {
        return NOMBRES_TRAMOS[tramo];
    }

    /**
     * Ancho del tramo en la barra de antigüedad (porcentaje del total, mínimo
     * 6 % para que siempre se pueda hacer clic).
     */
    public BigDecimal getAnchoTramo(int tramo) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal t : tramos) {
            total = total.add(t);
        }
        if (total.signum() <= 0 || tramos[tramo].signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal ancho = tramos[tramo].multiply(new BigDecimal("100")).divide(total, 1, RoundingMode.HALF_UP);
        return ancho.max(new BigDecimal("6"));
    }

    public BigDecimal getPorcentajeTramo(int tramo) {
        if (porCobrar.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return tramos[tramo].multiply(new BigDecimal("100")).divide(porCobrar, 1, RoundingMode.HALF_UP);
    }
}
