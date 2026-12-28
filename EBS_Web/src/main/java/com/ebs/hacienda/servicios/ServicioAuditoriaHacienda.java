package com.ebs.hacienda.servicios;

import com.ebs.modelos.HallazgoAuditoria;
import com.powersystem.util.ServicioBase;
import java.math.BigInteger;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.Query;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pantalla "Auditoría Hacienda". Lee los hallazgos que deja el proceso nocturno y ejecuta las acciones del encargado.
 * Los únicos campos que se pueden cambiar están en {@link #CAMPOS_PERMITIDOS}; cada cambio es de un solo campo,
 * revalida el valor actual y deja registrado el usuario, el valor anterior y el aplicado.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class ServicioAuditoriaHacienda extends ServicioBase {

    private static final long serialVersionUID = 1L;

    public static final String URL_PANTALLA = "/xhtml/paginas/administracion/auditoriaHacienda.xhtml";

    /** entidad.campo -> {tabla, columna de llave, columna a cambiar, tipo (L = número, T = texto)} */
    private static final Map<String, String[]> CAMPOS_PERMITIDOS = new HashMap<>();

    static {
        CAMPOS_PERMITIDOS.put("PRODUCTO.id_tipo_tarifa_impuesto", new String[]{"searmedica.producto", "id_producto", "id_tipo_tarifa_impuesto", "L"});
        CAMPOS_PERMITIDOS.put("PRODUCTO.id_impuesto", new String[]{"searmedica.producto", "id_producto", "id_impuesto", "L"});
        CAMPOS_PERMITIDOS.put("PRODUCTO.codigo_cabys", new String[]{"searmedica.producto", "id_producto", "codigo_cabys", "T"});
        CAMPOS_PERMITIDOS.put("CLIENTE.id_codigo_actividad", new String[]{"searmedica.persona", "numero_cedula", "id_codigo_actividad", "L"});
    }

    /** El usuario puede ver y operar la pantalla si algún rol de sus perfiles la tiene asignada. */
    public boolean tienePantalla(String login) {
        if (login == null) {
            return false;
        }
        String sql = "SELECT count(*) FROM searmedica.usuario t1 "
                + " INNER JOIN searmedica.usuario_perfiles t2 ON t1.id_usuario = t2.id_usuario "
                + " INNER JOIN searmedica.perfiles_roles t4 ON t2.id_perfil = t4.id_perfil "
                + " INNER JOIN searmedica.pantallas_roles t5 ON t4.id_rol = t5.id_rol "
                + " INNER JOIN searmedica.pantalla t6 ON t5.id_pantalla = t6.id_pantalla "
                + " WHERE t1.login = :login AND t6.activo = 1 AND t6.url = :url";
        Number n = (Number) em.createNativeQuery(sql).setParameter("login", login).setParameter("url", URL_PANTALLA).getSingleResult();
        return n.intValue() > 0;
    }

    // ------------------------------------------------------------------ consulta

    /** Totales para el encabezado: {pendientes, prioridad alta pendiente, rechazos recientes pendientes, última corrida (texto), estado corrida}. */
    public Object[] resumen() {
        Number pendientes = (Number) em.createNativeQuery("SELECT count(*) FROM searmedica.auditoria_hacienda WHERE estado = 'PENDIENTE'").getSingleResult();
        Number altas = (Number) em.createNativeQuery("SELECT count(*) FROM searmedica.auditoria_hacienda WHERE estado = 'PENDIENTE' AND severidad = 'ALTA'").getSingleResult();
        Number ayer = (Number) em.createNativeQuery("SELECT count(*) FROM searmedica.auditoria_hacienda WHERE estado = 'PENDIENTE' "
                + " AND ultimo_rechazo >= CAST(now() AT TIME ZONE 'America/Costa_Rica' AS date) - 2").getSingleResult();
        List<?> corridas = em.createNativeQuery("SELECT to_char(inicio AT TIME ZONE 'America/Costa_Rica', 'DD/MM/YYYY HH24:MI'), estado "
                + " FROM searmedica.auditoria_hacienda_corrida WHERE estado <> 'EN_CURSO' ORDER BY id_corrida DESC LIMIT 1").getResultList();
        Object[] corrida = corridas.isEmpty() ? new Object[]{null, null} : (Object[]) corridas.get(0);
        return new Object[]{pendientes.longValue(), altas.longValue(), ayer.longValue(), corrida[0], corrida[1]};
    }

    private static final String COLUMNAS = "id_hallazgo, entidad, id_entidad, nombre_entidad, regla, origen, codigo_rechazo, severidad, rechazos, "
            + " ultimo_rechazo, ventas_90d, motivo, campo, valor_actual, valor_propuesto, propuesta, candidatos, evidencia, propuesta_aplicable, "
            + " estado, ultima_deteccion, fecha_estado, usuario_estado, comentario, valor_anterior, valor_aplicado";

    private String where(Map<String, String> f, Map<String, Object> parametros) {
        StringBuilder w = new StringBuilder(" WHERE 1 = 1 ");
        String estado = f.get("estado");
        if (estado != null && !estado.isEmpty()) {
            w.append(" AND estado = :estado ");
            parametros.put("estado", estado);
        }
        String tarjeta = f.get("tarjeta");
        if ("ALTA".equals(tarjeta)) {
            w.append(" AND severidad = 'ALTA' ");
        } else if ("RECIENTES".equals(tarjeta)) {
            w.append(" AND ultimo_rechazo >= CAST(now() AT TIME ZONE 'America/Costa_Rica' AS date) - 2 ");
        }
        String entidad = f.get("entidad");
        if (entidad != null && !entidad.isEmpty()) {
            w.append(" AND entidad = :entidad ");
            parametros.put("entidad", entidad);
        }
        String regla = f.get("regla");
        if (regla != null && !regla.isEmpty()) {
            w.append(" AND regla = :regla ");
            parametros.put("regla", regla);
        }
        String texto = f.get("texto");
        if (texto != null && !texto.trim().isEmpty()) {
            w.append(" AND (upper(nombre_entidad) LIKE :texto OR id_entidad LIKE :texto OR upper(coalesce(valor_actual, '')) LIKE :texto "
                    + " OR upper(coalesce(evidencia, '')) LIKE :texto) ");
            parametros.put("texto", "%" + texto.trim().toUpperCase() + "%");
        }
        return w.toString();
    }

    public long contar(Map<String, String> filtros) {
        Map<String, Object> p = new HashMap<>();
        Query q = em.createNativeQuery("SELECT count(*) FROM searmedica.auditoria_hacienda " + where(filtros, p));
        p.forEach(q::setParameter);
        return ((Number) q.getSingleResult()).longValue();
    }

    @SuppressWarnings("unchecked")
    public List<HallazgoAuditoria> listar(int desde, int cantidad, Map<String, String> filtros) {
        Map<String, Object> p = new HashMap<>();
        Query q = em.createNativeQuery("SELECT " + COLUMNAS + " FROM searmedica.auditoria_hacienda " + where(filtros, p)
                + " ORDER BY CASE severidad WHEN 'ALTA' THEN 1 WHEN 'MEDIA' THEN 2 ELSE 3 END, "
                + " CASE origen WHEN 'AMBOS' THEN 1 WHEN 'RECHAZO_DIA' THEN 2 ELSE 3 END, rechazos DESC, ventas_90d DESC, id_hallazgo");
        p.forEach(q::setParameter);
        q.setFirstResult(desde).setMaxResults(cantidad);
        List<HallazgoAuditoria> lista = new ArrayList<>();
        for (Object[] fila : (List<Object[]>) q.getResultList()) {
            lista.add(mapear(fila));
        }
        return lista;
    }

    @SuppressWarnings("unchecked")
    public HallazgoAuditoria obtener(Long id) {
        List<Object[]> filas = em.createNativeQuery("SELECT " + COLUMNAS + " FROM searmedica.auditoria_hacienda WHERE id_hallazgo = :id")
                .setParameter("id", id).getResultList();
        return filas.isEmpty() ? null : mapear(filas.get(0));
    }

    private static HallazgoAuditoria mapear(Object[] f) {
        HallazgoAuditoria h = new HallazgoAuditoria();
        int i = 0;
        h.setIdHallazgo(((Number) f[i++]).longValue());
        h.setEntidad((String) f[i++]);
        h.setIdEntidad((String) f[i++]);
        h.setNombreEntidad((String) f[i++]);
        h.setRegla((String) f[i++]);
        h.setOrigen((String) f[i++]);
        h.setCodigoRechazo((String) f[i++]);
        h.setSeveridad((String) f[i++]);
        h.setRechazos(((Number) f[i++]).intValue());
        h.setUltimoRechazo((Date) f[i++]);
        h.setVentas90d(((Number) f[i++]).intValue());
        h.setMotivo((String) f[i++]);
        h.setCampo((String) f[i++]);
        h.setValorActual((String) f[i++]);
        h.setValorPropuesto((String) f[i++]);
        h.setPropuesta((String) f[i++]);
        h.setCandidatos((String) f[i++]);
        h.setEvidencia((String) f[i++]);
        h.setPropuestaAplicable(Boolean.TRUE.equals(f[i++]));
        h.setEstado((String) f[i++]);
        h.setUltimaDeteccion((Date) f[i++]);
        h.setFechaEstado((Date) f[i++]);
        h.setUsuarioEstado((String) f[i++]);
        h.setComentario((String) f[i++]);
        h.setValorAnterior((String) f[i++]);
        h.setValorAplicado((String) f[i]);
        return h;
    }

    /** Opciones de reemplazo guardadas por la auditoría: [{valor, titulo, detalle}]. */
    public List<String[]> candidatos(HallazgoAuditoria h) {
        List<String[]> lista = new ArrayList<>();
        if (h.getCandidatos() == null || h.getCandidatos().isEmpty()) {
            return lista;
        }
        try {
            JSONArray a = new JSONArray(h.getCandidatos());
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.has("codigo") && "codigo_cabys".equals(h.getCampo())) {
                    lista.add(new String[]{o.getString("codigo"), o.getString("codigo"), o.optString("descripcion") + " · IVA " + o.optString("impuesto")});
                } else if (o.has("id")) {
                    lista.add(new String[]{o.getString("id"), o.optString("codigo"), o.optString("descripcion")});
                }
            }
        } catch (Exception e) {
            // candidatos mal formados: la pantalla simplemente no los ofrece
        }
        return lista;
    }

    // ------------------------------------------------------------------- acciones

    /**
     * Aplica el cambio de un solo campo. {@code valor} es null para usar la propuesta de la auditoría, o el código elegido de
     * la lista de candidatos. Devuelve un texto con lo hecho; lanza IllegalStateException con el motivo si no se puede aplicar.
     */
    public String aplicar(Long idHallazgo, String valor, String login) {
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!h.isPendiente()) {
            throw new IllegalStateException("El hallazgo ya no está pendiente (estado " + h.getEstado() + "). Actualice la lista.");
        }
        String[] regla = CAMPOS_PERMITIDOS.get(h.getEntidad() + "." + h.getCampo());
        if (regla == null) {
            throw new IllegalStateException("Este cambio no se puede aplicar desde la pantalla; corríjalo en el mantenimiento correspondiente.");
        }
        String nuevo;
        if (valor == null) {
            if (!h.isPropuestaAplicable()) {
                throw new IllegalStateException("Este hallazgo no tiene una propuesta que se pueda aplicar sola.");
            }
            nuevo = h.getValorPropuesto();
        } else {
            boolean permitido = false;
            for (String[] c : candidatos(h)) {
                permitido |= c[0].equals(valor);
            }
            if (!permitido) {
                throw new IllegalStateException("El valor elegido no está entre las opciones de este hallazgo.");
            }
            nuevo = valor;
        }
        boolean numerico = "L".equals(regla[3]);
        if (!esValorValido(h.getCampo(), nuevo, numerico)) {
            throw new IllegalStateException("El valor propuesto no es válido: " + nuevo);
        }

        Object llave = h.getEntidad().equals("PRODUCTO") ? (Object) Long.valueOf(h.getIdEntidad()) : h.getIdEntidad();
        String select = "SELECT " + regla[2] + " FROM " + regla[0] + " WHERE " + regla[1] + " = :llave";
        List<?> actuales = em.createNativeQuery(select).setParameter("llave", llave).getResultList();
        if (actuales.isEmpty()) {
            throw new IllegalStateException("El registro ya no existe.");
        }
        String actual = actuales.get(0) == null ? null : actuales.get(0).toString().trim();
        String esperado = "vacío".equals(h.getValorActual()) || h.getValorActual() == null || h.getValorActual().isEmpty() ? null : h.getValorActual().trim();
        if (esperado != null && "id_codigo_actividad".equals(h.getCampo()) && actual != null) {
            esperado = null; // para actividades el valor visible es el código CIIU, no el id: se omite la comparación exacta
        } else if (!(esperado == null ? actual == null || actual.isEmpty() : esperado.equals(actual))) {
            throw new IllegalStateException("El dato cambió desde la revisión (ahora: " + (actual == null ? "vacío" : actual) + "). Actualice la lista.");
        }

        Object valorNuevo = "NULL".equals(nuevo) ? null : (numerico ? (Object) Long.valueOf(nuevo) : nuevo);
        if (actualizarCampo(regla, llave, valorNuevo) != 1) {
            throw new IllegalStateException("No se pudo actualizar el registro.");
        }
        marcar(idHallazgo, "APLICADO", login, null, actual == null ? "vacío" : actual, nuevo);
        return h.getNombreEntidad() + ": " + h.getCampo() + " " + (actual == null ? "vacío" : actual) + " → " + nuevo;
    }

    // ---------------------------------------------------- datos de medicamento (-402)

    public static final String REGLA_MEDICAMENTO = "MEDICAMENTO_SIN_REGISTRO";

    private static volatile Boolean columnasMedicamento;

    /** Si ya se ejecutó producto_registro_medicamento.sql (columnas registro_medicamento y forma_farmaceutica). */
    public boolean hayColumnasMedicamento() {
        if (columnasMedicamento == null) {
            Number n = (Number) em.createNativeQuery("SELECT count(*) FROM information_schema.columns WHERE table_schema = 'searmedica' "
                    + " AND table_name = 'producto' AND column_name IN ('registro_medicamento', 'forma_farmaceutica')").getSingleResult();
            columnasMedicamento = n.intValue() == 2;
        }
        return columnasMedicamento;
    }

    /** {registro sanitario, forma farmacéutica} actuales del producto (null si están vacíos). */
    @SuppressWarnings("unchecked")
    public String[] datosMedicamento(Long idProducto) {
        if (!hayColumnasMedicamento()) {
            return new String[]{null, null};
        }
        List<Object[]> filas = em.createNativeQuery("SELECT registro_medicamento, forma_farmaceutica FROM searmedica.producto WHERE id_producto = :id")
                .setParameter("id", idProducto).getResultList();
        if (filas.isEmpty()) {
            return new String[]{null, null};
        }
        return new String[]{vacioANull(filas.get(0)[0]), vacioANull(filas.get(0)[1])};
    }

    /**
     * Guarda el registro sanitario y la forma farmacéutica en el producto del hallazgo y lo marca APLICADO a nombre del
     * usuario. Se guardan los valores anteriores para poder deshacer.
     */
    public String guardarDatosMedicamento(Long idHallazgo, String registro, String forma, String login) {
        if (!hayColumnasMedicamento()) {
            throw new IllegalStateException("Falta ejecutar el script producto_registro_medicamento.sql en la base de datos.");
        }
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!h.isPendiente()) {
            throw new IllegalStateException("El hallazgo ya no está pendiente. Actualice la lista.");
        }
        if (!REGLA_MEDICAMENTO.equals(h.getRegla()) || !"PRODUCTO".equals(h.getEntidad())) {
            throw new IllegalStateException("Este hallazgo no es de registro de medicamento.");
        }
        String r = registro == null ? "" : registro.trim();
        String f = forma == null ? "" : forma.trim().toUpperCase();
        if (r.isEmpty() || f.isEmpty()) {
            throw new IllegalStateException("Indique el registro sanitario y la forma farmacéutica (los dos).");
        }
        if (r.length() > 100) {
            throw new IllegalStateException("El registro sanitario admite máximo 100 caracteres.");
        }
        if (!f.matches("[A-Z0-9]{1,3}")) {
            throw new IllegalStateException("La forma farmacéutica es un código de hasta 3 letras o números (catálogo de Hacienda).");
        }
        Long idProducto = Long.valueOf(h.getIdEntidad());
        String[] antes = datosMedicamento(idProducto);
        int filas = em.createNativeQuery("UPDATE searmedica.producto SET registro_medicamento = CAST(:r AS VARCHAR), forma_farmaceutica = CAST(:f AS VARCHAR) WHERE id_producto = :id")
                .setParameter("r", r).setParameter("f", f).setParameter("id", idProducto).executeUpdate();
        if (filas != 1) {
            throw new IllegalStateException("No se encontró el producto.");
        }
        marcar(idHallazgo, "APLICADO", login, "Datos de medicamento registrados por " + login, unir(antes[0], antes[1]), unir(r, f));
        return h.getNombreEntidad() + ": registro " + r + ", forma farmacéutica " + f;
    }

    private String deshacerMedicamento(HallazgoAuditoria h, String login) {
        Long idProducto = Long.valueOf(h.getIdEntidad());
        String[] actual = datosMedicamento(idProducto);
        if (!unir(actual[0], actual[1]).equals(h.getValorAplicado())) {
            throw new IllegalStateException("Los datos del medicamento cambiaron después de guardarlos; no se deshace para no pisar otro cambio.");
        }
        String anterior = h.getValorAnterior() == null ? "|" : h.getValorAnterior();
        int corte = anterior.lastIndexOf('|');
        String registro = corte < 0 ? anterior : anterior.substring(0, corte);
        String forma = corte < 0 ? "" : anterior.substring(corte + 1);
        em.createNativeQuery("UPDATE searmedica.producto SET registro_medicamento = CAST(:r AS VARCHAR), forma_farmaceutica = CAST(:f AS VARCHAR) WHERE id_producto = :id")
                .setParameter("r", registro.isEmpty() ? null : registro).setParameter("f", forma.isEmpty() ? null : forma)
                .setParameter("id", idProducto).executeUpdate();
        marcar(h.getIdHallazgo(), "PENDIENTE", login, "Datos de medicamento deshechos por " + login, null, null);
        return h.getNombreEntidad() + ": se restauraron los datos de medicamento anteriores";
    }

    /** Forma guardada en valor_anterior / valor_aplicado: "registro|forma" (la forma nunca lleva '|'). */
    private static String unir(String registro, String forma) {
        return (registro == null ? "" : registro) + "|" + (forma == null ? "" : forma);
    }

    private static String vacioANull(Object v) {
        return v == null || v.toString().trim().isEmpty() ? null : v.toString().trim();
    }

    /** Restaura el valor anterior si el campo conserva el valor que se aplicó. */
    public String deshacer(Long idHallazgo, String login) {
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!h.isAplicado()) {
            throw new IllegalStateException("Solo se puede deshacer un cambio aplicado.");
        }
        if (REGLA_MEDICAMENTO.equals(h.getRegla())) {
            return deshacerMedicamento(h, login);
        }
        String[] regla = CAMPOS_PERMITIDOS.get(h.getEntidad() + "." + h.getCampo());
        if (regla == null) {
            throw new IllegalStateException("Este cambio no se puede deshacer desde la pantalla.");
        }
        boolean numerico = "L".equals(regla[3]);
        Object llave = h.getEntidad().equals("PRODUCTO") ? (Object) Long.valueOf(h.getIdEntidad()) : h.getIdEntidad();
        List<?> actuales = em.createNativeQuery("SELECT " + regla[2] + " FROM " + regla[0] + " WHERE " + regla[1] + " = :llave")
                .setParameter("llave", llave).getResultList();
        String actual = actuales.isEmpty() || actuales.get(0) == null ? null : actuales.get(0).toString().trim();
        String aplicado = "NULL".equals(h.getValorAplicado()) ? null : h.getValorAplicado();
        if (actuales.isEmpty() || !(aplicado == null ? actual == null : aplicado.equals(actual))) {
            throw new IllegalStateException("El dato cambió después de aplicar; no se deshace para no pisar otro cambio.");
        }
        String anterior = h.getValorAnterior();
        boolean eraVacio = anterior == null || "vacío".equals(anterior);
        actualizarCampo(regla, llave, eraVacio ? null : (numerico ? (Object) Long.valueOf(anterior) : anterior));
        marcar(idHallazgo, "PENDIENTE", login, "Cambio deshecho por " + login, null, null);
        return h.getNombreEntidad() + ": " + h.getCampo() + " vuelve a " + (eraVacio ? "vacío" : anterior);
    }

    public void ignorar(Long idHallazgo, String login, String motivo) {
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!h.isPendiente()) {
            throw new IllegalStateException("El hallazgo ya no está pendiente. Actualice la lista.");
        }
        if (motivo == null || motivo.trim().length() < 3) {
            throw new IllegalStateException("Indique el motivo para ignorar el hallazgo.");
        }
        marcar(idHallazgo, "IGNORADO", login, motivo.trim(), null, null);
    }

    public void marcarResuelto(Long idHallazgo, String login, String comentario) {
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!h.isPendiente()) {
            throw new IllegalStateException("El hallazgo ya no está pendiente. Actualice la lista.");
        }
        marcar(idHallazgo, "RESUELTO", login, comentario == null || comentario.trim().isEmpty() ? "Corregido a mano" : comentario.trim(), null, null);
    }

    /** Reabre un hallazgo ignorado o resuelto a mano. */
    public void reabrir(Long idHallazgo, String login) {
        HallazgoAuditoria h = bloquear(idHallazgo);
        if (!"IGNORADO".equals(h.getEstado()) && !"RESUELTO".equals(h.getEstado())) {
            throw new IllegalStateException("Solo se reabren hallazgos ignorados o resueltos.");
        }
        marcar(idHallazgo, "PENDIENTE", login, "Reabierto por " + login, null, null);
    }

    // -------------------------------------------------------------------- internos

    @SuppressWarnings("unchecked")
    private HallazgoAuditoria bloquear(Long id) {
        List<Object[]> filas = em.createNativeQuery("SELECT " + COLUMNAS + " FROM searmedica.auditoria_hacienda WHERE id_hallazgo = :id FOR UPDATE")
                .setParameter("id", id).getResultList();
        if (filas.isEmpty()) {
            throw new IllegalStateException("El hallazgo no existe.");
        }
        return mapear(filas.get(0));
    }

    /**
     * UPDATE del campo permitido. Un null va como NULL literal: como parámetro, Hibernate lo envía como bytea y
     * PostgreSQL lo rechaza en columnas bigint ("is of type bigint but expression is of type bytea").
     */
    private int actualizarCampo(String[] regla, Object llave, Object valor) {
        Query update = em.createNativeQuery("UPDATE " + regla[0] + " SET " + regla[2] + " = " + (valor == null ? "NULL" : ":nuevo")
                + " WHERE " + regla[1] + " = :llave");
        update.setParameter("llave", llave);
        if (valor != null) {
            update.setParameter("nuevo", valor);
        }
        return update.executeUpdate();
    }

    private void marcar(Long id, String estado, String login, String comentario, String anterior, String aplicado) {
        em.createNativeQuery("UPDATE searmedica.auditoria_hacienda SET estado = :estado, fecha_estado = :ahora, usuario_estado = :login, "
                + " comentario = coalesce(CAST(:comentario AS TEXT), comentario), valor_anterior = coalesce(CAST(:anterior AS TEXT), valor_anterior), "
                + " valor_aplicado = coalesce(CAST(:aplicado AS TEXT), valor_aplicado) WHERE id_hallazgo = :id")
                .setParameter("estado", estado).setParameter("ahora", new Timestamp(System.currentTimeMillis()))
                .setParameter("login", login).setParameter("comentario", comentario)
                .setParameter("anterior", anterior).setParameter("aplicado", aplicado).setParameter("id", id).executeUpdate();
    }

    private static boolean esValorValido(String campo, String valor, boolean numerico) {
        if (valor == null) {
            return false;
        }
        if ("NULL".equals(valor)) {
            return !"id_codigo_actividad".equals(campo) && !"codigo_cabys".equals(campo);
        }
        if ("codigo_cabys".equals(campo)) {
            return valor.matches("\\d{13}");
        }
        if (numerico) {
            return valor.matches("\\d{1,18}") && !new BigInteger(valor).equals(BigInteger.valueOf(-1));
        }
        return false;
    }
}
