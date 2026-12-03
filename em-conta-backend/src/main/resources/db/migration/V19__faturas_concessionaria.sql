-- Módulo faturamento: faturas da concessionária importadas no fluxo da UC (RN-FAT-02, RN-FAT-05,
-- US-FAT-02). A fatura registrada é a base conferida para a futura cobrança Em Conta; nenhum cálculo de
-- cobrança existe aqui. Nada é apagado: importações descartadas e seus arquivos permanecem.

-- Importação de um arquivo para uma UC, da leitura até o registro (ou descarte). O arquivo original fica
-- no armazenamento privado (chave_objeto); o banco guarda só o resultado das verificações, nunca o texto.
CREATE TABLE fatura_importacao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    uc_id BIGINT NOT NULL,
    -- Titular da UC na importação (titularidade da UC é imutável).
    associado_id BIGINT NOT NULL,
    situacao VARCHAR(30) NOT NULL,
    nome_arquivo VARCHAR(120) NOT NULL,
    tamanho BIGINT NOT NULL,
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    chave_objeto VARCHAR(120) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    paginas INT NOT NULL,
    -- Número da UC selecionada encontrado (ou não) como termo isolado no texto do documento.
    uc_no_documento VARCHAR(20) NOT NULL,
    -- Resultado da extração de campos: sem layout homologado, nenhum campo é extraído.
    leitura VARCHAR(30) NOT NULL,
    -- Campos extraídos e campos enviados na última confirmação: objeto JSON campo → valor canônico.
    dados_extraidos JSON NULL,
    dados_conferidos JSON NULL,
    fatura_id BIGINT NULL,
    -- Fatura já registrada para a mesma UC e competência que impediu o registro (EM_CONFLITO).
    fatura_conflito_id BIGINT NULL,
    -- Lista JSON de {campo, existente, importado} do último conflito.
    divergencias JSON NULL,
    motivo_descarte VARCHAR(500) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    encerrado_em DATETIME(6) NULL,
    encerrado_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Um mesmo arquivo fica em aberto no máximo uma vez por UC: o reenvio devolve a mesma importação.
    aberta_chave VARCHAR(90) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS (
        CASE WHEN situacao IN ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO') THEN CONCAT(uc_id, ':', sha256) END) STORED,
    CONSTRAINT fatura_importacao_pk PRIMARY KEY (id),
    CONSTRAINT fatura_importacao_chave_uk UNIQUE (chave_objeto),
    CONSTRAINT fatura_importacao_aberta_uk UNIQUE (aberta_chave),
    CONSTRAINT fatura_importacao_situacao_ck CHECK (
        situacao IN ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO', 'CONFIRMADA', 'DESCARTADA')),
    CONSTRAINT fatura_importacao_uc_doc_ck CHECK (uc_no_documento IN ('ENCONTRADA', 'NAO_ENCONTRADA')),
    CONSTRAINT fatura_importacao_leitura_ck CHECK (leitura IN ('LAYOUT_NAO_HOMOLOGADO')),
    CONSTRAINT fatura_importacao_encerramento_ck CHECK (
        (situacao IN ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO') AND encerrado_em IS NULL AND encerrado_por IS NULL)
        OR (situacao IN ('CONFIRMADA', 'DESCARTADA') AND encerrado_em IS NOT NULL AND encerrado_por IS NOT NULL)),
    CONSTRAINT fatura_importacao_confirmada_ck CHECK ((situacao = 'CONFIRMADA') = (fatura_id IS NOT NULL)),
    CONSTRAINT fatura_importacao_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id),
    CONSTRAINT fatura_importacao_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT fatura_importacao_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT fatura_importacao_encerrado_por_fk FOREIGN KEY (encerrado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX fatura_importacao_uc_ix ON fatura_importacao (uc_id, criado_em);
CREATE INDEX fatura_importacao_sha_ix ON fatura_importacao (sha256);

-- Fatura da concessionária registrada para a UC e a competência, a partir de uma importação conferida.
-- Uma por UC e competência: outra fatura do mesmo par fica em conflito para revisão e não sobrescreve
-- esta (a política de segunda via ainda não foi definida). Dado não identificado fica nulo, nunca zero.
CREATE TABLE fatura_concessionaria (
    id BIGINT NOT NULL AUTO_INCREMENT,
    uc_id BIGINT NOT NULL,
    associado_id BIGINT NOT NULL,
    concessionaria VARCHAR(30) NOT NULL,
    -- Competência (mês de referência) no formato AAAA-MM.
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    valor_conta DECIMAL(12, 2) NOT NULL,
    vencimento DATE NULL,
    leitura_inicio DATE NULL,
    leitura_fim DATE NULL,
    consumo_kwh DECIMAL(12, 3) NULL,
    energia_compensada_kwh DECIMAL(12, 3) NULL,
    -- Origem de cada campo: objeto JSON campo → EXTRAIDO, CORRIGIDO, INFORMADO ou NAO_IDENTIFICADO.
    origem_dados JSON NOT NULL,
    importacao_id BIGINT NOT NULL,
    -- SHA-256 do arquivo original: o mesmo documento não origina duas faturas.
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    registrada_em DATETIME(6) NOT NULL,
    registrada_por BIGINT NOT NULL,
    CONSTRAINT fatura_concessionaria_pk PRIMARY KEY (id),
    CONSTRAINT fatura_uc_competencia_uk UNIQUE (uc_id, competencia),
    CONSTRAINT fatura_importacao_uk UNIQUE (importacao_id),
    CONSTRAINT fatura_sha256_uk UNIQUE (sha256),
    CONSTRAINT fatura_competencia_ck CHECK (competencia REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT fatura_concessionaria_ck CHECK (concessionaria IN ('ENERGISA_MS')),
    CONSTRAINT fatura_valor_ck CHECK (valor_conta >= 0),
    CONSTRAINT fatura_leitura_ck CHECK (leitura_inicio IS NULL OR leitura_fim IS NULL OR leitura_fim >= leitura_inicio),
    CONSTRAINT fatura_consumo_ck CHECK (consumo_kwh IS NULL OR consumo_kwh >= 0),
    CONSTRAINT fatura_compensada_ck CHECK (energia_compensada_kwh IS NULL OR energia_compensada_kwh >= 0),
    CONSTRAINT fatura_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id),
    CONSTRAINT fatura_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT fatura_importacao_fk FOREIGN KEY (importacao_id) REFERENCES fatura_importacao (id),
    CONSTRAINT fatura_registrada_por_fk FOREIGN KEY (registrada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE fatura_importacao
    ADD CONSTRAINT fatura_importacao_fatura_fk FOREIGN KEY (fatura_id) REFERENCES fatura_concessionaria (id),
    ADD CONSTRAINT fatura_importacao_conflito_fk FOREIGN KEY (fatura_conflito_id)
        REFERENCES fatura_concessionaria (id);

-- Rastreabilidade da importação (somente inclusão): leitura, reenvio do mesmo arquivo, conflito,
-- registro e descarte, com autor e instante UTC. Não guarda conteúdo do documento.
CREATE TABLE fatura_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    importacao_id BIGINT NOT NULL,
    tipo VARCHAR(40) NOT NULL,
    autor_usuario_id BIGINT NOT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT fatura_evento_pk PRIMARY KEY (id),
    CONSTRAINT fatura_evento_tipo_ck CHECK (
        tipo IN ('IMPORTADA', 'ARQUIVO_REENVIADO', 'CONFLITO_DETECTADO', 'FATURA_REGISTRADA', 'DESCARTADA')),
    CONSTRAINT fatura_evento_importacao_fk FOREIGN KEY (importacao_id) REFERENCES fatura_importacao (id),
    CONSTRAINT fatura_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX fatura_evento_importacao_ix ON fatura_evento (importacao_id, ocorrido_em, id);
