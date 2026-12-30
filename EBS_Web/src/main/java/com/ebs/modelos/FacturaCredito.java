/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ebs.modelos;

import com.ebs.modelos.cxc.FacturaCreditoTextos;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import lombok.Data;

/**
 * Factura a crédito de un cliente, tal como la clasifica
 * searmedica.v_cxc_factura, más el estado de la fila en la pantalla de
 * Control de Cuentas (marcada para cobro y monto a aplicar).
 *
 * @author Jorge Quesada Arias
 */
@Data
public class FacturaCredito implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idFactura;
    private Long idTipoFactura;
    private String numeroConsecutivo;
    private String clave;
    private Long idCliente;
    private String nombre;
    private BigDecimal total_comprobante;
    private BigDecimal monto_restante;
    private Long idEstado;
    private String estadoFactura;
    private Integer estado_credito;
    private String estado_credito_descripcion;
    private Date fechaFactura;
    private String plazoCredito;
    private Date fechaVencimiento;
    private Integer diasAtraso;
    /**
     * Situación de cobro según searmedica.v_cxc_factura: VIGENTE,
     * EN_PROCESO_HACIENDA, RECHAZADA_SIN_SUSTITUIR, SUSTITUIDA, ANULADA.
     */
    private String situacionCobro;
    /**
     * La factura entra en la deuda del cliente (vigente, en trámite o
     * rechazada sin sustituir).
     */
    private boolean cuentaDeuda;
    /**
     * Cuenta en la deuda y tiene saldo pendiente.
     */
    private boolean pendiente;
    private String consecutivoSustituta;
    private Date fechaBaseCredito;
    /**
     * Anterior al inicio de cartera (parámetro 29): histórico sin conciliar.
     */
    private boolean esHistorico;

    // Estado de la fila en la pantalla de cobro
    private boolean marcada;
    private BigDecimal montoAplicar;
    private String numeroTalonario;
    private String errorCobro;

    public FacturaCredito() {
    }

    /**
     * Se le puede aplicar un recibo: aprobada por Hacienda, no cancelada y con
     * saldo.
     */
    public boolean isCobrable() {
        return Long.valueOf(3L).equals(idEstado) && Integer.valueOf(0).equals(estado_credito == null ? 0 : estado_credito)
                && monto_restante != null && monto_restante.signum() > 0;
    }

    public boolean isRechazada() {
        return "RECHAZADA_SIN_SUSTITUIR".equals(situacionCobro);
    }

    public boolean isCancelada() {
        return cuentaDeuda && !pendiente;
    }

    public boolean isVencida() {
        return pendiente && fechaVencimiento != null && !aLocalDate(fechaVencimiento).isAfter(LocalDate.now());
    }

    /**
     * Días que faltan para el vencimiento (negativo si ya venció).
     */
    public long getDiasParaVencer() {
        if (fechaVencimiento == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(LocalDate.now(), aLocalDate(fechaVencimiento));
    }

    /**
     * Clase CSS de la etiqueta de atraso: verde al día, amarillo vence en 7
     * días o menos, naranja hasta 90 días de atraso, rojo más de 90, gris
     * cancelada o histórica.
     */
    public String getClaseAtraso() {
        if (!pendiente) {
            return "cxc-tag-gris";
        }
        if (esHistorico) {
            return "cxc-tag-gris";
        }
        long dias = getDiasParaVencer();
        if (dias > 7) {
            return "cxc-tag-verde";
        }
        if (dias > 0) {
            return "cxc-tag-amarillo";
        }
        return -dias > 90 ? "cxc-tag-rojo" : "cxc-tag-naranja";
    }

    public String getTextoAtraso() {
        if (!cuentaDeuda) {
            return "—";
        }
        if (!pendiente) {
            return "Cancelada";
        }
        long dias = getDiasParaVencer();
        if (dias > 0) {
            return "Vence en " + dias + (dias == 1 ? " día" : " días");
        }
        if (dias == 0) {
            return "Vence hoy";
        }
        return -dias + (dias == -1 ? " día" : " días");
    }

    public String getClaseSituacion() {
        if (situacionCobro == null) {
            return "cxc-tag-gris";
        }
        switch (situacionCobro) {
            case "VIGENTE":
                return esHistorico ? "cxc-tag-gris" : "cxc-tag-azul";
            case "RECHAZADA_SIN_SUSTITUIR":
            case "EN_PROCESO_HACIENDA":
                return "cxc-tag-amarillo";
            default:
                return "cxc-tag-gris";
        }
    }

    public String getSituacionDescripcion() {
        String texto = FacturaCreditoTextos.situacion(situacionCobro, consecutivoSustituta);
        return esHistorico && "VIGENTE".equals(situacionCobro) ? "Histórico" : texto;
    }

    public BigDecimal getSaldoDespues() {
        if (monto_restante == null) {
            return null;
        }
        return montoAplicar == null ? monto_restante : monto_restante.subtract(montoAplicar);
    }

    public String getFechaFacturaTexto() {
        return formatear(fechaFactura);
    }

    public String getFechaVencimientoTexto() {
        return formatear(fechaVencimiento);
    }

    private static String formatear(Date fecha) {
        return fecha == null ? "" : new SimpleDateFormat("dd/MM/yyyy").format(fecha);
    }

    private static LocalDate aLocalDate(Date fecha) {
        if (fecha instanceof java.sql.Date) {
            return ((java.sql.Date) fecha).toLocalDate();
        }
        return fecha.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

}
