# Evidências de resolução e fiscalização do ADMIN

## Resolver um chamado

O técnico SUPORTE participante, na mesma empresa e com chamado **Em atendimento**, seleciona **Resolvido** e clica em **Comprovar resolução**. A modal exige descrição de 10–4000 caracteres úteis e 1–10 arquivos novos, totalizando até 10 MB. O seletor de câmera/galeria/arquivos é o mesmo componente usado na abertura.

`POST /api/chamados/{uuid}/resolver` recebe multipart com a parte JSON `resolucao: {"descricao":"..."}` e partes `arquivos`. PNG, JPEG, WEBP e PDF passam pelas mesmas validações de assinatura binária, tamanho e nome seguro dos anexos existentes. Arquivos de abertura ou de resoluções anteriores não podem ser reaproveitados via identificador para satisfazer a exigência.

A evidência guarda descrição, técnico, data e vínculo de cada arquivo. O status muda na mesma transação e sob bloqueio do chamado. Falha no upload/validação desfaz a evidência e preserva o status. Repetir o envio após resolver retorna conflito; ao reabrir, o histórico permanece, mas uma nova resolução exige texto e arquivos novamente. `PATCH /status` com `RESOLVIDO` é recusado, inclusive para SUPORTE, evitando contornar a comprovação.

`GET /api/chamados/{uuid}/resolucoes?page=0` retorna páginas de 20 resoluções da mais recente para a mais antiga. Cliente e técnicos da empresa podem ler as evidências; os downloads mantêm autorização e headers seguros. Chamados legados continuam visíveis e podem não ter comprovação anterior à implantação.

## Consulta administrativa

O ADMIN abre o código/linha em **Gerenciar chamados** ou o protocolo em **Qualidade do atendimento**. A rota `/admin/chamados/{uuid}` mostra detalhes, conversa pública, notas internas, anexos, avaliação e evidências de resolução, com aviso de somente leitura.

No back-end, a empresa é validada em cada consulta/download. ADMIN de outra empresa e SUPER_ADMIN não acessam os dados. O ADMIN não pode alterar status, prioridade/categoria, atribuir/assumir, reabrir, reclassificar por IA, anexar ou enviar mensagens/notas, mesmo se for técnico legado. O cliente continua sem acesso a notas internas e respectivos anexos. As permissões administrativas de exclusão definitiva na listagem permanecem no fluxo de gerenciamento separado, com auditoria.

## Banco e validação

`evidencia_resolucao` referencia chamado e técnico; `anexos.evidencia_resolucao_id` referencia a resolução. A exclusão definitiva remove anexos antes das resoluções e preserva a trilha independente de auditoria. `006_evidencias_resolucao.sql` e o SQL completo são apenas referências; nenhum script foi aplicado ao Neon nesta tarefa. A configuração atual `ddl-auto=update` cria a estrutura ao reiniciar a API.

Testes com H2 e IA/STT simulados cobrem resolução sem comprovação, bypass por status, arquivos incompatíveis/excedentes, rollback de um lote parcialmente enviado, reabertura, repetição, isolamento por empresa, notas internas e restrições do ADMIN. Front-end verifica os limites compartilhados e o acesso às rotas.
