package com.ebs.recibos.bean;

import com.ebs.bodegas.servicio.ServicioBodega;
import com.ebs.constantes.enums.Clase;
import com.ebs.constantes.enums.Reportes;
import com.ebs.constantes.enums.Roles;
import com.ebs.constantes.enums.TipoCondicionVenta;
import com.ebs.constantes.enums.TiposMimeTypes;
import com.ebs.entidades.Bodega;
import com.ebs.entidades.CondicionVenta;
import com.ebs.entidades.Estados;
import com.ebs.entidades.MedioPago;
import com.ebs.entidades.Recibo;
import com.ebs.entidades.TipoFactura;
import com.ebs.entidades.Usuario;
import com.ebs.exception.ExcepcionManager;
import com.ebs.facturacion.servicios.ServicioFactura;
import com.ebs.modelos.ConsultaFacturasModelo;
import com.ebs.modelos.FacturaCredito;
import com.ebs.modelos.ModeloPersona;
import com.ebs.modelos.MovimientoFactura;
import com.ebs.modelos.PersonaModelo;
import com.ebs.modelos.cxc.ClienteSaldo;
import com.ebs.modelos.cxc.DatosCobro;
import com.ebs.modelos.cxc.DetalleFacturaCxc;
import com.ebs.modelos.cxc.LineaCobro;
import com.ebs.modelos.cxc.ResultadoBusqueda;
import com.ebs.modelos.cxc.ResumenCartera;
import com.ebs.recibos.servicios.ServicioCxc;
import com.ebs.recibos.servicios.ServicioRecibo;
import com.powersystem.personas.servicios.ServicioPersona;
import com.powersystem.seguridad.servicios.ServicioLogin;
import com.powersystem.servicio.reporte.ServicioReporte;
import com.powersystem.utilitario.EtiquetasUtil;
import com.powersystem.utilitario.MensajeUtil;
import com.powersystem.utilitario.Utilitario;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import javax.faces.bean.ManagedBean;
import javax.faces.bean.ViewScoped;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import lombok.Data;
import org.primefaces.component.datatable.DataTable;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/**
 * Control de Cuentas: cartera de crédito, cuenta del cliente, detalle de la
 * factura y cobro de una o varias facturas (un recibo por factura). Todo
 * ocurre en la misma página, sin ventanas modales: la vista cambia entre
 * Cartera y Cliente, y en la vista Cliente la columna derecha muestra el
 * detalle de la factura o el panel de cobro.
 *
 * @author Jorge Quesada Arias
 */
@Data
@ManagedBean
@ViewScoped
public class BeanControlCuentas {

    public static final String VISTA_CARTERA = "CARTERA";
    public static final String VISTA_CLIENTE = "CLIENTE";
    public static final Long SIN_CLIENTE = -1L;
    /**
     * Medio de pago "Otro": en la botonera, abre la lista con los demás
     * medios.
     */
    public static final Long MEDIO_OTRO = -1L;

    @Inject
    private ServicioCxc servicioCxc;
    @Inject
    private ServicioRecibo servicioRecibo;
    @Inject
    private ServicioFactura servicioFactura;
    @Inject
    private ServicioPersona servicioPersona;
    @Inject
    private ServicioReporte servicioReporte;
    @Inject
    private ServicioBodega servicioBodegas;
    @Inject
    private ServicioLogin servicioLogin;

    private String vista = VISTA_CARTERA;
    private boolean puedeAnularRecibos;
    private List<MedioPago> listaMedioPago;
    private Map<Long, String> nombresMedioPago = new HashMap<>();

    // ---------- Cartera ----------
    private boolean incluirHistorico;
    private List<ClienteSaldo> listaClientes = new ArrayList<>();
    private List<ClienteSaldo> listaClientesVisible = new ArrayList<>();
    private ResumenCartera resumen = new ResumenCartera();
    private Integer tramoSeleccionado;
    private String filtroClientes;
    private boolean carteraDesactualizada;
    private ResultadoBusqueda textoBusqueda;
    private ClienteSaldo clienteCartera;
    /**
     * Inicio de cartera (parámetro 29): lo anterior es histórico sin conciliar.
     */
    private Date inicioCartera;

    // ---------- Cliente ----------
    private Long idClienteActual;
    private ModeloPersona cliente;
    private List<FacturaCredito> facturasCliente = new ArrayList<>();
    private List<FacturaCredito> facturasVisibles = new ArrayList<>();
    private String filtroFacturas = "PENDIENTES";
    private boolean mostrarHistoricoCliente;
    private BigDecimal saldoCliente = BigDecimal.ZERO;
    private BigDecimal vencidoCliente = BigDecimal.ZERO;
    private BigDecimal rechazadasCliente = BigDecimal.ZERO;
    private int cantidadRechazadasCliente;
    private BigDecimal historicoCliente = BigDecimal.ZERO;
    private int cantidadHistoricoCliente;
    private Date ultimoAbonoCliente;
    private Map<String, Integer> conteoFiltros = new HashMap<>();
    private StreamedContent reporteEstadoCuenta;

    // ---------- Detalle de factura ----------
    private FacturaCredito facturaSeleccionada;
    private DetalleFacturaCxc detalle;
    private List<Recibo> listaRecibos = new ArrayList<>();
    private List<MovimientoFactura> listaMovimientos = new ArrayList<>();
    private Recibo reciboAnular;
    private String motivoAnulacion;
    private StreamedContent reporteRecibo;

    // ---------- Cobro ----------
    private BigDecimal montoRecibido;
    private Long medioRapido;
    private Long idMedioPagoOtro;
    private String referencia;
    private boolean talonario;
    private String concepto;
    private List<Recibo> recibosGenerados = new ArrayList<>();
    private StreamedContent reporteCobro;

    // ---------- Búsqueda avanzada ----------
    private Date fechaInicio;
    private Date fechaFin;
    private Long idCondicionVentaSeleccionado;
    private List<CondicionVenta> listaCondicionVenta;
    private Long idMedioPagoSeleccionado;
    private Long idTipoFacturaSeleccionada;
    private List<TipoFactura> listaTiposFacturas;
    private String usuarioSeleccionado;
    private List<Usuario> listaUsuarios;
    private Long idBodegaSeleccionada;
    private List<Bodega> listaBodegas;
    private Long idEstadoSeleccionado;
    private List<Estados> listaEstadosFactura;
    private List<ConsultaFacturasModelo> listaFacturasAvanzada = new ArrayList<>();
    private List<ConsultaFacturasModelo> listaFacturasAvanzadaFiltro;

    @PostConstruct
    public void inicializar() {
        try {
            puedeAnularRecibos = Utilitario.usuarioTieneRolAsignado(Roles.CONTROL_CUENTAS);
            listaMedioPago = servicioFactura.obtenerMediosPago();
            for (MedioPago medio : listaMedioPago) {
                nombresMedioPago.put(medio.getId_medio_pago(), medio.getDescripcion());
            }

            listaEstadosFactura = servicioFactura.obtenerEstadoPorIdClase(Clase.FACTURA.getIdClase());
            listaCondicionVenta = servicioFactura.obtenerCondicionesVenta();
            listaTiposFacturas = servicioFactura.obtenerTiposFacturas();
            listaBodegas = servicioBodegas.obtenerListaBodegas();
            listaUsuarios = servicioLogin.obtenerUsuariosSistema();
            idCondicionVentaSeleccionado = TipoCondicionVenta.CREDITO.getTipoCondicionVenta();
            fechaInicio = Calendar.getInstance().getTime();
            fechaFin = Calendar.getInstance().getTime();

            inicioCartera = servicioCxc.inicioCartera();
            reiniciarCobro();
            cargarCartera();
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    // =====================================================================
    // Cartera
    // =====================================================================
    public void cargarCartera() {
        listaClientes = servicioCxc.clientesConSaldo(incluirHistorico);
        resumen = ResumenCartera.calcular(listaClientes, servicioCxc.cobradoMes());
        carteraDesactualizada = false;
        if (!incluirHistorico && Integer.valueOf(5).equals(tramoSeleccionado)) {
            tramoSeleccionado = null;
        }
        aplicarFiltroClientes();
    }

    public void actualizarCartera() {
        try {
            cargarCartera();
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    /**
     * Clic en un tramo de la barra de antigüedad: filtra la lista de
     * clientes; un segundo clic en el mismo tramo quita el filtro.
     */
    public void filtrarTramo(int tramo) {
        tramoSeleccionado = Integer.valueOf(tramo).equals(tramoSeleccionado) ? null : tramo;
        aplicarFiltroClientes();
    }

    public void quitarFiltroTramo() {
        tramoSeleccionado = null;
        aplicarFiltroClientes();
    }

    public void aplicarFiltroClientes() {
        String texto = filtroClientes == null ? "" : filtroClientes.trim().toUpperCase();
        List<ClienteSaldo> visibles = new ArrayList<>();
        for (ClienteSaldo c : listaClientes) {
            if (tramoSeleccionado != null && c.getTramo(tramoSeleccionado).signum() <= 0) {
                continue;
            }
            if (!texto.isEmpty() && !(c.getNombre().toUpperCase().contains(texto) || c.getCedula().contains(texto))) {
                continue;
            }
            visibles.add(c);
        }
        if (tramoSeleccionado != null) {
            final int tramo = tramoSeleccionado;
            visibles.sort(Comparator.comparing((ClienteSaldo c) -> c.getTramo(tramo)).reversed());
        }
        listaClientesVisible = visibles;
        irAPagina("form_sisadmin:tablaClientes", 0);
    }

    public BigDecimal getSaldoClientesVisibles() {
        BigDecimal total = BigDecimal.ZERO;
        for (ClienteSaldo c : listaClientesVisible) {
            total = total.add(tramoSeleccionado == null ? c.getSaldo() : c.getTramo(tramoSeleccionado));
        }
        return total;
    }

    public String getNombreTramoSeleccionado() {
        return tramoSeleccionado == null ? "" : ResumenCartera.NOMBRES_TRAMOS[tramoSeleccionado];
    }

    public List<ResultadoBusqueda> completarBusqueda(String texto) {
        try {
            return servicioCxc.buscar(texto);
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
            return new ArrayList<>();
        }
    }

    /**
     * Selección en el buscador único: "C:idCliente" abre la cuenta del
     * cliente; "F:idFactura" abre la cuenta y el detalle de la factura.
     */
    public void seleccionarBusqueda(SelectEvent evento) {
        try {
            ResultadoBusqueda seleccionado = (ResultadoBusqueda) evento.getObject();
            textoBusqueda = null;
            if (seleccionado == null) {
                return;
            }
            if (seleccionado.isEsFactura()) {
                abrirFactura(seleccionado.getId());
            } else {
                abrirCliente(seleccionado.getId());
            }
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    public void seleccionarClienteCartera(SelectEvent evento) {
        ClienteSaldo seleccionado = (ClienteSaldo) evento.getObject();
        if (seleccionado != null) {
            abrirCliente(seleccionado.getIdCliente());
        }
    }

    public void volverCartera() {
        try {
            vista = VISTA_CARTERA;
            cancelarCobro();
            if (carteraDesactualizada) {
                cargarCartera();
            }
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    // =====================================================================
    // Cliente
    // =====================================================================
    public void abrirCliente(Long idCliente) {
        try {
            idClienteActual = idCliente;
            cliente = null;
            if (!SIN_CLIENTE.equals(idCliente)) {
                PersonaModelo persona = servicioPersona.obtenerPersonaModeloPorIdCliente(idCliente);
                if (persona != null) {
                    cliente = ModeloPersona.convertirPersonaAModeloPersona(persona);
                }
                ultimoAbonoCliente = servicioCxc.ultimoAbonoCliente(idCliente);
            } else {
                ultimoAbonoCliente = null;
            }
            filtroFacturas = "PENDIENTES";
            mostrarHistoricoCliente = false;
            reiniciarCobro();
            recibosGenerados = new ArrayList<>();
            limpiarDetalle();
            cargarFacturasCliente();
            irAPagina("form_sisadmin:tablaFacturas", 0);
            vista = VISTA_CLIENTE;
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    /**
     * Abre la cuenta del cliente de la factura y muestra su detalle.
     */
    public void abrirFactura(Long idFactura) {
        try {
            DetalleFacturaCxc encontrado = servicioCxc.detalleFactura(idFactura);
            if (encontrado == null) {
                MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.reciob.facutra.no.encontrada"));
                return;
            }
            abrirCliente(encontrado.getIdCliente());
            FacturaCredito fila = buscarFacturaCliente(idFactura);
            if (fila != null) {
                if (!facturasVisibles.contains(fila)) {
                    mostrarHistoricoCliente = mostrarHistoricoCliente || fila.isEsHistorico();
                    filtroFacturas = "TODAS";
                    aplicarFiltroFacturas();
                }
                facturaSeleccionada = fila;
                // La tabla se abre en la página donde está la factura
                irAPagina("form_sisadmin:tablaFacturas", facturasVisibles.indexOf(fila));
            }
            cargarDetalle(idFactura);
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    private FacturaCredito buscarFacturaCliente(Long idFactura) {
        for (FacturaCredito f : facturasCliente) {
            if (f.getIdFactura().equals(idFactura)) {
                return f;
            }
        }
        return null;
    }

    private void cargarFacturasCliente() {
        facturasCliente = servicioFactura.obtenerListaFacturaCredito(idClienteActual);
        if (facturasCliente == null) {
            facturasCliente = new ArrayList<>();
        }
        calcularResumenCliente();
        aplicarFiltroFacturas();
        if (facturaSeleccionada != null) {
            facturaSeleccionada = buscarFacturaCliente(facturaSeleccionada.getIdFactura());
        }
    }

    private void calcularResumenCliente() {
        saldoCliente = BigDecimal.ZERO;
        vencidoCliente = BigDecimal.ZERO;
        rechazadasCliente = BigDecimal.ZERO;
        cantidadRechazadasCliente = 0;
        historicoCliente = BigDecimal.ZERO;
        cantidadHistoricoCliente = 0;
        for (FacturaCredito f : facturasCliente) {
            if (!f.isPendiente()) {
                continue;
            }
            if (f.isEsHistorico()) {
                historicoCliente = historicoCliente.add(f.getMonto_restante());
                cantidadHistoricoCliente++;
                continue;
            }
            saldoCliente = saldoCliente.add(f.getMonto_restante());
            if (f.isVencida()) {
                vencidoCliente = vencidoCliente.add(f.getMonto_restante());
            }
            if (f.isRechazada()) {
                rechazadasCliente = rechazadasCliente.add(f.getMonto_restante());
                cantidadRechazadasCliente++;
            }
        }
    }

    public BigDecimal getPorVencerCliente() {
        return saldoCliente.subtract(vencidoCliente);
    }

    public void cambiarFiltroFacturas() {
        aplicarFiltroFacturas();
        irAPagina("form_sisadmin:tablaFacturas", 0);
    }

    public void alternarHistoricoCliente() {
        mostrarHistoricoCliente = !mostrarHistoricoCliente;
        aplicarFiltroFacturas();
        irAPagina("form_sisadmin:tablaFacturas", 0);
    }

    /**
     * Una factura histórica pendiente solo se ve si el usuario lo pide.
     */
    private boolean oculta(FacturaCredito f) {
        return f.isPendiente() && f.isEsHistorico() && !mostrarHistoricoCliente;
    }

    private boolean cumpleFiltro(FacturaCredito f, String filtro) {
        switch (filtro) {
            case "PENDIENTES":
                return f.isPendiente();
            case "VENCIDAS":
                return f.isVencida();
            case "RECHAZADAS":
                return f.isRechazada();
            case "CANCELADAS":
                return f.isCancelada();
            default:
                return true;
        }
    }

    private void aplicarFiltroFacturas() {
        conteoFiltros = new HashMap<>();
        List<FacturaCredito> visibles = new ArrayList<>();
        for (String filtro : new String[]{"PENDIENTES", "VENCIDAS", "RECHAZADAS", "CANCELADAS", "TODAS"}) {
            conteoFiltros.put(filtro, 0);
        }
        for (FacturaCredito f : facturasCliente) {
            if (oculta(f)) {
                continue;
            }
            for (String filtro : conteoFiltros.keySet()) {
                if (cumpleFiltro(f, filtro)) {
                    conteoFiltros.put(filtro, conteoFiltros.get(filtro) + 1);
                }
            }
            // Las facturas marcadas para cobro siempre quedan a la vista
            if (cumpleFiltro(f, filtroFacturas) || f.isMarcada()) {
                visibles.add(f);
            }
        }
        facturasVisibles = visibles;
    }

    public BigDecimal getSaldoFacturasVisibles() {
        BigDecimal total = BigDecimal.ZERO;
        for (FacturaCredito f : facturasVisibles) {
            if (f.isPendiente()) {
                total = total.add(f.getMonto_restante());
            }
        }
        return total;
    }

    public String getTituloCliente() {
        if (SIN_CLIENTE.equals(idClienteActual)) {
            return "Facturas a crédito sin cliente asignado";
        }
        return cliente == null ? "" : cliente.getNombreCompleto();
    }

    public void imprimirEstadoCuenta() {
        try {
            Map<String, Object> parametros = new HashMap<>();
            parametros.put("idCliente", idClienteActual);
            parametros.put("idCondicionVenta", TipoCondicionVenta.CREDITO.getTipoCondicionVenta());
            byte[] reporte = servicioReporte.generarReporte(Reportes.REPORTE_ESTADO_CUENTA_CLIENTE, TiposMimeTypes.PDF, parametros, true);
            String cedula = cliente == null ? String.valueOf(idClienteActual) : cliente.getNumero_cedula();
            reporteEstadoCuenta = new DefaultStreamedContent(new ByteArrayInputStream(reporte), TiposMimeTypes.PDF.getMimeType(),
                    Reportes.REPORTE_ESTADO_CUENTA_CLIENTE.getNombreReporte() + "-" + cedula + "." + TiposMimeTypes.PDF.getExtension());
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    // =====================================================================
    // Detalle de la factura
    // =====================================================================
    public void seleccionarFacturaTabla(SelectEvent evento) {
        FacturaCredito fila = (FacturaCredito) evento.getObject();
        if (fila != null) {
            facturaSeleccionada = fila;
            cargarDetalle(fila.getIdFactura());
        }
    }

    private void cargarDetalle(Long idFactura) {
        try {
            detalle = servicioCxc.detalleFactura(idFactura);
            listaRecibos = servicioRecibo.obtenerRecibosPorFactura(idFactura);
            listaMovimientos = servicioRecibo.obtenerMovimientosFactura(idFactura);
            reciboAnular = null;
            motivoAnulacion = null;
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    private void limpiarDetalle() {
        facturaSeleccionada = null;
        detalle = null;
        listaRecibos = new ArrayList<>();
        listaMovimientos = new ArrayList<>();
        reciboAnular = null;
        motivoAnulacion = null;
    }

    public String nombreMedioPago(Long idMedioPago) {
        String nombre = idMedioPago == null ? null : nombresMedioPago.get(idMedioPago);
        return nombre == null ? "" : nombre;
    }

    public void imprimirRecibo(Recibo recibo) {
        try {
            byte[] reporte = servicioReporte.generarReporte(Reportes.REPORTE_RECIBOS, TiposMimeTypes.PDF, parametrosRecibo(recibo), false);
            reporteRecibo = new DefaultStreamedContent(new ByteArrayInputStream(reporte), TiposMimeTypes.PDF.getMimeType(),
                    Reportes.REPORTE_RECIBOS.getNombreReporte() + "-" + recibo.getId_recibo() + "." + TiposMimeTypes.PDF.getExtension());
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    private Map<String, Object> parametrosRecibo(Recibo recibo) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("idRecibo", recibo.getId_recibo());
        parametros.put("montoLetras", Utilitario.Convertir(recibo.getMonto_pago().toString(), true));
        parametros.put("moneda", "CRC");
        return parametros;
    }

    /**
     * Anular: muestra bajo el recibo el campo de motivo y la confirmación
     * (sin diálogo).
     */
    public void prepararAnulacion(Recibo recibo) {
        reciboAnular = recibo;
        motivoAnulacion = "";
    }

    public void cancelarAnulacion() {
        reciboAnular = null;
        motivoAnulacion = null;
    }

    public void confirmarAnulacion() {
        try {
            if (reciboAnular == null) {
                return;
            }
            Long idRecibo = reciboAnular.getId_recibo();
            servicioRecibo.anularRecibo(idRecibo, motivoAnulacion, Utilitario.obtenerUsuario().getLogin());
            MensajeUtil.agregarMensajeInfo(EtiquetasUtil.obtenerMensaje("mensaje.recibo.anulacion.recibo") + " - " + idRecibo);
            Long idFactura = detalle.getIdFactura();
            carteraDesactualizada = true;
            ultimoAbonoCliente = SIN_CLIENTE.equals(idClienteActual) ? null : servicioCxc.ultimoAbonoCliente(idClienteActual);
            cargarFacturasCliente();
            cargarDetalle(idFactura);
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    // =====================================================================
    // Cobro (uno o varios recibos, uno por factura)
    // =====================================================================
    public List<FacturaCredito> getFacturasMarcadas() {
        return facturasCliente.stream().filter(FacturaCredito::isMarcada).collect(Collectors.toList());
    }

    public int getCantidadMarcadas() {
        return (int) facturasCliente.stream().filter(FacturaCredito::isMarcada).count();
    }

    public BigDecimal getTotalAplicar() {
        BigDecimal total = BigDecimal.ZERO;
        for (FacturaCredito f : facturasCliente) {
            if (f.isMarcada() && f.getMontoAplicar() != null) {
                total = total.add(f.getMontoAplicar());
            }
        }
        return total;
    }

    /**
     * Qué muestra la columna derecha: RESULTADO (recibos recién generados),
     * COBRO (hay facturas marcadas) o DETALLE.
     */
    public String getModoPanel() {
        if (recibosGenerados != null && !recibosGenerados.isEmpty()) {
            return "RESULTADO";
        }
        return getCantidadMarcadas() > 0 ? "COBRO" : "DETALLE";
    }

    public String getTextoBotonCobro() {
        int cantidad = getCantidadMarcadas();
        return "Generar " + cantidad + (cantidad == 1 ? " recibo" : " recibos") + " por ₡" + formatoMonto(getTotalAplicar());
    }

    public Long getIdMedioPagoEfectivo() {
        return ServicioRecibo.MEDIO_PAGO_EFECTIVO;
    }

    /**
     * Medio de pago efectivo del cobro (botonera o lista "Otro").
     */
    public Long getIdMedioPagoCobro() {
        return MEDIO_OTRO.equals(medioRapido) ? idMedioPagoOtro : medioRapido;
    }

    public boolean isReferenciaObligatoria() {
        Long medio = getIdMedioPagoCobro();
        return medio != null && !ServicioRecibo.MEDIO_PAGO_EFECTIVO.equals(medio);
    }

    public List<MedioPago> getMediosPagoOtros() {
        Set<Long> rapidos = new HashSet<>();
        rapidos.add(1L);
        rapidos.add(3L);
        rapidos.add(4L);
        rapidos.add(7L);
        return listaMedioPago.stream().filter(m -> !rapidos.contains(m.getId_medio_pago())).collect(Collectors.toList());
    }

    /**
     * Marcar o desmarcar la casilla de una fila: al marcar, el monto a aplicar
     * se llena con el saldo de la factura.
     */
    public void alternarMarca(FacturaCredito factura) {
        recibosGenerados = new ArrayList<>();
        if (!factura.isCobrable()) {
            factura.setMarcada(false);
            return;
        }
        factura.setErrorCobro(null);
        factura.setNumeroTalonario(null);
        factura.setMontoAplicar(factura.isMarcada() ? factura.getMonto_restante() : null);
        if (!factura.isMarcada()) {
            aplicarFiltroFacturas();
        }
    }

    /**
     * "Cobrar esta factura" desde el detalle.
     */
    public void cobrarFacturaSeleccionada() {
        if (facturaSeleccionada == null) {
            return;
        }
        if (!facturaSeleccionada.isCobrable()) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje(facturaSeleccionada.isRechazada()
                    ? "mensaje.recibo.factura.rechazada.sustituir" : "mensaje.recibo.factura.con.estado.errornea"));
            return;
        }
        facturaSeleccionada.setMarcada(true);
        alternarMarca(facturaSeleccionada);
    }

    /**
     * Revisa el monto de una fila al cambiarlo.
     */
    public void validarMontoFila(FacturaCredito factura) {
        factura.setErrorCobro(errorMonto(factura));
    }

    private String errorMonto(FacturaCredito f) {
        if (f.getMontoAplicar() == null || f.getMontoAplicar().signum() <= 0) {
            return "El monto debe ser mayor que cero";
        }
        if (f.getMontoAplicar().compareTo(f.getMonto_restante()) > 0) {
            return "Supera el saldo (₡" + formatoMonto(f.getMonto_restante()) + ")";
        }
        return null;
    }

    /**
     * Reparte el monto recibido entre las facturas marcadas, de la más antigua
     * a la más nueva. Las que quedan sin monto se desmarcan; si sobra dinero se
     * avisa, porque no se maneja saldo a favor.
     */
    public void distribuir() {
        if (montoRecibido == null || montoRecibido.signum() <= 0) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.cobro.monto.recibido"));
            return;
        }
        List<FacturaCredito> marcadas = getFacturasMarcadas();
        marcadas.sort(Comparator.comparing(FacturaCredito::getFechaBaseCredito, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(FacturaCredito::getIdFactura));
        BigDecimal restante = montoRecibido;
        int desmarcadas = 0;
        for (FacturaCredito f : marcadas) {
            BigDecimal monto = restante.min(f.getMonto_restante());
            f.setErrorCobro(null);
            if (monto.signum() <= 0) {
                f.setMarcada(false);
                f.setMontoAplicar(null);
                desmarcadas++;
            } else {
                f.setMontoAplicar(monto);
                restante = restante.subtract(monto);
            }
        }
        if (desmarcadas > 0) {
            MensajeUtil.agregarMensajeInfo(desmarcadas + (desmarcadas == 1 ? " factura quedó" : " facturas quedaron") + " sin monto y se desmarcaron");
            aplicarFiltroFacturas();
        }
        if (restante.signum() > 0) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.cobro.sobrante") + " ₡" + formatoMonto(restante));
        }
    }

    public void cancelarCobro() {
        for (FacturaCredito f : facturasCliente) {
            f.setMarcada(false);
            f.setMontoAplicar(null);
            f.setNumeroTalonario(null);
            f.setErrorCobro(null);
        }
        recibosGenerados = new ArrayList<>();
        aplicarFiltroFacturas();
    }

    private void reiniciarCobro() {
        montoRecibido = null;
        medioRapido = ServicioRecibo.MEDIO_PAGO_EFECTIVO;
        idMedioPagoOtro = null;
        referencia = null;
        talonario = false;
        concepto = null;
    }

    private boolean validarCobroPantalla(List<FacturaCredito> marcadas) {
        boolean valido = true;
        Set<String> talonarios = new HashSet<>();
        for (FacturaCredito f : marcadas) {
            String error = errorMonto(f);
            if (error == null && talonario) {
                String numero = f.getNumeroTalonario() == null ? "" : f.getNumeroTalonario().trim();
                if (numero.isEmpty()) {
                    error = "Falta el número de talonario";
                } else if (!talonarios.add(numero)) {
                    error = "Número de talonario repetido";
                }
            }
            f.setErrorCobro(error);
            valido = valido && error == null;
        }
        if (!valido) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.cobro.revisar.filas"));
        }
        if (getIdMedioPagoCobro() == null || getIdMedioPagoCobro() <= 0) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.recibo.medio.pago.validacion"));
            valido = false;
        }
        if (isReferenciaObligatoria() && (referencia == null || referencia.trim().isEmpty())) {
            MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.recibo.numero.rrefencia.validacon"));
            valido = false;
        }
        if (montoRecibido != null && montoRecibido.signum() > 0 && montoRecibido.compareTo(getTotalAplicar()) != 0) {
            BigDecimal diferencia = montoRecibido.subtract(getTotalAplicar());
            MensajeUtil.agregarMensajeAdvertencia(diferencia.signum() > 0
                    ? EtiquetasUtil.obtenerMensaje("mensaje.cobro.sobrante") + " ₡" + formatoMonto(diferencia)
                    : EtiquetasUtil.obtenerMensaje("mensaje.cobro.excede.recibido") + " ₡" + formatoMonto(diferencia.negate()));
            valido = false;
        }
        return valido;
    }

    public void generarCobro() {
        try {
            List<FacturaCredito> marcadas = getFacturasMarcadas();
            if (marcadas.isEmpty()) {
                MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.recibo.seleccionar.factura"));
                return;
            }
            if (!validarCobroPantalla(marcadas)) {
                return;
            }
            List<LineaCobro> lineas = new ArrayList<>();
            for (FacturaCredito f : marcadas) {
                lineas.add(new LineaCobro(f.getIdFactura(), f.getNumeroConsecutivo(), f.getMontoAplicar(),
                        talonario ? f.getNumeroTalonario() : null));
            }
            DatosCobro datos = new DatosCobro();
            datos.setIdCliente(idClienteActual);
            datos.setIdMedioPago(getIdMedioPagoCobro());
            datos.setReferencia(referencia);
            datos.setConcepto(concepto);
            datos.setTalonario(talonario);
            datos.setLogin(Utilitario.obtenerUsuario().getLogin());

            List<Recibo> generados = servicioRecibo.guardarCobro(lineas, datos);

            carteraDesactualizada = true;
            ultimoAbonoCliente = SIN_CLIENTE.equals(idClienteActual) ? null : servicioCxc.ultimoAbonoCliente(idClienteActual);
            cargarFacturasCliente();
            if (detalle != null) {
                cargarDetalle(detalle.getIdFactura());
            }
            reiniciarCobro();
            recibosGenerados = generados;
            MensajeUtil.agregarMensajeInfo(EtiquetasUtil.obtenerMensaje("mensaje.recibo.generardo.exito") + " - "
                    + generados.stream().map(r -> String.valueOf(r.getId_recibo())).collect(Collectors.joining(", ")));
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    public void nuevoCobro() {
        recibosGenerados = new ArrayList<>();
        reiniciarCobro();
    }

    public BigDecimal getTotalRecibosGenerados() {
        BigDecimal total = BigDecimal.ZERO;
        for (Recibo r : recibosGenerados) {
            total = total.add(r.getMonto_pago());
        }
        return total;
    }

    public String consecutivoFactura(Long idFactura) {
        FacturaCredito f = buscarFacturaCliente(idFactura);
        return f == null ? String.valueOf(idFactura) : f.getNumeroConsecutivo();
    }

    public void imprimirRecibosGenerados() {
        try {
            if (recibosGenerados.isEmpty()) {
                return;
            }
            List<Map<String, Object>> parametros = new ArrayList<>();
            for (Recibo r : recibosGenerados) {
                parametros.add(parametrosRecibo(r));
            }
            byte[] reporte = servicioReporte.generarPdfVarios(Reportes.REPORTE_RECIBOS, parametros);
            String nombre = recibosGenerados.size() == 1 ? String.valueOf(recibosGenerados.get(0).getId_recibo())
                    : "cobro-" + recibosGenerados.get(0).getId_lote_cobro();
            reporteCobro = new DefaultStreamedContent(new ByteArrayInputStream(reporte), TiposMimeTypes.PDF.getMimeType(),
                    Reportes.REPORTE_RECIBOS.getNombreReporte() + "-" + nombre + "." + TiposMimeTypes.PDF.getExtension());
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    // =====================================================================
    // Búsqueda avanzada de facturas
    // =====================================================================
    public void buscarFacturasAvanzada() {
        try {
            listaFacturasAvanzada = servicioFactura.consultarFacturasPorFechaPorCondVentaPorUsuarioPorMedioPagoPorBodega(fechaInicio, fechaFin,
                    idCondicionVentaSeleccionado, idMedioPagoSeleccionado, idTipoFacturaSeleccionada, idBodegaSeleccionada,
                    usuarioSeleccionado, idEstadoSeleccionado);
            listaFacturasAvanzadaFiltro = null;
            if (listaFacturasAvanzada == null || listaFacturasAvanzada.isEmpty()) {
                listaFacturasAvanzada = new ArrayList<>();
                MensajeUtil.agregarMensajeAdvertencia(EtiquetasUtil.obtenerMensaje("mensaje.reciob.facutra.no.encontrada"));
            }
        } catch (Exception ex) {
            ExcepcionManager.manejarExcepcion(ex);
        }
    }

    public void abrirFacturaAvanzada(ConsultaFacturasModelo factura) {
        abrirFactura(factura.getIdFactura());
    }

    // =====================================================================
    /**
     * Mueve el paginador de una tabla a la página que contiene la fila
     * indicada (0 = primera página).
     */
    private void irAPagina(String idTabla, int indiceFila) {
        FacesContext contexto = FacesContext.getCurrentInstance();
        if (contexto == null || contexto.getViewRoot() == null) {
            return;
        }
        UIComponent componente = contexto.getViewRoot().findComponent(idTabla);
        if (componente instanceof DataTable) {
            DataTable tabla = (DataTable) componente;
            int filas = tabla.getRows() > 0 ? tabla.getRows() : 1;
            tabla.setFirst(indiceFila <= 0 ? 0 : (indiceFila / filas) * filas);
        }
    }

    private static String formatoMonto(BigDecimal monto) {
        DecimalFormat formato = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("es")));
        return formato.format(monto == null ? BigDecimal.ZERO : monto);
    }
}
