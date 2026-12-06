-- Modelos de documento (RN-CON-07/08): contratos, termos e aditivos gerados pelo Em Conta. Cada modelo tem
-- versões: no máximo uma disponível (a usada ao gerar documentos) e um rascunho em edição; as anteriores ficam
-- preservadas. Nenhum texto oficial é criado aqui: os modelos são cadastrados pela Em Conta.

CREATE TABLE modelo_documento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(150) NOT NULL,
    -- Nome sem acentos e em minúsculas: dois modelos não têm o mesmo nome.
    chave_nome VARCHAR(150) NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT modelo_documento_pk PRIMARY KEY (id),
    CONSTRAINT modelo_documento_chave_nome_uk UNIQUE (chave_nome),
    CONSTRAINT modelo_documento_tipo_ck CHECK (tipo IN ('ADESAO', 'ADITIVO', 'CANCELAMENTO')),
    CONSTRAINT modelo_documento_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT modelo_documento_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE modelo_documento_versao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    modelo_id BIGINT NOT NULL,
    numero INT NOT NULL,
    situacao VARCHAR(20) NOT NULL,
    -- Blocos do documento (título, parágrafo com campos {{chave}} e a tabela repetível de UCs), em JSON.
    conteudo JSON NOT NULL,
    nota VARCHAR(300) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NOT NULL,
    disponibilizado_em DATETIME(6) NULL,
    disponibilizado_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Uma disponível e um rascunho por modelo, no máximo.
    modelo_disponivel BIGINT GENERATED ALWAYS AS (CASE WHEN situacao = 'DISPONIVEL' THEN modelo_id END) STORED,
    modelo_rascunho BIGINT GENERATED ALWAYS AS (CASE WHEN situacao = 'RASCUNHO' THEN modelo_id END) STORED,
    CONSTRAINT modelo_documento_versao_pk PRIMARY KEY (id),
    CONSTRAINT modelo_documento_versao_numero_uk UNIQUE (modelo_id, numero),
    CONSTRAINT modelo_documento_versao_disponivel_uk UNIQUE (modelo_disponivel),
    CONSTRAINT modelo_documento_versao_rascunho_uk UNIQUE (modelo_rascunho),
    CONSTRAINT modelo_documento_versao_situacao_ck CHECK (situacao IN ('RASCUNHO', 'DISPONIVEL', 'ANTERIOR')),
    CONSTRAINT modelo_documento_versao_modelo_fk FOREIGN KEY (modelo_id) REFERENCES modelo_documento (id),
    CONSTRAINT modelo_documento_versao_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT modelo_documento_versao_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id),
    CONSTRAINT modelo_documento_versao_disponibilizado_por_fk FOREIGN KEY (disponibilizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
