-- M11 — Faturas completas (decisões provisórias de 06/12/2026, ver docs/decisoes-provisorias.md):
-- versões (segunda via) por UC e competência, inserção manual, conferência separada do processamento,
-- reprocessamento e importação em lote com estado por arquivo.

-- Fatura: várias versões por UC e competência, uma vigente. Manual não tem importação nem arquivo.
ALTER TABLE fatura_concessionaria
    DROP INDEX fatura_uc_competencia_uk,
    MODIFY importacao_id BIGINT NULL,
    MODIFY sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN origem VARCHAR(10) NOT NULL DEFAULT 'ARQUIVO' AFTER associado_id,
    ADD COLUMN versao_documento INT NOT NULL DEFAULT 1 AFTER competencia,
    ADD COLUMN vigente BOOLEAN NOT NULL DEFAULT TRUE AFTER versao_documento,
    ADD COLUMN substituida_por BIGINT NULL AFTER vigente,
    -- Conferência separada do processamento: PENDENTE até alguém com faturas-concessionaria:conferir confirmar.
    ADD COLUMN conferencia VARCHAR(12) NOT NULL DEFAULT 'CONFERIDA',
    ADD COLUMN conferida_em DATETIME(6) NULL,
    ADD COLUMN conferida_por BIGINT NULL,
    ADD COLUMN versao BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN vigente_chave VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (CASE WHEN vigente THEN CONCAT(uc_id, ':', competencia) END) STORED,
    ADD CONSTRAINT fatura_vigente_uk UNIQUE (vigente_chave),
    ADD CONSTRAINT fatura_versao_uk UNIQUE (uc_id, competencia, versao_documento),
    ADD CONSTRAINT fatura_origem_ck CHECK (origem IN ('ARQUIVO', 'MANUAL')),
    ADD CONSTRAINT fatura_origem_arquivo_ck CHECK ((origem = 'ARQUIVO') = (importacao_id IS NOT NULL)),
    ADD CONSTRAINT fatura_conferencia_ck CHECK (conferencia IN ('PENDENTE', 'CONFERIDA')),
    ADD CONSTRAINT fatura_conferida_ck CHECK (
        (conferencia = 'PENDENTE' AND conferida_em IS NULL AND conferida_por IS NULL)
        OR (conferencia = 'CONFERIDA')),
    ADD CONSTRAINT fatura_substituida_fk FOREIGN KEY (substituida_por) REFERENCES fatura_concessionaria (id),
    ADD CONSTRAINT fatura_conferida_por_fk FOREIGN KEY (conferida_por) REFERENCES usuario (id);

-- As faturas já registradas foram conferidas na importação (quem registrou, quando registrou).
UPDATE fatura_concessionaria SET conferida_em = registrada_em, conferida_por = registrada_por;

CREATE INDEX fatura_lista_ix ON fatura_concessionaria (vigente, competencia, id);

-- Trilha da fatura registrada (somente inclusão): registro, inserção manual, segunda via, conferência.
CREATE TABLE fatura_registro_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    fatura_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    autor_usuario_id BIGINT NOT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT fatura_registro_evento_pk PRIMARY KEY (id),
    CONSTRAINT fatura_registro_evento_tipo_ck CHECK (
        tipo IN ('REGISTRADA', 'INSERIDA_MANUALMENTE', 'SEGUNDA_VIA_REGISTRADA', 'SUBSTITUIDA', 'CONFERIDA')),
    CONSTRAINT fatura_registro_evento_fatura_fk FOREIGN KEY (fatura_id) REFERENCES fatura_concessionaria (id),
    CONSTRAINT fatura_registro_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX fatura_registro_evento_ix ON fatura_registro_evento (fatura_id, ocorrido_em, id);

INSERT INTO fatura_registro_evento (fatura_id, tipo, autor_usuario_id, ocorrido_em)
SELECT id, 'REGISTRADA', registrada_por, registrada_em FROM fatura_concessionaria;

-- Importação em lote: um envio com vários PDFs; cada arquivo tem o seu estado. O arquivo de UC não localizada
-- fica guardado (chave_objeto) até ser ligado a uma UC.
CREATE TABLE fatura_lote (
    id BIGINT NOT NULL AUTO_INCREMENT,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    CONSTRAINT fatura_lote_pk PRIMARY KEY (id),
    CONSTRAINT fatura_lote_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE fatura_lote_arquivo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    lote_id BIGINT NOT NULL,
    ordem INT NOT NULL,
    nome_arquivo VARCHAR(120) NOT NULL,
    situacao VARCHAR(30) NOT NULL,
    mensagem VARCHAR(300) NULL,
    tamanho BIGINT NULL,
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    chave_objeto VARCHAR(120) CHARACTER SET ascii COLLATE ascii_bin NULL,
    -- Número lido no campo "Número da UC" (nulo quando não foi lido).
    uc_documento VARCHAR(40) NULL,
    importacao_id BIGINT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fatura_lote_arquivo_pk PRIMARY KEY (id),
    CONSTRAINT fatura_lote_arquivo_ordem_uk UNIQUE (lote_id, ordem),
    CONSTRAINT fatura_lote_arquivo_situacao_ck CHECK (
        situacao IN ('IMPORTADO', 'REPETIDO', 'JA_REGISTRADO', 'UC_NAO_LOCALIZADA', 'FALHA')),
    CONSTRAINT fatura_lote_arquivo_importado_ck CHECK (
        (situacao IN ('IMPORTADO', 'REPETIDO')) = (importacao_id IS NOT NULL)),
    CONSTRAINT fatura_lote_arquivo_lote_fk FOREIGN KEY (lote_id) REFERENCES fatura_lote (id),
    CONSTRAINT fatura_lote_arquivo_importacao_fk FOREIGN KEY (importacao_id) REFERENCES fatura_importacao (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX fatura_lote_arquivo_situacao_ix ON fatura_lote_arquivo (situacao, id);

ALTER TABLE fatura_importacao
    ADD COLUMN lote_id BIGINT NULL AFTER uc_id,
    ADD CONSTRAINT fatura_importacao_lote_fk FOREIGN KEY (lote_id) REFERENCES fatura_lote (id);

ALTER TABLE fatura_evento
    DROP CHECK fatura_evento_tipo_ck,
    ADD CONSTRAINT fatura_evento_tipo_ck CHECK (
        tipo IN ('IMPORTADA', 'ARQUIVO_REENVIADO', 'UC_IDENTIFICADA_MANUALMENTE', 'CONFLITO_DETECTADO',
                 'FATURA_REGISTRADA', 'DESCARTADA', 'REPROCESSADA', 'SEGUNDA_VIA_REGISTRADA'));
