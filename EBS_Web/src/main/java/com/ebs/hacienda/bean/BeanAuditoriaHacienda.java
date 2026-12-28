package com.ebs.hacienda.bean;

import com.ebs.entidades.Usuario;
import com.ebs.hacienda.servicios.ServicioAuditoriaHacienda;
import com.ebs.modelos.HallazgoAuditoria;
import com.powersystem.utilitario.JSFUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.faces.application.FacesMessage;
import javax.faces.bean.ManagedBean;
import javax.faces.bean.ViewScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import lombok.Getter;
import lombok.Setter;

/**
 * Pantalla "Auditoría Hacienda": lista de hallazgos que dejó la revisión nocturna, detalle y acciones del encargado.
 * Los mensajes se muestran en la propia pantalla (componente {@code msgAud}) y no en el growl global.
 */
@ManagedBean
@ViewScoped
public class BeanAuditoriaHacienda implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int PAGINA = 15;
    public static final String ID_MENSAJES = "form_sisadmin:msgAud";

    @Inject
    private ServicioAuditoriaHacienda servicio;

    @Getter
    private boolean autorizado;
    private String login;

    // filtros
    @Getter
    @Setter
    private String filtroEstado = "PENDIENTE";
    @Getter
    @Setter
    private String filtroTarjeta = "";
    @Getter
    @Setter
    private String filtroTexto = "";
    @Getter
    @Setter
    private String filtroEntidad = "";
    @Getter
    @Setter
    private String filtroRegla = "";

    // datos de la lista
    @Getter
    private List<HallazgoAuditoria> hallazgos = new ArrayList<>();
    @Getter
    private long total;
    private int limite = PAGINA;
    @Getter
    private long pendientes;
    @Getter
    private long altas;
    @Getter
    private long recientes;
    @Getter
    private String ultimaCorrida;
    @Getter
    private String estadoCorrida;

    // detalle y acciones
    @Getter
    private HallazgoAuditoria seleccionado;
    @Getter
    private List<String[]> candidatos = new ArrayList<>();
    @Getter
    private String valorElegido;
    @Getter
    private String textoConfirmacion;
    @Getter
    @Setter
    private String motivoIgnorar;
    @Getter
    @Setter
    private String motivoRapido;
    @Getter
    @Setter
    private String comentarioResuelto;

    // datos de medicamento (hallazgos MEDICAMENTO_SIN_REGISTRO)
    @Getter
    @Setter
    private String registroMedicamento;
    @Getter
    @Setter
    private String formaFarmaceutica;
    @Getter
    private boolean editarMedicamento;
    @Getter
    private boolean faltanColumnasMedicamento;

    @PostConstruct
    public void init() {
        Usuario usuario = (Usuario) JSFUtil.obtenerDeSesion("Usuario");
        login = usuario == null ? null : usuario.getLogin();
        try {
            autorizado = servicio.tienePantalla(login);
        } catch (Exception e) {
            autorizado = false;
        }
        if (autorizado) {
            refrescar();
        }
    }

    // ------------------------------------------------------------------ consulta

    private Map<String, String> filtros() {
        Map<String, String> f = new HashMap<>();
        f.put("estado", filtroEstado);
        f.put("tarjeta", filtroTarjeta);
        f.put("texto", filtroTexto);
        f.put("entidad", filtroEntidad);
        f.put("regla", filtroRegla);
        return f;
    }

    public void refrescar() {
        if (!autorizado) {
            return;
        }
        try {
            total = servicio.contar(filtros());
            hallazgos = servicio.listar(0, limite, filtros());
            Object[] r = servicio.resumen();
            pendientes = (Long) r[0];
            altas = (Long) r[1];
            recientes = (Long) r[2];
            ultimaCorrida = (String) r[3];
            estadoCorrida = (String) r[4];
        } catch (Exception e) {
            mensaje(FacesMessage.SEVERITY_ERROR, "No se pudo cargar la lista. Intente de nuevo.");
        }
    }

    public void filtrar() {
        limite = PAGINA;
        refrescar();
    }

    public void verTarjeta(String tarjeta) {
        filtroTarjeta = tarjeta;
        filtroEstado = "PENDIENTE";
        filtrar();
    }

    public void limpiarFiltros() {
        filtroTarjeta = "";
        filtroTexto = "";
        filtroEntidad = "";
        filtroRegla = "";
        filtroEstado = "PENDIENTE";
        filtrar();
    }

    public void cargarMas() {
        limite += PAGINA;
        refrescar();
    }

    public boolean isHayMas() {
        return hallazgos.size() < total;
    }

    public int getFiltrosActivos() {
        int n = 0;
        n += vacio(filtroTexto) ? 0 : 1;
        n += "PENDIENTE".equals(filtroEstado) ? 0 : 1;
        n += vacio(filtroEntidad) ? 0 : 1;
        n += vacio(filtroRegla) ? 0 : 1;
        n += vacio(filtroTarjeta) ? 0 : 1;
        return n;
    }

    /** El web.xml convierte "" en null al enviar (INTERPRET_EMPTY_STRING_SUBMITTED_VALUES_AS_NULL), p. ej. al elegir "Todos". */
    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    public boolean isCorridaParcial() {
        return "PARCIAL".equals(estadoCorrida);
    }

    // -------------------------------------------------------------------- detalle

    public void abrirDetalle(Long id) {
        valorElegido = null;
        motivoIgnorar = null;
        motivoRapido = null;
        comentarioResuelto = null;
        seleccionado = servicio.obtener(id);
        candidatos = seleccionado == null ? new ArrayList<String[]>() : servicio.candidatos(seleccionado);
        cargarDatosMedicamento();
        if (seleccionado == null) {
            mensaje(FacesMessage.SEVERITY_WARN, "El hallazgo ya no existe. Se actualizó la lista.");
            refrescar();
        }
    }

    /** Confirmación del cambio propuesto por la auditoría. */
    public void prepararAplicar() {
        valorElegido = null;
        if (seleccionado != null) {
            textoConfirmacion = "Cambiar " + seleccionado.getNombreEntidad() + ": " + etiquetaCampo(seleccionado.getCampo()) + " "
                    + legible(seleccionado.getValorActual()) + " → " + legible(seleccionado.getValorPropuesto());
        }
    }

    /** Confirmación de un candidato elegido por el encargado. */
    public void prepararCandidato(String valor) {
        valorElegido = valor;
        String descripcion = valor;
        for (String[] c : candidatos) {
            if (c[0].equals(valor)) {
                descripcion = c[1] + " (" + c[2] + ")";
            }
        }
        textoConfirmacion = "Cambiar " + seleccionado.getNombreEntidad() + ": " + etiquetaCampo(seleccionado.getCampo()) + " "
                + legible(seleccionado.getValorActual()) + " → " + descripcion;
    }

    private static String legible(String v) {
        return v == null || v.isEmpty() || "NULL".equals(v) ? "(vacío)" : v;
    }

    private static String etiquetaCampo(String campo) {
        if (campo == null) {
            return "";
        }
        switch (campo) {
            case "id_tipo_tarifa_impuesto":
                return "tarifa de impuesto";
            case "id_impuesto":
                return "impuesto";
            case "codigo_cabys":
                return "CAByS";
            case "id_codigo_actividad":
                return "actividad económica";
            default:
                return campo;
        }
    }

    // -------------------------------------------------------------------- acciones

    private boolean permitido() {
        if (!autorizado || seleccionado == null) {
            mensaje(FacesMessage.SEVERITY_ERROR, "No tiene permiso para esta acción.");
            return false;
        }
        return true;
    }

    public void aplicar() {
        if (!permitido()) {
            return;
        }
        ejecutar("Cambio aplicado", () -> servicio.aplicar(seleccionado.getIdHallazgo(), valorElegido, login));
    }

    /** Muestra el formulario de medicamento solo en hallazgos de producto -402 pendientes, precargado con lo que ya tenga. */
    private void cargarDatosMedicamento() {
        registroMedicamento = null;
        formaFarmaceutica = null;
        editarMedicamento = false;
        faltanColumnasMedicamento = false;
        if (seleccionado == null || !"PRODUCTO".equals(seleccionado.getEntidad())
                || !ServicioAuditoriaHacienda.REGLA_MEDICAMENTO.equals(seleccionado.getRegla())) {
            return;
        }
        try {
            if (!servicio.hayColumnasMedicamento()) {
                faltanColumnasMedicamento = true;
                return;
            }
            String[] datos = servicio.datosMedicamento(Long.valueOf(seleccionado.getIdEntidad()));
            registroMedicamento = datos[0];
            formaFarmaceutica = datos[1];
            editarMedicamento = seleccionado.isPendiente();
        } catch (Exception e) {
            mensaje(FacesMessage.SEVERITY_ERROR, "No se pudieron leer los datos del medicamento.");
        }
    }

    public static final String ID_MENSAJES_MEDICAMENTO = "form_sisadmin:msgMed";

    /**
     * Guarda desde el propio detalle. Si hay un error de validación, el panel queda abierto con lo escrito y el mensaje
     * junto al formulario; solo se cierra cuando se guardó bien.
     */
    public void guardarMedicamento() {
        if (!permitido()) {
            return;
        }
        try {
            String detalle = servicio.guardarDatosMedicamento(seleccionado.getIdHallazgo(), registroMedicamento, formaFarmaceutica, login);
            mensaje(FacesMessage.SEVERITY_INFO, "Datos de medicamento guardados: " + detalle);
            org.primefaces.context.RequestContext.getCurrentInstance().execute("PF('detalleAud').hide();");
            seleccionado = null;
            refrescar();
        } catch (Exception e) {
            Throwable causa = e;
            while (causa.getCause() != null && !(causa instanceof IllegalStateException)) {
                causa = causa.getCause();
            }
            String texto = causa instanceof IllegalStateException ? causa.getMessage() : "No se pudieron guardar los datos. Intente de nuevo.";
            FacesContext.getCurrentInstance().addMessage(ID_MENSAJES_MEDICAMENTO, new FacesMessage(FacesMessage.SEVERITY_WARN, texto, null));
            FacesContext.getCurrentInstance().validationFailed();
        }
    }

    public void deshacer() {
        if (!permitido()) {
            return;
        }
        ejecutar("Cambio deshecho", () -> servicio.deshacer(seleccionado.getIdHallazgo(), login));
    }

    public void ignorar() {
        if (!permitido()) {
            return;
        }
        String motivo = ((motivoRapido == null || motivoRapido.isEmpty()) ? "" : motivoRapido)
                + ((motivoIgnorar == null || motivoIgnorar.trim().isEmpty()) ? "" : (motivoRapido == null || motivoRapido.isEmpty() ? "" : ": ") + motivoIgnorar.trim());
        ejecutar("Hallazgo ignorado", () -> {
            servicio.ignorar(seleccionado.getIdHallazgo(), login, motivo);
            return seleccionado.getNombreEntidad();
        });
    }

    public void resolver() {
        if (!permitido()) {
            return;
        }
        ejecutar("Marcado como resuelto", () -> {
            servicio.marcarResuelto(seleccionado.getIdHallazgo(), login, comentarioResuelto);
            return seleccionado.getNombreEntidad();
        });
    }

    public void reabrir() {
        if (!permitido()) {
            return;
        }
        ejecutar("Hallazgo reabierto", () -> {
            servicio.reabrir(seleccionado.getIdHallazgo(), login);
            return seleccionado.getNombreEntidad();
        });
    }

    private interface Accion {

        String ejecutar();
    }

    private void ejecutar(String titulo, Accion accion) {
        boolean ok = false;
        try {
            String detalle = accion.ejecutar();
            mensaje(FacesMessage.SEVERITY_INFO, titulo + ": " + detalle);
            ok = true;
        } catch (IllegalStateException e) {
            mensaje(FacesMessage.SEVERITY_WARN, e.getMessage());
        } catch (Exception e) {
            Throwable causa = e;
            while (causa.getCause() != null && !(causa instanceof IllegalStateException)) {
                causa = causa.getCause();
            }
            mensaje(causa instanceof IllegalStateException ? FacesMessage.SEVERITY_WARN : FacesMessage.SEVERITY_ERROR,
                    causa instanceof IllegalStateException ? causa.getMessage() : "No se pudo completar la acción. Intente de nuevo.");
        }
        org.primefaces.context.RequestContext.getCurrentInstance().execute("PF('detalleAud').hide();PF('confirmAud').hide();PF('ignorarAud').hide();PF('resolverAud').hide();");
        if (ok) {
            seleccionado = null;
        }
        refrescar();
    }

    private static void mensaje(FacesMessage.Severity severidad, String texto) {
        FacesContext.getCurrentInstance().addMessage(ID_MENSAJES, new FacesMessage(severidad, texto, null));
    }

    // ------------------------------------------------------------ listas para filtros

    public List<String[]> getReglas() {
        List<String[]> lista = new ArrayList<>();
        String[][] datos = {
            {"CABYS_INEXISTENTE", "CAByS no existe"}, {"CABYS_FORMATO", "CAByS mal formado"}, {"CABYS_SIN_DATO", "Sin CAByS"},
            {"EXENTO_SIN_TARIFA", "Exento sin tarifa"}, {"EXENTO_CON_IMPUESTO", "Exento incoherente"}, {"TARIFA_VS_CABYS", "Tarifa vs CAByS"},
            {"TARIFA_NO_PERMITIDA", "Tarifa transitoria"}, {"LINEA_TARIFA_DISTINTA", "Se facturó con otra tarifa"},
            {"MEDICAMENTO_SIN_REGISTRO", "Medicamento sin registro"}, {"ALCOHOL_SIN_REGISTRO", "Alcohol sin registro"}, {"AGRO_1PCT", "Agro 1%"},
            {"CLIENTE_CEDULA", "Cédula sin registro"}, {"CLIENTE_SIN_ACTIVIDAD", "Cliente sin actividad"},
            {"CLIENTE_ACTIVIDAD_INACTIVA", "Actividad inactiva"}, {"CLIENTE_OMISO", "Cliente omiso/moroso"},
            {"FACTURA_RECHAZADA", "Factura rechazada"}, {"RECHAZO_NUEVO", "Rechazo sin causa"}};
        for (String[] d : datos) {
            lista.add(d);
        }
        return lista;
    }
}
