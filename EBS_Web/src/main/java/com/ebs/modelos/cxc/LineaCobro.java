package com.ebs.modelos.cxc;

import java.io.Serializable;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Una factura dentro de un cobro: genera exactamente un recibo por el monto
 * indicado (regla 1:1, sin saldo a favor).
 *
 * @author Jorge Quesada Arias
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LineaCobro implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFactura;
    private String numeroConsecutivo;
    private BigDecimal monto;
    /**
     * Número del recibo de talonario (solo cuando el cobro es de talonario).
     */
    private String numeroTalonario;
}
