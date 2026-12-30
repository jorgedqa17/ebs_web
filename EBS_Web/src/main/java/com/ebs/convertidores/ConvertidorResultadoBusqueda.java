package com.ebs.convertidores;

import com.ebs.modelos.cxc.ResultadoBusqueda;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.FacesConverter;

/**
 * Convierte la selección del buscador único de Control de Cuentas ("C:281" o
 * "F:175138") en un ResultadoBusqueda. Un texto libre que no corresponde a una
 * selección se convierte en null.
 *
 * @author Jorge Quesada Arias
 */
@FacesConverter(value = "ConvertidorResultadoBusqueda")
public class ConvertidorResultadoBusqueda implements Converter {

    @Override
    public Object getAsObject(FacesContext fc, UIComponent uic, String valor) {
        if (valor == null || !valor.matches("[CF]:-?\\d+")) {
            return null;
        }
        String[] partes = valor.split(":");
        ResultadoBusqueda resultado = new ResultadoBusqueda();
        resultado.setTipo(partes[0]);
        resultado.setId(Long.valueOf(partes[1]));
        resultado.setTitulo("");
        return resultado;
    }

    @Override
    public String getAsString(FacesContext fc, UIComponent uic, Object objeto) {
        if (objeto instanceof ResultadoBusqueda) {
            return ((ResultadoBusqueda) objeto).getClave();
        }
        return objeto == null ? "" : objeto.toString();
    }
}
