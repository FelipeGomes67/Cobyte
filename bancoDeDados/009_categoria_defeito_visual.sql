-- PostgreSQL: executar antes de iniciar a API com a nova categoria.
-- Apenas amplia CHECKs; nao altera registros, colunas, chaves ou relacionamentos.
-- Inclui nomes de constraints gerados pelo Hibernate e os do schema manual.
BEGIN;
SET LOCAL lock_timeout = '5s';
DO $$
DECLARE
    alvo RECORD;
    restricao RECORD;
BEGIN
    FOR alvo IN SELECT * FROM (VALUES
        ('chamado', 'categoria', 'ck_chamado_categoria'),
        ('classificacao_ia', 'categoria_sugerida', 'ck_classificacao_categoria_sugerida'),
        ('classificacao_ia', 'categoria_final', 'ck_classificacao_categoria_final')
    ) AS colunas(tabela, coluna, nome) LOOP
        -- Remove somente CHECKs de enum da coluna; outros CHECKs e FKs sao preservados.
        FOR restricao IN
            SELECT c.conname FROM pg_constraint c
            JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
            WHERE c.conrelid = to_regclass(alvo.tabela) AND c.contype = 'c'
              AND a.attname = alvo.coluna AND cardinality(c.conkey) = 1
              AND pg_get_constraintdef(c.oid) LIKE '%ERRO_FUNCIONAL%'
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', alvo.tabela, restricao.conname);
        END LOOP;
        EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I CHECK (%I IN (''INDISPONIBILIDADE'', ''ERRO_FUNCIONAL'', ''DEFEITO_VISUAL'', ''LENTIDAO'', ''ACESSO'', ''DUVIDA'', ''MELHORIA''))',
            alvo.tabela, alvo.nome, alvo.coluna);
    END LOOP;
END $$;
COMMIT;
