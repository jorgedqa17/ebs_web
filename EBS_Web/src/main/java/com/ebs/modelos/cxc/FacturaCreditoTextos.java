package com.ebs.modelos.cxc;

/**
 * Textos compartidos por las vistas de Control de Cuentas.
 *
 * @author Jorge Quesada Arias
 */
public final class FacturaCreditoTextos {

    private FacturaCreditoTextos() {
    }

    public static String situacion(String situacionCobro, String consecutivoSustituta) {
        if (situacionCobro == null) {
            return "";
        }
        switch (situacionCobro) {
            case "VIGENTE":
                return "Vigente";
            case "EN_PROCESO_HACIENDA":
                return "En trámite en Hacienda";
            case "RECHAZADA_SIN_SUSTITUIR":
                return "Rechazada: sustituir";
            case "SUSTITUIDA":
                return "Sustituida por " + (consecutivoSustituta == null ? "otro documento" : consecutivoSustituta);
            case "ANULADA":
                return "Anulada";
            default:
                return "No aplica";
        }
    }
}
