package com.ebs.recibos.servicios;

import com.ebs.exception.ExcepcionManager;
import com.ebs.modelos.cxc.ClienteSaldo;
import com.ebs.modelos.cxc.DetalleFacturaCxc;
import com.ebs.modelos.cxc.ResultadoBusqueda;
import com.powersystem.util.ServicioBase;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.Query;
import lombok.extern.slf4j.Slf4j;

/**
 * Consultas de la cartera de crédito para Control de Cuentas. Todas leen de
 * searmedica.v_cxc_factura, la misma regla que usan el estado de cuenta y la
 * deuda del cliente.
 *
 * @author Jorge Quesada Arias
 */
@Slf4j
@Stateless
@TransactionAttribute(TransactionAttributeType.SUPPORTS)
public class ServicioCxc extends ServicioBase {

    /**
     * Clientes con saldo pendiente, con sus montos por tramo de antigüedad.
     * Ordenados por monto vencido, de mayor a menor.
     *
     * @param incluirHistorico incluir las facturas anteriores al inicio de
     * cartera (parámetro 29)
     * @return clientes con saldo; idCliente -1 agrupa las facturas sin cliente
     */
    public List<ClienteSaldo> clientesConSaldo(boolean incluirHistorico) {
        List<ClienteSaldo> resultado = new ArrayList<>();
        try {
            String sql = "WITH f AS ( "
                    + "  SELECT COALESCE(v.id_cliente, -1) AS id_cliente, v.saldo, v.es_historico, v.situacion_cobro, "
                    + "         COALESCE(current_date - v.fecha_vencimiento, 0) AS atraso "
                    + "    FROM searmedica.v_cxc_factura v "
                    + "   WHERE v.pendiente AND (?1 OR NOT v.es_historico) "
                    + "), abonos AS ( "
                    + "  SELECT fa.id_cliente, max(r.fecha) AS ultimo "
                    + "    FROM searmedica.recibo r JOIN searmedica.factura fa ON fa.id_factura = r.id_factura "
                    + "   WHERE r.id_estado = 28 GROUP BY fa.id_cliente "
                    + ") "
                    // Hibernate exige un alias distinto en cada columna de una consulta nativa
                    + "SELECT f.id_cliente, p.numero_cedula, "
                    + "       COALESCE(NULLIF(trim(concat_ws(' ', p.nombre, p.primer_apellido, p.segundo_apellido)), ''), '(Facturas sin cliente)') AS nombre, "
                    + "       sum(f.saldo) AS saldo, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE f.atraso >= 0), 0) AS vencido, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE f.atraso < 0 AND f.atraso >= -7), 0) AS vence7, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE NOT f.es_historico AND f.atraso < 0), 0) AS t0, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE NOT f.es_historico AND f.atraso BETWEEN 0 AND 30), 0) AS t1, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE NOT f.es_historico AND f.atraso BETWEEN 31 AND 60), 0) AS t2, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE NOT f.es_historico AND f.atraso BETWEEN 61 AND 90), 0) AS t3, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE NOT f.es_historico AND f.atraso > 90), 0) AS t4, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE f.es_historico), 0) AS t5, "
                    + "       COALESCE(sum(f.saldo) FILTER (WHERE f.situacion_cobro = 'RECHAZADA_SIN_SUSTITUIR'), 0) AS rechazadas, "
                    + "       count(*) FILTER (WHERE f.situacion_cobro = 'RECHAZADA_SIN_SUSTITUIR') AS cant_rechazadas, "
                    + "       count(*) AS facturas, GREATEST(max(f.atraso), 0) AS max_atraso, a.ultimo "
                    + "  FROM f "
                    + "  LEFT JOIN searmedica.cliente c ON c.id_cliente = f.id_cliente "
                    + "  LEFT JOIN searmedica.persona p ON p.numero_cedula = c.numero_cedula "
                    + "  LEFT JOIN abonos a ON a.id_cliente = f.id_cliente "
                    + " GROUP BY f.id_cliente, p.numero_cedula, p.nombre, p.primer_apellido, p.segundo_apellido, a.ultimo "
                    + " ORDER BY 5 DESC, 4 DESC";
            List<Object[]> filas = em.createNativeQuery(sql).setParameter(1, incluirHistorico).getResultList();
            for (Object[] fila : filas) {
                ClienteSaldo cliente = new ClienteSaldo();
                cliente.setIdCliente(((Number) fila[0]).longValue());
                cliente.setCedula(fila[1] == null ? "" : fila[1].toString());
                cliente.setNombre(fila[2] == null ? "" : fila[2].toString());
                cliente.setSaldo(aDecimal(fila[3]));
                cliente.setVencido(aDecimal(fila[4]));
                cliente.setVenceSieteDias(aDecimal(fila[5]));
                for (int i = 0; i < 6; i++) {
                    cliente.getTramos()[i] = aDecimal(fila[6 + i]);
                }
                cliente.setRechazadas(aDecimal(fila[12]));
                cliente.setCantidadRechazadas(((Number) fila[13]).intValue());
                cliente.setFacturasPendientes(((Number) fila[14]).intValue());
                cliente.setMaximoAtraso(fila[15] == null ? 0 : ((Number) fila[15]).intValue());
                cliente.setUltimoAbono((Date) fila[16]);
                resultado.add(cliente);
            }
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.cxc.cartera.error",
                    "mensaje.cxc.cartera.error");
        }
        return resultado;
    }

    /**
     * Inicio de cartera (parámetro 29). Las facturas con fecha de crédito
     * anterior son histórico sin conciliar.
     */
    public Date inicioCartera() {
        try {
            return (Date) em.createNativeQuery("SELECT CAST(p.valor AS date) FROM searmedica.parametros p WHERE p.id_parametro = 29")
                    .getSingleResult();
        } catch (Exception ex) {
            log.warn("ServicioCxc.inicioCartera(): {}", ex.getMessage());
            return null;
        }
    }

    /**
     * Total de recibos pagados (no anulados) en el mes en curso.
     */
    public BigDecimal cobradoMes() {
        try {
            Object total = em.createNativeQuery("SELECT COALESCE(sum(r.monto_pago), 0) FROM searmedica.recibo r "
                    + "WHERE r.id_estado = 28 AND r.fecha >= date_trunc('month', current_date)").getSingleResult();
            return aDecimal(total);
        } catch (Exception ex) {
            log.warn("ServicioCxc.cobradoMes(): {}", ex.getMessage());
            return BigDecimal.ZERO;
        }
    }

    /**
     * Fecha del último recibo pagado del cliente.
     */
    public Date ultimoAbonoCliente(Long idCliente) {
        try {
            return (Date) em.createNativeQuery("SELECT max(r.fecha) FROM searmedica.recibo r "
                    + "JOIN searmedica.factura f ON f.id_factura = r.id_factura "
                    + "WHERE r.id_estado = 28 AND f.id_cliente = ?1")
                    .setParameter(1, idCliente).getSingleResult();
        } catch (Exception ex) {
            log.warn("ServicioCxc.ultimoAbonoCliente({}): {}", idCliente, ex.getMessage());
            return null;
        }
    }

    /**
     * Buscador único: clientes por nombre o cédula (todas las palabras deben
     * aparecer) y facturas a crédito por el final del consecutivo o por la
     * clave completa.
     *
     * @param texto lo que escribió el usuario (mínimo 3 caracteres)
     * @return hasta 8 clientes y 7 facturas
     */
    public List<ResultadoBusqueda> buscar(String texto) {
        List<ResultadoBusqueda> resultado = new ArrayList<>();
        if (texto == null || texto.trim().length() < 3) {
            return resultado;
        }
        String limpio = texto.trim();
        try {
            // Clientes
            String[] palabras = limpio.split("\\s+");
            int cantidad = Math.min(palabras.length, 5);
            StringBuilder filtro = new StringBuilder();
            for (int i = 0; i < cantidad; i++) {
                filtro.append(i == 0 ? "" : " AND ")
                        .append("concat_ws(' ', p.nombre, p.primer_apellido, p.segundo_apellido, p.nombre_fantasia) ILIKE ?").append(i + 2);
            }
            String sqlClientes = "SELECT c.id_cliente, trim(concat_ws(' ', p.nombre, p.primer_apellido, p.segundo_apellido)) AS nombre, p.numero_cedula, s.saldo "
                    + "FROM searmedica.persona p JOIN searmedica.cliente c ON c.numero_cedula = p.numero_cedula "
                    + "LEFT JOIN LATERAL (SELECT sum(v.saldo) AS saldo FROM searmedica.v_cxc_factura v "
                    + "                   WHERE v.id_cliente = c.id_cliente AND v.pendiente) s ON true "
                    + "WHERE p.numero_cedula LIKE ?1 OR (" + filtro + ") "
                    + "ORDER BY s.saldo DESC NULLS LAST, 2 LIMIT 8";
            Query consulta = em.createNativeQuery(sqlClientes).setParameter(1, limpio.replace("-", "") + "%");
            for (int i = 0; i < cantidad; i++) {
                consulta.setParameter(i + 2, "%" + escaparLike(palabras[i]) + "%");
            }
            List<Object[]> clientes = consulta.getResultList();
            for (Object[] fila : clientes) {
                Long idCliente = ((Number) fila[0]).longValue();
                resultado.add(new ResultadoBusqueda(ResultadoBusqueda.CLIENTE, idCliente, idCliente,
                        fila[1] == null ? "" : fila[1].toString(),
                        "Cédula " + fila[2], fila[3] == null ? null : aDecimal(fila[3])));
            }

            // Facturas (solo si el texto es numérico)
            if (limpio.matches("\\d{3,50}")) {
                String sqlFacturas = "SELECT f.id_factura, f.id_cliente, f.numero_consecutivo, "
                        + "trim(concat_ws(' ', p.nombre, p.primer_apellido, p.segundo_apellido)) AS cliente, "
                        + "to_char(f.fecha_factura, 'DD/MM/YYYY') AS fecha, e.descripcion AS estado, COALESCE(f.monto_restante, f.total_comprobante) AS saldo "
                        + "FROM searmedica.factura f "
                        + "LEFT JOIN searmedica.cliente c ON c.id_cliente = f.id_cliente "
                        + "LEFT JOIN searmedica.persona p ON p.numero_cedula = c.numero_cedula "
                        + "LEFT JOIN searmedica.estados e ON e.id_estado = f.estado_factura "
                        + "WHERE f.id_cond_venta = 2 AND f.id_tipo_factura IN (1,4) "
                        + "AND (f.numero_consecutivo LIKE ?1 OR f.clave = ?2) "
                        + "ORDER BY f.id_factura DESC LIMIT 7";
                List<Object[]> facturas = em.createNativeQuery(sqlFacturas)
                        .setParameter(1, "%" + limpio)
                        .setParameter(2, limpio)
                        .getResultList();
                for (Object[] fila : facturas) {
                    String cliente = fila[3] == null || fila[3].toString().isEmpty() ? "Sin cliente" : fila[3].toString();
                    resultado.add(new ResultadoBusqueda(ResultadoBusqueda.FACTURA, ((Number) fila[0]).longValue(),
                            fila[1] == null ? -1L : ((Number) fila[1]).longValue(),
                            "Factura " + fila[2],
                            cliente + " · " + fila[4] + " · " + fila[5], aDecimal(fila[6])));
                }
            }
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.cxc.buscar.error",
                    "mensaje.cxc.buscar.error");
        }
        return resultado;
    }

    /**
     * Encabezado de una factura para la columna de detalle. Funciona también
     * con facturas de contado (sin datos de crédito).
     */
    public DetalleFacturaCxc detalleFactura(Long idFactura) {
        try {
            String sql = "SELECT f.id_factura, f.id_cliente, f.numero_consecutivo, f.clave, tf.descripcion AS tipo, f.estado_factura, e.descripcion AS estado, "
                    + "v.situacion_cobro, v.consecutivo_sustituta, f.fecha_factura, v.fecha_vencimiento, v.dias_atraso, f.plazo_credito, "
                    + "f.total_comprobante, COALESCE(f.monto_restante, f.total_comprobante) AS saldo, COALESCE(f.factura_cancelada, 0) AS cancelada, f.agente, "
                    + "(SELECT b.descripcion FROM searmedica.bodega b WHERE b.id_bodega = f.id_bodega LIMIT 1) AS tienda, f.login, "
                    + "cv.descripcion AS condicion, mp.descripcion AS medio, f.fecha_cancelacion, f.usuario_cancela, f.id_cond_venta, "
                    + "COALESCE(v.es_historico, false) AS historico, "
                    + "(SELECT m.descripcion FROM searmedica.factura_movimiento m WHERE m.id_factura = f.id_factura "
                    + "   AND m.tipo = 'RESPUESTA_HACIENDA' ORDER BY m.fecha DESC, m.id_movimiento DESC LIMIT 1) AS mensaje_hacienda "
                    + "FROM searmedica.factura f "
                    + "LEFT JOIN searmedica.v_cxc_factura v ON v.id_factura = f.id_factura "
                    + "LEFT JOIN searmedica.tipo_factura tf ON tf.id_tipo_factura = f.id_tipo_factura "
                    + "LEFT JOIN searmedica.estados e ON e.id_estado = f.estado_factura "
                    + "LEFT JOIN searmedica.condicion_venta cv ON cv.id_cond_venta = f.id_cond_venta "
                    + "LEFT JOIN searmedica.medio_pago mp ON mp.id_medio_pago = f.id_medio_pago "
                    + "WHERE f.id_factura = ?1";
            List<Object[]> filas = em.createNativeQuery(sql).setParameter(1, idFactura).getResultList();
            if (filas.isEmpty()) {
                return null;
            }
            Object[] fila = filas.get(0);
            DetalleFacturaCxc d = new DetalleFacturaCxc();
            d.setIdFactura(((Number) fila[0]).longValue());
            d.setIdCliente(fila[1] == null ? -1L : ((Number) fila[1]).longValue());
            d.setNumeroConsecutivo(aTexto(fila[2]));
            d.setClave(aTexto(fila[3]));
            d.setTipoFactura(aTexto(fila[4]));
            d.setIdEstado(fila[5] == null ? null : ((Number) fila[5]).longValue());
            d.setEstado(aTexto(fila[6]));
            d.setSituacionCobro(aTexto(fila[7]));
            d.setConsecutivoSustituta(aTexto(fila[8]));
            d.setFechaFactura((Date) fila[9]);
            d.setFechaVencimiento((Date) fila[10]);
            d.setDiasAtraso(fila[11] == null ? null : ((Number) fila[11]).intValue());
            d.setPlazoCredito(aTexto(fila[12]));
            d.setTotal(aDecimal(fila[13]));
            d.setSaldo(aDecimal(fila[14]));
            d.setCancelada(((Number) fila[15]).intValue() == 1);
            d.setAgente(aTexto(fila[16]));
            d.setTienda(aTexto(fila[17]));
            d.setUsuarioCreador(aTexto(fila[18]));
            d.setCondicionVenta(aTexto(fila[19]));
            d.setMedioPago(aTexto(fila[20]));
            d.setFechaCancelacion((Date) fila[21]);
            d.setUsuarioCancela(aTexto(fila[22]));
            d.setCredito(fila[23] != null && ((Number) fila[23]).longValue() == 2L);
            d.setHistorico(Boolean.TRUE.equals(fila[24]));
            d.setMensajeHacienda(aTexto(fila[25]));
            return d;
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.cxc.detalle.error",
                    "mensaje.cxc.detalle.error");
        }
    }

    private static BigDecimal aDecimal(Object valor) {
        return valor == null ? BigDecimal.ZERO : new BigDecimal(valor.toString());
    }

    private static String aTexto(Object valor) {
        return valor == null ? null : valor.toString();
    }

    private static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
