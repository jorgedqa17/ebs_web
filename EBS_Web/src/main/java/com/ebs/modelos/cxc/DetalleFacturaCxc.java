package com.ebs.modelos.cxc;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

/**
 * Encabezado de la factura que se muestra en la columna de detalle de Control
 * de Cuentas.
 *
 * @author Jorge Quesada Arias
 */
@Data
public class DetalleFacturaCxc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFactura;
    private Long idCliente;
    private String numeroConsecutivo;
    private String clave;
    private String tipoFactura;
    private Long idEstado;
    private String estado;
    private String situacionCobro;
    private String consecutivoSustituta;
    private Date fechaFactura;
    private Date fechaVencimiento;
    private Integer diasAtraso;
    private String plazoCredito;
    private BigDecimal total;
    private BigDecimal saldo;
    private boolean cancelada;
    private String agente;
    private String tienda;
    private String usuarioCreador;
    private String condicionVenta;
    private String medioPago;
    private Date fechaCancelacion;
    private String usuarioCancela;
    private boolean credito;
    private boolean historico;
    private String mensajeHacienda;

    public boolean isRechazada() {
        return "RECHAZADA_SIN_SUSTITUIR".equals(situacionCobro);
    }

    public boolean isCobrable() {
        return credito && Long.valueOf(3L).equals(idEstado) && !cancelada && saldo != null && saldo.signum() > 0;
    }

    public String getSituacionDescripcion() {
        return FacturaCreditoTextos.situacion(situacionCobro, consecutivoSustituta);
    }
}
