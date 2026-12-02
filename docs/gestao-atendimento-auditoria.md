# Qualidade e auditoria da empresa

O ADMIN local acessa **Qualidade do atendimento** (`/admin/qualidade`) e **Auditoria da empresa** (`/admin/auditoria`). A API exige exclusivamente ADMIN nos controllers e services. CLIENTE, SUPORTE e SUPER_ADMIN não acessam esses dados. A empresa vem do usuário autenticado no banco, nunca de um `empresaId` recebido do navegador.

## Avaliações e desempenho

- `GET /api/admin/avaliacoes`: páginas de 20 avaliações, da mais recente para a mais antiga. Filtros opcionais: `tecnicoId`, `nota` (1–5), `inicio`, `fim` (datas inclusivas), `page` (iniciando em zero). Exibe nota, comentário, protocolo, título, solicitante, equipe e data; o identificador do chamado continua sendo UUID.
- `GET /api/admin/suportes/desempenho`: páginas de 20 suportes vinculados à empresa, incluindo os desativados. Consolidado de todo o período: média de 1–5, quantidade de avaliações, chamados atribuídos, concluídos, em aberto e resoluções dentro do SLA.
- Cada chamado conta uma vez por técnico participante, incluindo o responsável legado. A presença simultânea como responsável e participante não duplica a nota. Um chamado compartilhado conta para cada técnico participante. Sem avaliações, a média é `null`, exibida como “Sem nota”.
- SLA considera chamados resolvidos/fechados com resolução e prazo registrados. Chamados sem prazo não entram no denominador. Cancelados não são concluídos nem ativos.
- As avaliações existentes são consultadas diretamente; excluir definitivamente um chamado também remove sua avaliação e muda os consolidados. A auditoria da exclusão permanece.

## Auditoria

`GET /api/admin/auditoria`: páginas de 20 eventos, ordenados por data e ID decrescentes. Filtros opcionais: `entidade`, `autorId`, `inicio`, `fim`, `page`. Eventos trazem autor, perfil no momento da ação, referência, ação, antes/depois em JSON e data. O front exibe os valores como texto, sem interpretar HTML.

São registrados: criação de conta pelo ADMIN ou cadastro público, aprovação, liberação/bloqueio de acesso, troca de perfil, criação e alterações de status/prioridade/categoria/atribuição do chamado, avaliações, primeira resposta, retornos automáticos de status, triagens/retriagens, cancelamentos, exclusão, configuração/restauração de SLA, diretrizes da IA e dados salvos do assistente. Ações automáticas usam “Sistema Cobyte”, sem atribuir a decisão da IA ao cliente.

As gravações usam a mesma transação da mudança; falhar na auditoria desfaz a alteração. Não há endpoint para editar ou excluir eventos. O registro armazena apenas campos permitidos, sem senhas, hashes, JWT, chaves internas ou binários. Nomes e identificadores do autor são preservados como fotografia do momento, sem FK para o autor ou chamado, para resistir a exclusões.

A trilha começa na implantação: não inventa autor ou valores anteriores para mudanças antigas. O histórico antigo dos chamados continua disponível em seu fluxo existente. A configuração atual `ddl-auto=update` cria a tabela `registro_auditoria` ao reiniciar a API; `bancoDeDados/005_saas_auditoria.sql` e `bancoDeDados/cobyte.sql` são referências SQL, não scripts executados por esta tarefa. Nenhuma alteração foi aplicada ao Neon durante os testes.

## Validação

Os testes de integração usam H2 e mocks de IA/STT, verificam bloqueio por perfil, isolamento por empresa, tentativas de filtrar por técnico/autor externo, paginação, notas e datas, ausência de duplicidade, antes/depois, ausência de segredos e preservação da auditoria após exclusão.
