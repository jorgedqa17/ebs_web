package com.ebs.modelos.cxc;

import java.io.Serializable;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Resultado del buscador único de Control de Cuentas: un cliente o una
 * factura a crédito.
 *
 * @author Jorge Quesada Arias
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResultadoBusqueda implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String CLIENTE = "C";
    public static final String FACTURA = "F";

    /**
     * C = cliente, F = factura.
     */
    private String tipo;
    private Long id;
    private Long idCliente;
    private String titulo;
    private String detalle;
    private BigDecimal saldo;

    /**
     * Valor que viaja en el autocompletado: "C:281" o "F:175138".
     */
    public String getClave() {
        return tipo + ":" + id;
    }

    public boolean isEsFactura() {
        return FACTURA.equals(tipo);
    }
}
