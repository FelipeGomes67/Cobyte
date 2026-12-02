package com.cobyte.api.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;
import java.util.ArrayList;
import java.util.List;

/** Captura somente o SQL preparado, sem os valores de parâmetros, no contexto H2 dos testes. */
public class CapturaSql implements StatementInspector {
    private static final ThreadLocal<List<String>> CONSULTAS = ThreadLocal.withInitial(ArrayList::new);
    @Override public String inspect(String sql) { CONSULTAS.get().add(sql); return sql; }
    public static void limpar() { CONSULTAS.remove(); }
    public static List<String> consultas() { return List.copyOf(CONSULTAS.get()); }
}
