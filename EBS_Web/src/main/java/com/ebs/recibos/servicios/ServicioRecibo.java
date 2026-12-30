/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ebs.recibos.servicios;

import com.ebs.constantes.enums.CancelacionFactura;
import com.ebs.constantes.enums.Clase;
import com.ebs.constantes.enums.EstadoFactura;
import com.ebs.constantes.enums.EstadoRecibo;
import com.ebs.constantes.enums.FacturaEnvioCorreos;
import com.ebs.constantes.enums.Roles;
import com.ebs.constantes.enums.TipoRecibo;
import com.ebs.constantes.enums.TomarEnCuentaCierre;
import com.ebs.entidades.Estados;
import com.ebs.entidades.Factura;
import com.ebs.entidades.HistoricoRecibo;
import com.ebs.entidades.Recibo;
import com.ebs.exception.ExcepcionManager;
import com.ebs.exception.ExcepcionServicio;
import com.ebs.modelos.MovimientoFactura;
import com.ebs.modelos.cxc.DatosCobro;
import com.ebs.modelos.cxc.LineaCobro;
import com.powersystem.seguridad.servicios.ServicioPermisos;
import com.powersystem.util.ServicioBase;
import com.powersystem.utilitario.EtiquetasUtil;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import javax.persistence.LockModeType;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author Jorge Quesada Arias
 */
@Slf4j
@Stateless
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class ServicioRecibo extends ServicioBase {

    /**
     * Medio de pago Efectivo: es el único que no exige número de referencia.
     */
    public static final Long MEDIO_PAGO_EFECTIVO = 1L;

    @Inject
    private ServicioPermisos servicioPermisos;

    /**
     * Guarda un recibo (abono) a una factura de crédito. La factura se lee y
     * se bloquea (SELECT ... FOR UPDATE) dentro de la transacción, así dos
     * abonos simultáneos no calculan el saldo sobre un valor viejo.
     *
     * @param recibo recibo con monto, concepto, medio de pago, referencia y
     * login ya asignados
     * @param idFactura factura a la que se aplica el abono
     * @return recibo guardado, con monto_restante = saldo de la factura después
     * del abono
     */
    public Recibo guardarRecibo(Recibo recibo, Long idFactura) {
        try {
            marcarUsuarioAuditoria();
            aplicarRecibo(recibo, idFactura);
        } catch (ExcepcionServicio ex) {
            throw ex;
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.recibo.error.guardar",
                    "mensaje.recibo.error.guardar");
        }
        return recibo;
    }

    /**
     * Cobro de una o varias facturas: genera un recibo por factura (regla 1:1,
     * sin saldo a favor), todos con el mismo medio de pago, la misma
     * referencia y el mismo lote. Se guarda todo o nada: si una línea falla la
     * transacción se revierte y no queda ningún recibo.
     *
     * @param lineas facturas y montos a aplicar
     * @param datos datos comunes del cobro
     * @return recibos generados, en el orden de las facturas (id ascendente)
     */
    public List<Recibo> guardarCobro(List<LineaCobro> lineas, DatosCobro datos) {
        List<Recibo> resultado = new ArrayList<>();
        try {
            validarCobro(lineas, datos);
            marcarUsuarioAuditoria();

            // Las facturas se bloquean siempre en el mismo orden (id ascendente) para evitar
            // bloqueos cruzados entre dos cobros simultáneos.
            List<LineaCobro> ordenadas = new ArrayList<>(lineas);
            ordenadas.sort(Comparator.comparing(LineaCobro::getIdFactura));

            Long idLote = ((Number) em.createNativeQuery("SELECT nextval('searmedica.seq_lote_cobro')")
                    .getSingleResult()).longValue();
            Date fecha = fechaHoraBD();

            for (LineaCobro linea : ordenadas) {
                Recibo recibo = new Recibo();
                recibo.setId_cliente(datos.getIdCliente() == null || datos.getIdCliente() < 0 ? null : datos.getIdCliente());
                recibo.setLogin(datos.getLogin());
                recibo.setFecha(fecha);
                recibo.setMonto_pago(linea.getMonto());
                recibo.setConcepto_recibo(datos.getConcepto() == null || datos.getConcepto().trim().isEmpty()
                        ? "Abono factura " + linea.getNumeroConsecutivo()
                        : datos.getConcepto().trim());
                recibo.setId_medio_pago(datos.getIdMedioPago());
                recibo.setNumero_referencia(datos.getReferencia() == null ? "" : datos.getReferencia().trim());
                recibo.setId_estado(EstadoRecibo.PAGADO.getEstadoRecibo());
                recibo.setEnvio_correo_electronico(FacturaEnvioCorreos.NO_ENVIO_CORREO.getEnvioCorreo());
                recibo.setInd_tomar_cierre(TomarEnCuentaCierre.TOMAR_EN_CUENTA.getIndicador());
                if (datos.isTalonario()) {
                    recibo.setEs_recibo_manual(TipoRecibo.MANUAL.getTipoRecibo());
                    recibo.setNumero_recibo_manual(linea.getNumeroTalonario().trim());
                } else {
                    recibo.setEs_recibo_manual(TipoRecibo.AUTOMATICO.getTipoRecibo());
                    recibo.setNumero_recibo_manual(null);
                }
                recibo.setId_lote_cobro(idLote);
                aplicarRecibo(recibo, linea.getIdFactura());
                resultado.add(recibo);
            }
        } catch (ExcepcionServicio ex) {
            throw ex;
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.recibo.error.guardar",
                    "mensaje.recibo.error.guardar");
        }
        return resultado;
    }

    private void validarCobro(List<LineaCobro> lineas, DatosCobro datos) {
        if (lineas == null || lineas.isEmpty()) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.seleccionar.factura"), getClass());
        }
        if (datos.getIdMedioPago() == null || datos.getIdMedioPago() <= 0) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.medio.pago.validacion"), getClass());
        }
        // La referencia es obligatoria salvo en efectivo
        if (!MEDIO_PAGO_EFECTIVO.equals(datos.getIdMedioPago())
                && (datos.getReferencia() == null || datos.getReferencia().trim().isEmpty())) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.numero.rrefencia.validacon"), getClass());
        }
        Set<Long> facturas = new HashSet<>();
        Set<String> talonarios = new HashSet<>();
        for (LineaCobro linea : lineas) {
            if (linea.getIdFactura() == null || !facturas.add(linea.getIdFactura())) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.cobro.factura.repetida"), getClass());
            }
            if (linea.getMonto() == null || linea.getMonto().signum() <= 0) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.monto.mayor.ceros")
                        + " (" + linea.getNumeroConsecutivo() + ")", getClass());
            }
            if (datos.isTalonario()) {
                String numero = linea.getNumeroTalonario() == null ? "" : linea.getNumeroTalonario().trim();
                if (numero.isEmpty()) {
                    throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.ingresar.numero.recibo.manual")
                            + " (" + linea.getNumeroConsecutivo() + ")", getClass());
                }
                if (!talonarios.add(numero)) {
                    throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.numero.manual.repetido") + " " + numero, getClass());
                }
            }
        }
    }

    /**
     * Valida y guarda un recibo sobre la factura (bloqueada) y actualiza su
     * saldo. Debe llamarse dentro de una transacción.
     */
    private void aplicarRecibo(Recibo recibo, Long idFactura) {
        Factura factura = em.find(Factura.class, idFactura, LockModeType.PESSIMISTIC_WRITE);
        if (factura == null) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.seleccionar.factura"), getClass());
        }
        String consecutivo = " (" + factura.getNumero_consecutivo() + ")";
        if (EstadoFactura.RECHAZADA_HACIENDA.getEstadoFactura().equals(factura.getEstado_factura())) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.factura.rechazada.sustituir") + consecutivo, getClass());
        }
        if (!EstadoFactura.APROBADA_HACIENDA.getEstadoFactura().equals(factura.getEstado_factura())) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.factura.con.estado.errornea") + consecutivo, getClass());
        }
        if (CancelacionFactura.CANCELADA.getFacturaCancelada().equals(factura.getFactura_cancelada())) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.factura.cancelada") + consecutivo, getClass());
        }

        BigDecimal saldo = obtenerSaldo(factura);
        if (recibo.getMonto_pago().compareTo(saldo) > 0) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.monto.mayor.saldo") + " " + saldo + consecutivo, getClass());
        }
        if (TipoRecibo.MANUAL.getTipoRecibo().equals(recibo.getEs_recibo_manual())
                && existeNumeroReciboManual(recibo.getNumero_recibo_manual())) {
            throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.numero.manual.repetido") + " " + recibo.getNumero_recibo_manual(), getClass());
        }

        // La fecha se lee antes de modificar la factura: la consulta nativa haría flush de un cambio
        // a medias y la bitácora registraría dos movimientos (saldo y cancelación) en vez de uno.
        Date fechaCancelacion = fechaHoraBD();

        recibo.setId_factura(idFactura);
        recibo.setMonto_total_factura(factura.getTotal_comprobante());
        recibo.setMonto_restante(saldo.subtract(recibo.getMonto_pago()));
        guardar(recibo);

        factura.setMonto_restante(recibo.getMonto_restante());
        if (factura.getMonto_restante().compareTo(BigDecimal.ZERO) <= 0) {
            factura.setFecha_cancelacion(fechaCancelacion);
            factura.setUsuario_cancela(recibo.getLogin());
            factura.setFactura_cancelada(CancelacionFactura.CANCELADA.getFacturaCancelada());
        }
        actualizar(factura);

        registrarHistorico(recibo.getId_recibo(), recibo.getLogin(),
                recibo.getId_lote_cobro() == null ? "Se ha guardado un nuevo recibo"
                : "Se ha guardado un nuevo recibo (cobro " + recibo.getId_lote_cobro() + ")");
    }

    /**
     * Anula un recibo pagado y devuelve el monto al saldo de la factura.
     * Requiere el rol Control de Cuentas y un motivo. No se permite si el
     * recibo ya forma parte de un cierre.
     *
     * @param idRecibo recibo a anular
     * @param motivo motivo de la anulación (obligatorio)
     * @param loginAnula usuario que anula
     * @return factura con el saldo actualizado
     */
    public Factura anularRecibo(Long idRecibo, String motivo, String loginAnula) {
        Factura factura = null;
        try {
            if (!servicioPermisos.usuarioTieneRol(loginAnula, Roles.CONTROL_CUENTAS.getIdRol())) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.anulacion.sin.rol"), getClass());
            }
            if (motivo == null || motivo.trim().length() < 5) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.anulacion.motivo"), getClass());
            }

            marcarUsuarioAuditoria();
            Recibo recibo = em.find(Recibo.class, idRecibo, LockModeType.PESSIMISTIC_WRITE);
            if (recibo == null || !EstadoRecibo.PAGADO.getEstadoRecibo().equals(recibo.getId_estado())) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.anulacion.no.pagado"), getClass());
            }
            if (reciboEnCierre(idRecibo)) {
                throw new ExcepcionServicio(EtiquetasUtil.obtenerMensaje("mensaje.recibo.anulacion.en.cierre"), getClass());
            }

            factura = em.find(Factura.class, recibo.getId_factura(), LockModeType.PESSIMISTIC_WRITE);
            // Antes de modificar el recibo: la consulta nativa haría flush de un cambio a medias
            Date fechaAnula = fechaHoraBD();

            recibo.setId_estado(EstadoRecibo.ANULADO.getEstadoRecibo());
            recibo.setMotivo_anulacion(motivo.trim());
            recibo.setLogin_anula(loginAnula);
            recibo.setFecha_anula(fechaAnula);

            factura.setMonto_restante(obtenerSaldo(factura).add(recibo.getMonto_pago()));
            factura.setFactura_cancelada(CancelacionFactura.PENDIENTE_PAGO.getFacturaCancelada());
            factura.setFecha_cancelacion(null);
            factura.setUsuario_cancela(null);

            actualizar(recibo);
            actualizar(factura);

            registrarHistorico(idRecibo, loginAnula, "Se ha anulado el recibo. Motivo: " + motivo.trim());

        } catch (ExcepcionServicio ex) {
            throw ex;
        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.recibo.anulacion.recibo.error",
                    "mensaje.recibo.anulacion.recibo.error");
        }
        return factura;
    }

    public List<Recibo> obtenerRecibosPorFactura(Long idFactura) {
        List<Recibo> resultado = null;
        try {
            resultado = em.createQuery("SELECT re FROM Recibo re WHERE re.id_factura = :idFactura ORDER BY re.id_recibo", Recibo.class)
                    .setParameter("idFactura", idFactura).getResultList();

            List<Estados> estados = em.createQuery("SELECT etc FROM Estados etc WHERE etc.idClase = :idClase", Estados.class)
                    .setParameter("idClase", Clase.RECIBO.getIdClase()).getResultList();

            resultado.forEach(elemento -> {
                estados.forEach(elementoEstado -> {
                    if (elementoEstado.getIdEstado().equals(elemento.getId_estado())) {
                        elemento.setEstado(elementoEstado.getDescripcion());
                    }
                });
            });

        } catch (Exception ex) {
            throw ExcepcionManager.lanzarExcepcionServicio(getClass(), log, ex,
                    "mensaje.recibo.obtener.reciobos.por.factura",
                    "mensaje.recibo.obtener.reciobos.por.factura");
        }
        return resultado;
    }

    /**
     * Movimientos de la factura registrados en la bitácora
     * searmedica.factura_movimiento, en orden cronológico.
     *
     * @param idFactura factura
     * @return movimientos (lista vacía si no hay)
     */
    public List<MovimientoFactura> obtenerMovimientosFactura(Long idFactura) {
        List<MovimientoFactura> resultado = new ArrayList<>();
        try {
            String sql = "SELECT m.id_movimiento, m.fecha, m.tipo, m.descripcion, m.monto, m.saldo_anterior, m.saldo_posterior, "
                    + "ea.descripcion AS estado_anterior, ep.descripcion AS estado_posterior, "
                    + "m.documento_tipo, m.documento_numero, m.login, m.origen, "
                    + "CASE WHEN m.detalle IS NULL THEN NULL ELSE jsonb_pretty(m.detalle) END AS detalle, m.registrado_en "
                    + "FROM searmedica.factura_movimiento m "
                    + "LEFT JOIN searmedica.estados ea ON ea.id_estado = m.estado_anterior "
                    + "LEFT JOIN searmedica.estados ep ON ep.id_estado = m.estado_posterior "
                    + "WHERE m.id_factura = ?1 "
                    + "ORDER BY m.fecha, m.id_movimiento";
            List<Object[]> filas = em.createNativeQuery(sql).setParameter(1, idFactura).getResultList();
            for (Object[] fila : filas) {
                MovimientoFactura movimiento = new MovimientoFactura();
                movimiento.setIdMovimiento(((Number) fila[0]).longValue());
                movimiento.setFecha((Date) fila[1]);
                movimiento.setTipo((String) fila[2]);
                movimiento.setDescripcion((String) fila[3]);
                movimiento.setMonto(aBigDecimal(fila[4]));
                movimiento.setSaldoAnterior(aBigDecimal(fila[5]));
                movimiento.setSaldoPosterior(aBigDecimal(fila[6]));
                movimiento.setEstadoAnterior((String) fila[7]);
                movimiento.setEstadoPosterior((String) fila[8]);
                movimiento.setDocumentoTipo((String) fila[9]);
                movimiento.setDocumentoNumero((String) fila[10]);
                movimiento.setLogin((String) fila[11]);
                movimiento.setOrigen((String) fila[12]);
                movimiento.setDetalle(fila[13] == null ? null : fila[13].toString());
                movimiento.setRegistradoEn((Date) fila[14]);
                resultado.add(movimiento);
            }
        } catch (Exception ex) {
            // La bitácora es informativa: si falla (p. ej. el script SQL aún no se ejecutó) no se bloquea la pantalla
            log.warn("ServicioRecibo.obtenerMovimientosFactura({}): {}", idFactura, ex.getMessage());
        }
        return resultado;
    }

    private BigDecimal aBigDecimal(Object valor) {
        return valor == null ? null : new BigDecimal(valor.toString());
    }

    /**
     * Saldo pendiente de la factura: monto_restante, o el total si nunca se ha
     * abonado (monto_restante nulo).
     */
    private BigDecimal obtenerSaldo(Factura factura) {
        return factura.getMonto_restante() == null ? factura.getTotal_comprobante() : factura.getMonto_restante();
    }

    private boolean existeNumeroReciboManual(String numero) {
        Number cantidad = (Number) em.createNativeQuery("SELECT count(*) FROM searmedica.recibo "
                + "WHERE es_recibo_manual = :manual AND numero_recibo_manual = :numero")
                .setParameter("manual", TipoRecibo.MANUAL.getTipoRecibo())
                .setParameter("numero", numero.trim())
                .getSingleResult();
        return cantidad.longValue() > 0;
    }

    private boolean reciboEnCierre(Long idRecibo) {
        Number cantidad = (Number) em.createNativeQuery("SELECT count(*) FROM searmedica.cierre_recibo WHERE id_recibo = :idRecibo")
                .setParameter("idRecibo", idRecibo)
                .getSingleResult();
        return cantidad.longValue() > 0;
    }

    private void registrarHistorico(Long idRecibo, String login, String descripcion) {
        HistoricoRecibo historicoRecibo = new HistoricoRecibo();
        historicoRecibo.setId_recibo(idRecibo);
        historicoRecibo.setFecha(fechaHoraBD());
        historicoRecibo.setLogin(login);
        historicoRecibo.setDescripcion(descripcion);
        guardar(historicoRecibo);
    }

}
