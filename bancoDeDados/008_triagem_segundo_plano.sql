-- Executar antes de iniciar a API atualizada. Compatível com Neon PostgreSQL.
-- Registros antigos mantêm triagem_status NULL e não são reclassificados.
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_status VARCHAR(20);
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_tentativas INTEGER;
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_disponivel_em TIMESTAMP;
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_lease_ate TIMESTAMP;
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_token VARCHAR(36);
ALTER TABLE chamado ADD COLUMN IF NOT EXISTS triagem_contexto TEXT;
CREATE INDEX IF NOT EXISTS idx_chamado_triagem_fila ON chamado (triagem_status, triagem_disponivel_em, triagem_lease_ate, id);
