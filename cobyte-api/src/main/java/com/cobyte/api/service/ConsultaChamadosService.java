package com.cobyte.api.service;

import com.cobyte.api.repository.UsuarioRepository;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.dto.response.PaginaResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.util.*;

/** Projeção de leitura: nenhuma coleção JPA ou conteúdo de evidência é materializado. */
@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class ConsultaChamadosService {
    private final NamedParameterJdbcTemplate jdbc;
    private final UsuarioRepository usuarios;
    private final EscopoEmpresaService escopo;

    private static final String TERMINAIS = "('RESOLVIDO','FECHADO','CANCELADO')";
    private static final String FROM = """
        from chamado c join empresa e on e.id=c.empresa_id
        join usuario s on s.id=c.solicitante_id
        left join usuario r on r.id=c.responsavel_id
        left join classificacao_ia ia on ia.chamado_id=c.id
        left join avaliacao a on a.id=c.avaliacao_id
        """;
    private static final String REFERENCIA = """
        coalesce(c.resolvido_em,(select min(p.inicio) from pausa_sla p where p.chamado_id=c.id and p.fim is null),:agora)
        """;
    private static final String RESTANTE = "(extract(epoch from c.prazo_resolucao)-extract(epoch from (" + REFERENCIA + ")))";
    private static final String NOVA = """
        exists(select 1 from mensagens m join usuario autor on autor.id=m.usuario_id
          where m.chamado_id=c.id and m.usuario_id<>:usuario
          and c.status not in ('RESOLVIDO','FECHADO','CANCELADO') and not m.visivel_apenas_suporte
          and ((:suporte=true and autor.perfil='CLIENTE') or (:suporte=false and autor.perfil in ('SUPORTE','ADMIN')))
          and m.id>coalesce((select l.ultima_mensagem_id from leitura_chamado l
            where l.chamado_id=c.id and l.usuario_id=:usuario),0))
        """;
    private Usuario usuario(Long id) {
        var u=usuarios.findById(id).orElseThrow();
        escopo.empresaId(u);
        return u;
    }
    private Map<String,Object> parametros(Usuario u) {
        var p=new HashMap<String,Object>();
        p.put("empresa",escopo.empresaId(u)); p.put("usuario",u.getId());
        p.put("suporte",u.getPerfil()!=PerfilUsuario.CLIENTE); p.put("agora",LocalDateTime.now());
        return p;
    }
    private String base(String visao, Usuario u) {
        if (!Set.of("ativos","historico","meus","todos").contains(visao))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Visão de chamados inválida");
        String w=" where c.empresa_id=:empresa";
        if (visao.equals("historico")) w+=" and c.status in "+TERMINAIS;
        if (Set.of("ativos","meus").contains(visao)) w+=" and c.status not in "+TERMINAIS;
        if (visao.equals("meus")) w+=u.getPerfil()==PerfilUsuario.CLIENTE
            ? " and c.solicitante_id=:usuario"
            : " and (c.responsavel_id=:usuario or exists(select 1 from chamado_tecnico t where t.chamado_id=c.id and t.usuario_id=:usuario))";
        return w;
    }
    public record Listagem(PaginaResponse<Map<String,Object>> pagina, Map<String,Long> status,
            Map<String,Long> prioridades, List<Map<String,Object>> responsaveis) {}

    public Listagem listar(Long id, String visao, Map<String,String> filtros, int page, int size) {
        var u=usuario(id); var p=parametros(u); String b=base(visao,u), w=b;
        String busca=filtros.getOrDefault("busca","").trim();
        if (busca.length()>255) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Busca deve ter até 255 caracteres");
        if (!busca.isEmpty()) {
            p.put("busca","%"+busca.toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%");
            w+=" and (lower(c.titulo) like :busca escape '!' or lower(coalesce(ia.titulo_gerado_ia,'')) like :busca escape '!' or lower(c.protocolo) like :busca escape '!' or cast(c.id_publico as varchar) like :busca escape '!')";
        }
        for (String campo: List.of("status","prioridade","origem")) {
            String v=filtros.getOrDefault(campo,"");
            if (!v.isBlank()) {
                if (campo.equals("prioridade") && v.equals("A_DEFINIR")) w+=" and c.prioridade is null";
                else if (campo.equals("prioridade") && v.equals("CANCELADO")) w+=" and c.status='CANCELADO'";
                else { p.put(campo,v); w+=" and c."+campo+"=:"+campo; }
            }
        }
        String tecnico=filtros.getOrDefault("responsavel","");
        if (tecnico.equals("sem-responsavel"))
            w+=" and c.responsavel_id is null and not exists(select 1 from chamado_tecnico t where t.chamado_id=c.id)";
        else if (!tecnico.isBlank()) {
            if (tecnico.startsWith("id:")) {
                try { p.put("tecnico",Long.parseLong(tecnico.substring(3))); }
                catch(NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Técnico inválido"); }
                w+=" and (c.responsavel_id=:tecnico or exists(select 1 from chamado_tecnico t where t.chamado_id=c.id and t.usuario_id=:tecnico))";
            } else {
                p.put("nomeTecnico",tecnico.replaceFirst("^nome:",""));
                w+=" and (r.nome=:nomeTecnico or exists(select 1 from chamado_tecnico t join usuario ut on ut.id=t.usuario_id where t.chamado_id=c.id and ut.nome=:nomeTecnico))";
            }
        }
        String data=visao.equals("historico")?"coalesce(c.cancelado_em,c.resolvido_em)":"c.aberto_em";
        for(String campo:List.of("inicio","fim")) {
            String v=filtros.getOrDefault(campo,"");
            if (!v.isBlank()) {
                try { p.put(campo,LocalDate.parse(v).plusDays(campo.equals("fim")?1:0).atStartOfDay()); }
                catch(java.time.format.DateTimeParseException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Data inválida"); }
                w+=" and "+data+(campo.equals("fim")?"<":">=")+":"+campo;
            }
        }
        String mensagem=filtros.getOrDefault("mensagem","");
        if (!mensagem.isBlank()) w+=" and "+(mensagem.equals("sim")?"":"not ")+NOVA;
        String sla=filtros.getOrDefault("sla","");
        String temSla="c.prazo_resolucao is not null and c.status<>'CANCELADO' and coalesce(c.prioridade,'')<>'MELHORIA'";
        if (sla.equals("pausado")) w+=" and c.status='AGUARDANDO_CLIENTE'";
        else if(sla.equals("sem-sla")) w+=" and c.status<>'AGUARDANDO_CLIENTE' and not ("+temSla+")";
        else if(sla.equals("vencido")) w+=" and "+temSla+" and "+RESTANTE+"<0";
        else if(!sla.isBlank()) {
            try { int horas=Integer.parseInt(sla); if(horas<1||horas>72) throw new NumberFormatException(); p.put("limiteSla",horas*3600); }
            catch(NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtro de SLA inválido"); }
            w+=" and "+temSla+" and c.status not in ('RESOLVIDO','FECHADO','CANCELADO','AGUARDANDO_CLIENTE') and "+RESTANTE+" between 0 and :limiteSla";
        }
        long total=Objects.requireNonNull(jdbc.queryForObject("select count(*) "+FROM+w,p,Long.class));
        int paginas=(int)((total+size-1)/size), atual=Math.min(page,Math.max(0,paginas-1));
        p.put("limite",size); p.put("offset",atual*size);
        var linhas=linhas(w+" order by c.aberto_em desc,c.id desc limit :limite offset :offset",p,true);
        var status=contar(b,p,"c.status");
        var prioridades=contar(b,p,"case when c.status='CANCELADO' then 'CANCELADO' else coalesce(c.prioridade,'A_DEFINIR') end");
        var responsaveis=jdbc.query("""
            select u.id,u.nome from usuario u where u.empresa_id=:empresa and
            exists(select 1 from chamado c where c.empresa_id=:empresa and
              (c.responsavel_id=u.id or exists(select 1 from chamado_tecnico t where t.chamado_id=c.id and t.usuario_id=u.id)))
            order by u.nome,u.id
            """,p,(rs,i)->Map.<String,Object>of("id",rs.getLong("id"),"nome",rs.getString("nome")));
        return new Listagem(new PaginaResponse<>(linhas,total,paginas,atual,size),status,prioridades,responsaveis);
    }
    private Map<String,Long> contar(String w,Map<String,Object> p,String coluna) {
        var resultado=new LinkedHashMap<String,Long>();
        jdbc.query("select "+coluna+" as chave,count(*) as quantidade "+FROM+w+" group by "+coluna,p,rs->{
            resultado.put(rs.getString("chave"),rs.getLong("quantidade"));
        });
        return resultado;
    }
    /** Compatibilidade para gráficos existentes: somente projeção, sem relato nem resumo técnico. */
    public List<Map<String,Object>> resumo(Long id,String escopoConsulta) {
        var u=usuario(id); var p=parametros(u);
        String w=" where c.empresa_id=:empresa";
        if (u.getPerfil()==PerfilUsuario.CLIENTE && !escopoConsulta.equals("empresa")) w+=" and c.solicitante_id=:usuario";
        var resultado=linhas(w+" order by c.aberto_em desc,c.id desc",p,false);
        var historicos=new HashMap<String,List<Map<String,Object>>>();
        jdbc.query("""
            select c.id_publico,h.valor_anterior,h.valor_novo,h.alterado_em
            from historico h join chamado c on c.id=h.chamado_id
            """+w+" "+"""
            and h.valor_novo in ('ABERTO','EM_ANALISE','EM_ATENDIMENTO','AGUARDANDO_CLIENTE',
              'AGUARDANDO_SOLICITANTE','RESOLVIDO','FECHADO','CANCELADO')
            order by h.alterado_em,h.id
            """,p,rs->{
                Map<String,Object> evento=new LinkedHashMap<>();
                evento.put("anterior",rs.getString("valor_anterior"));
                evento.put("status",rs.getString("valor_novo"));
                evento.put("alteradoEm",rs.getTimestamp("alterado_em").toLocalDateTime());
                historicos.computeIfAbsent(rs.getObject("id_publico").toString(),k->new ArrayList<>()).add(evento);
            });
        resultado.forEach(m->m.put("historicoStatus",historicos.getOrDefault(m.get("id").toString(),List.of())));
        return resultado;
    }
    private List<Map<String,Object>> linhas(String w,Map<String,Object> p,boolean incluirLeitura) {
        var linhas=jdbc.query("""
            select c.id as interno,c.id_publico,c.protocolo,c.titulo,ia.titulo_gerado_ia,c.status,c.prioridade,c.categoria,
            c.categoria_personalizada,c.triagem_status,c.origem,e.nome as empresa,s.nome as solicitante,c.solicitante_id,
            r.nome as responsavel,c.responsavel_id,c.aberto_em,c.resolvido_em,c.cancelado_em,c.prazo_resolucao,
            c.primeira_resposta_em,a.nota_avaliacao,
            """+RESTANTE+" as restante,"+(incluirLeitura?NOVA:"false")+" as nova "+FROM+w,p,(rs,i)->{
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("_interno",rs.getLong("interno")); m.put("id",rs.getObject("id_publico").toString());
                for(String[] campo: new String[][]{{"protocolo","protocolo"},{"titulo","titulo"},{"tituloGeradoIa","titulo_gerado_ia"},
                    {"triagemStatus","triagem_status"},{"status","status"},{"prioridade","prioridade"},{"categoria","categoria"},{"categoriaPersonalizada","categoria_personalizada"},
                    {"origem","origem"},{"empresa","empresa"},{"solicitante","solicitante"},{"responsavel","responsavel"}})
                    m.put(campo[0],rs.getString(campo[1]));
                for(String[] campo:new String[][]{{"abertoEm","aberto_em"},{"resolvidoEm","resolvido_em"},{"canceladoEm","cancelado_em"},
                    {"prazoResolucao","prazo_resolucao"},{"primeiraRespostaEm","primeira_resposta_em"}}) {
                    var t=rs.getTimestamp(campo[1]); m.put(campo[0],t==null?null:t.toLocalDateTime());
                }
                m.put("solicitanteId",rs.getLong("solicitante_id")); m.put("responsavelId",rs.getObject("responsavel_id"));
                m.put("notaAvaliacao",rs.getObject("nota_avaliacao")); m.put("temNovaMensagem",rs.getBoolean("nova"));
                boolean parado="AGUARDANDO_CLIENTE".equals(m.get("status"));
                boolean aplicavel=rs.getObject("restante")!=null && !"CANCELADO".equals(m.get("status")) && !"MELHORIA".equals(m.get("prioridade"));
                Long restante=aplicavel?rs.getLong("restante"):null;
                m.put("slaPausado",parado); m.put("slaResolucaoRestanteSegundos",restante);
                m.put("slaStatus",!aplicavel?"NAO_APLICAVEL":restante<0?"VIOLADO":Set.of("RESOLVIDO","FECHADO").contains(m.get("status"))?"CUMPRIDO":"NO_PRAZO");
                String texto=!aplicavel?"Sem SLA":(restante<0?"Vencido há ":"")+Math.abs(restante)/3600+"h "+Math.abs(restante)%3600/60+"min";
                m.put("slaTempoRestanteFormatado",(parado?"Pausado · ":"")+texto);
                return m;
            });
        if(linhas.isEmpty()) return linhas;
        var ids=linhas.stream().map(m->(Long)m.get("_interno")).toList();
        var equipe=new HashMap<Long,List<Map<String,Object>>>();
        var params=new HashMap<>(p); params.put("ids",ids);
        jdbc.query("""
            select t.chamado_id,u.id,u.nome from chamado_tecnico t join usuario u on u.id=t.usuario_id
            join chamado c on c.id=t.chamado_id where c.empresa_id=:empresa and u.empresa_id=:empresa and c.id in (:ids)
            order by u.nome,u.id
            """,params,rs->{equipe.computeIfAbsent(rs.getLong("chamado_id"),k->new ArrayList<>())
                .add(Map.of("id",rs.getLong("id"),"nome",rs.getString("nome")));});
        for(var m:linhas) m.put("tecnicos",equipe.getOrDefault((Long)m.remove("_interno"),List.of()));
        return linhas;
    }

    /** Usa alterações confirmadas no banco compartilhado, inclusive exclusões e mensagens. */
    public Map<String,String> revisao(Long id) {
        var u=usuario(id); var p=parametros(u);
        var audit=jdbc.queryForObject("select coalesce(max(id),0) as ultimo,count(*) as quantidade from registro_auditoria where empresa_id=:empresa",p,
            (rs,i)->rs.getLong("ultimo")+":"+rs.getLong("quantidade"));
        Long leitura=jdbc.queryForObject("""
            select coalesce(sum(l.ultima_mensagem_id),0) from leitura_chamado l join chamado c on c.id=l.chamado_id
            where c.empresa_id=:empresa and l.usuario_id=:usuario
            """,p,Long.class);
        return Map.of("revisao",audit+":"+leitura);
    }
}
