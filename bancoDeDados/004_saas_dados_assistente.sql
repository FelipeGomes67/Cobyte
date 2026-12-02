-- Referência de atualização do esquema. Não executado automaticamente.
-- Preserva as diretrizes aplicadas; empresas antigas começam com campos vazios.
BEGIN;
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_ramo VARCHAR(120);
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_ramo_outro VARCHAR(120);
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_regime_operacao VARCHAR(160);
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_sistemas_criticos VARCHAR(600);
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_sistemas_internos VARCHAR(500);
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS assistente_informacoes_adicionais VARCHAR(1800);
COMMIT;
