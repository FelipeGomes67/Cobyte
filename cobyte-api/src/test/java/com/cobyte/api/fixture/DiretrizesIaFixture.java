package com.cobyte.api.fixture;

public final class DiretrizesIaFixture {
    private DiretrizesIaFixture() {}
    public static final String TEXTO = """
            Segmento: Varejo com operação das 8h às 18h; vendas e pagamento são processos essenciais.
            Regra de Calibragem de Prioridade (siga estritamente os critérios abaixo sem rebaixar o nível):
            CRITICA (Nível máximo — não rebaixe para ALTA): Falhas totais, indisponibilidade do processo essencial, queda de rede da unidade ou incidente de segurança. Exemplo: Toda a rede da loja está fora do ar, impedindo as vendas.
            ALTA (Bloqueio operacional — não rebaixe para MEDIA): Atendimento ou operação principal de um posto bloqueados sem alternativa rápida. Exemplo: O único caixa do setor não consegue concluir pagamentos.
            MEDIA (Impacto parcial ou interno): Lentidão sem queda total, sistema interno afetado ou equipamento com alternativa disponível. Exemplo: A impressora administrativa falhou, mas há outra disponível.
            BAIXA (Sem impacto operacional): Dúvidas, periféricos secundários e ajustes simples sem bloqueio. Exemplo: Um usuário precisa de orientação para ajustar a visualização de um relatório.
            MELHORIA: Novos recursos ou melhorias sem falha ativa. Exemplo: A equipe sugere um novo filtro para consultar vendas.
            """.strip();
}
