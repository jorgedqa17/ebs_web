package com.ebs.modelos.cxc;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

/**
 * Cliente con saldo pendiente en la cartera de crédito (una fila de la vista
 * Cartera de Control de Cuentas). Los montos vienen de
 * searmedica.v_cxc_factura.
 *
 * @author Jorge Quesada Arias
 */
@Data
public class ClienteSaldo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Cliente; -1 agrupa las facturas a crédito que no tienen cliente.
     */
    private Long idCliente;
    private String cedula;
    private String nombre;
    private BigDecimal saldo = BigDecimal.ZERO;
    private BigDecimal vencido = BigDecimal.ZERO;
    private BigDecimal venceSieteDias = BigDecimal.ZERO;
    /**
     * Saldo por tramo de antigüedad: 0 al día, 1 de 0 a 30 días, 2 de 31 a 60,
     * 3 de 61 a 90, 4 más de 90, 5 histórico sin conciliar.
     */
    private BigDecimal[] tramos = new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    private BigDecimal rechazadas = BigDecimal.ZERO;
    private int cantidadRechazadas;
    private int facturasPendientes;
    private int maximoAtraso;
    private Date ultimoAbono;

    public BigDecimal getMasNoventa() {
        return tramos[4].add(tramos[5]);
    }

    public BigDecimal getTramo(int tramo) {
        return tramos[tramo];
    }

    public boolean isSinCliente() {
        return idCliente != null && idCliente < 0;
    }
}
