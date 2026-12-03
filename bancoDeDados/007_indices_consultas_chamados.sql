-- Índices de leitura para listagens, revisões e dashboard de gestão.
-- Idempotente: executar uma vez no SQL Editor do Neon, preferencialmente fora do pico.
-- Não altera nem remove registros. Em bases grandes, criar cada índice com CONCURRENTLY
-- fora de uma transação para reduzir bloqueios de escrita.
CREATE INDEX IF NOT EXISTS idx_chamado_empresa_abertura ON chamado (empresa_id, aberto_em DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_chamado_empresa_status_abertura ON chamado (empresa_id, status, aberto_em DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_chamado_empresa_solicitante ON chamado (empresa_id, solicitante_id, aberto_em DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_mensagem_chamado_ordem ON mensagens (chamado_id, id);
CREATE INDEX IF NOT EXISTS idx_pausa_chamado_fim_inicio ON pausa_sla (chamado_id, fim, inicio);
CREATE INDEX IF NOT EXISTS idx_auditoria_empresa_id ON registro_auditoria (empresa_id, id);
