-- Bloco 5: executar antes de iniciar a API atualizada.
-- Metadados opcionais preservam classificações antigas e decisões humanas.
BEGIN;
ALTER TABLE classificacao_ia ADD COLUMN IF NOT EXISTS versao_prompt VARCHAR(40);
ALTER TABLE classificacao_ia ADD COLUMN IF NOT EXISTS versao_contexto_empresa VARCHAR(64);
ALTER TABLE classificacao_ia ADD COLUMN IF NOT EXISTS resumo_contexto_empresa TEXT;
COMMIT;
