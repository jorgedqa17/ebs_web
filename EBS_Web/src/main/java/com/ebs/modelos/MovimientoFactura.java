package com.ebs.modelos;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import lombok.Data;

/**
 * Un movimiento de la bitácora searmedica.factura_movimiento.
 *
 * @author Jorge Quesada Arias
 */
@Data
public class MovimientoFactura implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Map<String, String> TIPOS = new HashMap<>();

    static {
        TIPOS.put("EMISION", "Emisión");
        TIPOS.put("SUSTITUIDA", "Sustituida");
        TIPOS.put("RESPUESTA_HACIENDA", "Hacienda");
        TIPOS.put("CAMBIO_ESTADO", "Cambio de estado");
        TIPOS.put("ABONO", "Abono");
        TIPOS.put("ABONO_ANULADO", "Abono anulado");
        TIPOS.put("RECIBO_ACTUALIZADO", "Recibo modificado");
        TIPOS.put("CANCELADA", "Cancelada");
        TIPOS.put("REABIERTA", "Reabierta");
        TIPOS.put("ANULACION", "Anulación");
        TIPOS.put("NOTA_CREDITO", "Nota de crédito");
        TIPOS.put("NOTA_CREDITO_ESTADO", "Nota de crédito: estado");
        TIPOS.put("NOTA_CREDITO_ACTUALIZADA", "Nota de crédito modificada");
        TIPOS.put("NOTA_DEBITO", "Nota de débito");
        TIPOS.put("NOTA_DEBITO_ESTADO", "Nota de débito: estado");
        TIPOS.put("NOTA_DEBITO_ACTUALIZADA", "Nota de débito modificada");
        TIPOS.put("RETENCION_RENTA", "Retención de renta");
        TIPOS.put("INCLUIDA_EN_CIERRE", "Cierre");
        TIPOS.put("ABONO_EN_CIERRE", "Abono en cierre");
        TIPOS.put("AJUSTE_TOTAL", "Ajuste de total");
        TIPOS.put("CAMBIO_SALDO", "Cambio de saldo");
        TIPOS.put("CONSECUTIVO", "Consecutivo");
        TIPOS.put("DATOS_ACTUALIZADOS", "Datos modificados");
    }

    private Long idMovimiento;
    private Date fecha;
    private String tipo;
    private String descripcion;
    /**
     * Efecto sobre el saldo: positivo aumenta la deuda, negativo la disminuye.
     */
    private BigDecimal monto;
    private BigDecimal saldoAnterior;
    private BigDecimal saldoPosterior;
    private String estadoAnterior;
    private String estadoPosterior;
    private String documentoTipo;
    private String documentoNumero;
    private String login;
    /**
     * EBS_WEB, PROCESO (servicios, auditoría, SQL) o HISTORICO (carga inicial).
     */
    private String origen;
    /**
     * Detalle en JSON (datos del documento o cambios campo a campo).
     */
    private String detalle;
    private Date registradoEn;

    public String getTipoDescripcion() {
        String descripcion = TIPOS.get(tipo);
        return descripcion == null ? tipo : descripcion;
    }

    public boolean isTieneDetalle() {
        return detalle != null && !detalle.trim().isEmpty();
    }
}
