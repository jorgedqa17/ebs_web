package com.ebs.modelos;

import java.io.Serializable;
import java.util.Date;
import lombok.Getter;
import lombok.Setter;

/** Fila de {@code searmedica.auditoria_hacienda} para la pantalla "Auditoría Hacienda". */
@Getter
@Setter
public class HallazgoAuditoria implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idHallazgo;
    private String entidad;
    private String idEntidad;
    private String nombreEntidad;
    private String regla;
    private String origen;
    private String codigoRechazo;
    private String severidad;
    private Integer rechazos;
    private Date ultimoRechazo;
    private Integer ventas90d;
    private String motivo;
    private String campo;
    private String valorActual;
    private String valorPropuesto;
    private String propuesta;
    private String candidatos;
    private String evidencia;
    private boolean propuestaAplicable;
    private String estado;
    private Date ultimaDeteccion;
    private Date fechaEstado;
    private String usuarioEstado;
    private String comentario;
    private String valorAnterior;
    private String valorAplicado;

    /** Nombre de la regla en lenguaje llano para el encargado. */
    public String getTitulo() {
        switch (regla == null ? "" : regla) {
            case "CABYS_INEXISTENTE":
                return "El CAByS no existe en Hacienda";
            case "CABYS_FORMATO":
                return "El CAByS no tiene 13 dígitos";
            case "CABYS_SIN_DATO":
                return "El producto no tiene CAByS";
            case "EXENTO_SIN_TARIFA":
                return "Producto exento sin tarifa";
            case "EXENTO_CON_IMPUESTO":
                return "Producto exento con datos de impuesto incoherentes";
            case "TARIFA_VS_CABYS":
                return "La tarifa no coincide con la del CAByS";
            case "TARIFA_NO_PERMITIDA":
                return "Tarifa transitoria en un producto";
            case "LINEA_TARIFA_DISTINTA":
                return "Se facturó con otra tarifa";
            case "MEDICAMENTO_SIN_REGISTRO":
                return "Falta registro de medicamento";
            case "ALCOHOL_SIN_REGISTRO":
                return "Falta registro de bebida alcohólica";
            case "AGRO_1PCT":
                return "Insumo agropecuario al 1%";
            case "CLIENTE_CEDULA":
                return "Cédula del cliente sin registro";
            case "CLIENTE_OMISO":
                return "Cliente omiso o moroso";
            case "CLIENTE_SIN_ACTIVIDAD":
                return "Cliente sin actividad económica";
            case "CLIENTE_ACTIVIDAD_INACTIVA":
                return "Actividad del cliente no activa en Hacienda";
            case "CLIENTE_DIRECCION":
                return "Dirección del cliente no concuerda";
            case "FACTURA_RECHAZADA":
                return "Factura rechazada por Hacienda";
            case "RECHAZO_NUEVO":
                return "Rechazo sin causa reconocida";
            default:
                return regla;
        }
    }

    public String getEntidadTexto() {
        return "PRODUCTO".equals(entidad) ? "Producto" : "CLIENTE".equals(entidad) ? "Cliente" : "Factura";
    }

    public String getOrigenTexto() {
        return "RECHAZO_DIA".equals(origen) ? "Rechazo reciente" : "AMBOS".equals(origen) ? "Rechazo y revisión" : "Revisión nocturna";
    }

    /** Clase CSS de la insignia de prioridad (el texto siempre acompaña al color). */
    public String getClaseSeveridad() {
        return "ALTA".equals(severidad) ? "aud-alta" : "MEDIA".equals(severidad) ? "aud-media" : "aud-baja";
    }

    public String getSeveridadTexto() {
        return "ALTA".equals(severidad) ? "Prioridad alta" : "MEDIA".equals(severidad) ? "Prioridad media" : "Prioridad baja";
    }

    public boolean isPendiente() {
        return "PENDIENTE".equals(estado);
    }

    public boolean isAplicado() {
        return "APLICADO".equals(estado);
    }
}
