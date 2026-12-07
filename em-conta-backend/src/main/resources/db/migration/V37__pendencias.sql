-- M7 — Pendências cadastrais (decisões provisórias de 06/12/2026, ver docs/decisoes-provisorias.md).
-- Abertas à mão ou por regras automáticas, conferidas de novo a cada mudança no cadastro. A automática fecha
-- sozinha quando a regra deixa de valer; a manual é resolvida por quem trata, com o motivo.

CREATE TABLE pendencia (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    categoria VARCHAR(20) NOT NULL,
    descricao VARCHAR(300) NOT NULL,
    origem VARCHAR(12) NOT NULL,
    -- Regra que abriu a pendência automática (nula na manual) e o que ela aponta (tipo de documento, associado
    -- do arquivo repetido…).
    regra VARCHAR(30) NULL,
    referencia VARCHAR(60) NULL,
    situacao VARCHAR(10) NOT NULL,
    responsavel_id BIGINT NULL,
    identificada_em DATETIME(6) NOT NULL,
    -- Nulo: identificada pelo sistema.
    identificada_por BIGINT NULL,
    resolvida_em DATETIME(6) NULL,
    -- Nulo com resolvida_em preenchido: resolvida pelo sistema (a regra deixou de valer).
    resolvida_por BIGINT NULL,
    resolucao VARCHAR(500) NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Uma pendência automática aberta por associado, regra e referência.
    aberta_chave VARCHAR(120) GENERATED ALWAYS AS (
        CASE WHEN situacao = 'ABERTA' AND regra IS NOT NULL
             THEN CONCAT(associado_id, ':', regra, ':', COALESCE(referencia, '')) END) STORED,
    CONSTRAINT pendencia_pk PRIMARY KEY (id),
    CONSTRAINT pendencia_aberta_uk UNIQUE (aberta_chave),
    CONSTRAINT pendencia_categoria_ck CHECK (categoria IN ('DOCUMENTACAO', 'CADASTRO', 'CONTATO', 'UC', 'DUPLICIDADE')),
    CONSTRAINT pendencia_origem_ck CHECK (origem IN ('MANUAL', 'AUTOMATICA')),
    CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO'))),
    CONSTRAINT pendencia_situacao_ck CHECK (situacao IN ('ABERTA', 'RESOLVIDA')),
    CONSTRAINT pendencia_resolvida_ck CHECK ((situacao = 'RESOLVIDA') = (resolvida_em IS NOT NULL)),
    CONSTRAINT pendencia_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT pendencia_responsavel_fk FOREIGN KEY (responsavel_id) REFERENCES usuario (id),
    CONSTRAINT pendencia_identificada_por_fk FOREIGN KEY (identificada_por) REFERENCES usuario (id),
    CONSTRAINT pendencia_resolvida_por_fk FOREIGN KEY (resolvida_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX pendencia_lista_ix ON pendencia (situacao, identificada_em, id);
CREATE INDEX pendencia_associado_ix ON pendencia (associado_id, situacao);

-- Tratamento da pendência (somente inclusão). Autor nulo: o sistema.
CREATE TABLE pendencia_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pendencia_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    detalhe VARCHAR(500) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT pendencia_evento_pk PRIMARY KEY (id),
    CONSTRAINT pendencia_evento_tipo_ck CHECK (
        tipo IN ('IDENTIFICADA', 'ATRIBUIDA', 'DOCUMENTO_CORRIGIDO', 'RESOLVIDA', 'RESOLVIDA_PELO_SISTEMA')),
    CONSTRAINT pendencia_evento_pendencia_fk FOREIGN KEY (pendencia_id) REFERENCES pendencia (id),
    CONSTRAINT pendencia_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX pendencia_evento_ix ON pendencia_evento (pendencia_id, ocorrido_em, id);
