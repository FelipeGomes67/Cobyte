-- Bloco 1. Executar no SQL Editor do Neon ANTES de iniciar a API atualizada.
-- Não cria banco, não remove usuários/chamados e preserva IDs, senhas e vínculos existentes.
-- Para escolher explicitamente a conta principal, substitua NULL abaixo pelo e-mail.
-- A empresa de destino dos dados de TESTE é a primeira empresa ativa por ID.
BEGIN;
LOCK TABLE usuario IN SHARE ROW EXCLUSIVE MODE;

DO $migracao$
DECLARE
    email_principal TEXT := NULL;
    principal_id BIGINT;
    destino_id BIGINT;
    candidatos INTEGER;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = current_schema() AND table_name = 'usuario' AND column_name = 'aprovado') THEN
        ALTER TABLE usuario ADD COLUMN aprovado BOOLEAN NOT NULL DEFAULT FALSE;
        -- Preserva acessos antigos; clientes anteriormente sem empresa continuam pendentes.
        UPDATE usuario SET aprovado = (perfil <> 'CLIENTE' OR empresa_id IS NOT NULL);
    END IF;

    IF email_principal IS NOT NULL THEN
        SELECT count(*), min(id) INTO candidatos, principal_id FROM usuario
        WHERE lower(email) = lower(email_principal) AND perfil IN ('ADMIN', 'SUPER_ADMIN');
    ELSE
        SELECT count(*), min(id) INTO candidatos, principal_id FROM usuario
        WHERE perfil = 'SUPER_ADMIN';
        IF candidatos = 0 THEN
            SELECT count(*), min(id) INTO candidatos, principal_id FROM usuario
            WHERE perfil = 'ADMIN' AND lower(split_part(email, '@', 1)) = 'admin';
        END IF;
        IF candidatos = 0 THEN
            SELECT count(*), min(id) INTO candidatos, principal_id FROM usuario WHERE perfil = 'ADMIN';
        END IF;
    END IF;
    IF candidatos <> 1 THEN
        RAISE EXCEPTION 'Conta principal ambígua ou inexistente: configure email_principal no script';
    END IF;

    SELECT id INTO destino_id FROM empresa WHERE ativa = TRUE ORDER BY id LIMIT 1;
    IF destino_id IS NULL AND EXISTS (SELECT 1 FROM usuario WHERE id <> principal_id AND empresa_id IS NULL) THEN
        RAISE EXCEPTION 'Cadastre uma empresa ativa antes de migrar usuários sem vínculo';
    END IF;

    ALTER TABLE usuario DROP CONSTRAINT IF EXISTS ck_usuario_perfil;
    ALTER TABLE usuario DROP CONSTRAINT IF EXISTS usuario_perfil_check;
    -- Role já existente é preservada em reexecuções; revoga a sessão ao promover.
    UPDATE usuario SET perfil = 'SUPER_ADMIN', empresa_id = NULL, aprovado = TRUE,
           versao_sessao = gen_random_uuid()
    WHERE id = principal_id AND perfil <> 'SUPER_ADMIN';
    UPDATE usuario SET empresa_id = destino_id, versao_sessao = gen_random_uuid()
    WHERE perfil <> 'SUPER_ADMIN' AND empresa_id IS NULL;

    IF EXISTS (SELECT 1 FROM usuario WHERE
        (perfil = 'SUPER_ADMIN' AND empresa_id IS NOT NULL) OR
        (perfil <> 'SUPER_ADMIN' AND empresa_id IS NULL)) THEN
        RAISE EXCEPTION 'Vínculo incompatível com o papel; nenhuma alteração será confirmada';
    END IF;
    ALTER TABLE usuario ADD CONSTRAINT ck_usuario_perfil
        CHECK (perfil IN ('CLIENTE', 'SUPORTE', 'ADMIN', 'SUPER_ADMIN'));
    ALTER TABLE usuario DROP CONSTRAINT IF EXISTS ck_usuario_empresa_perfil;
    ALTER TABLE usuario ADD CONSTRAINT ck_usuario_empresa_perfil
        CHECK ((perfil = 'SUPER_ADMIN' AND empresa_id IS NULL)
            OR (perfil <> 'SUPER_ADMIN' AND empresa_id IS NOT NULL));
END
$migracao$;

COMMIT;

-- Conferência sem expor senhas:
SELECT perfil, aprovado, count(*) AS quantidade FROM usuario GROUP BY perfil, aprovado ORDER BY perfil, aprovado;
