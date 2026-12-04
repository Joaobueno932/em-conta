-- Campos personalizados do cadastro de associados (protótipo: "Gerenciar campos personalizados", "Novo campo
-- personalizado", NA-05 e AD-07). Catálogo compartilhado; cada associado guarda um valor por campo.
--
-- Desativar tira o campo do formulário e preserva os valores. Excluir é lógico (decisão do responsável em
-- 02/12/2026): o campo sai do catálogo e da ficha, e os valores já gravados continuam no banco. O nome é único
-- entre os campos não excluídos, sem diferenciar maiúsculas nem acentos; um nome excluído pode ser reusado.
CREATE TABLE campo_personalizado (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(60) NOT NULL,
    tipo VARCHAR(15) NOT NULL,
    descricao VARCHAR(200) NULL,
    obrigatorio BOOLEAN NOT NULL DEFAULT FALSE,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    ordem INT NOT NULL,
    excluido_em DATETIME(6) NULL,
    nome_vigente VARCHAR(60) GENERATED ALWAYS AS (CASE WHEN excluido_em IS NULL THEN nome END) STORED,
    versao BIGINT NOT NULL DEFAULT 0,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NOT NULL,
    CONSTRAINT campo_personalizado_pk PRIMARY KEY (id),
    CONSTRAINT campo_personalizado_nome_uk UNIQUE (nome_vigente),
    CONSTRAINT campo_personalizado_tipo_ck CHECK (tipo IN ('TEXTO_CURTO', 'DATA', 'SIM_NAO')),
    CONSTRAINT campo_personalizado_excluido_ck CHECK (excluido_em IS NULL OR ativo = FALSE),
    CONSTRAINT campo_personalizado_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT campo_personalizado_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Valor normalizado pelo tipo: texto (até 200), data ISO (AAAA-MM-DD) ou SIM/NAO.
CREATE TABLE associado_campo_valor (
    associado_id BIGINT NOT NULL,
    campo_id BIGINT NOT NULL,
    valor VARCHAR(200) NOT NULL,
    CONSTRAINT associado_campo_valor_pk PRIMARY KEY (associado_id, campo_id),
    CONSTRAINT associado_campo_valor_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT associado_campo_valor_campo_fk FOREIGN KEY (campo_id) REFERENCES campo_personalizado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX associado_campo_valor_campo_ix ON associado_campo_valor (campo_id);
