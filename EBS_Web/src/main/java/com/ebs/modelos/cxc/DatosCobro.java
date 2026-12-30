package com.ebs.modelos.cxc;

import java.io.Serializable;
import lombok.Data;

/**
 * Datos comunes a todos los recibos de un cobro.
 *
 * @author Jorge Quesada Arias
 */
@Data
public class DatosCobro implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idCliente;
    private Long idMedioPago;
    private String referencia;
    /**
     * Texto del concepto; vacío = "Abono factura {consecutivo}" en cada recibo.
     */
    private String concepto;
    /**
     * true = recibos de talonario (número manual por línea).
     */
    private boolean talonario;
    private String login;
}
