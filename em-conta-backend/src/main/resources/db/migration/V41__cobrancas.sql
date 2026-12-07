-- M12 · Cobranças Em Conta emitidas na Solução 360 (Devex), decisões provisórias de 07/12/2026.

-- Pessoa da Solução 360 de cada associado (o pagador), localizada ou criada na primeira emissão.
CREATE TABLE pessoa_s360 (
    associado_id BIGINT NOT NULL,
    pessoa_id VARCHAR(64) NOT NULL,
    vinculada_em DATETIME(6) NOT NULL,
    CONSTRAINT pessoa_s360_pk PRIMARY KEY (associado_id),
    CONSTRAINT pessoa_s360_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Cobrança: nasce de uma fatura conferida (UC e competência) e só é visível ao associado depois do registro do
-- boleto. Uma ativa por associado, UC e competência (a cancelada libera a chave).
CREATE TABLE cobranca (
    id BIGINT NOT NULL AUTO_INCREMENT,
    codigo VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    associado_id BIGINT NOT NULL,
    uc_id BIGINT NOT NULL,
    fatura_id BIGINT NOT NULL,
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    situacao VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    modelo_comercial VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    energia_kwh DECIMAL(12, 3) NOT NULL,
    tarifa_kwh DECIMAL(10, 6) NOT NULL,
    tarifa_origem VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    desconto_percentual INT NOT NULL,
    valor DECIMAL(12, 2) NOT NULL,
    vencimento DATE NOT NULL,
    pessoa_id_externo VARCHAR(64) NULL,
    titulo_id_externo VARCHAR(64) NULL,
    boleto_id_externo VARCHAR(64) NULL,
    boleto_solicitado_em DATETIME(6) NULL,
    linha_digitavel VARCHAR(80) NULL,
    codigo_barras VARCHAR(60) NULL,
    pix_copia_cola VARCHAR(600) NULL,
    nosso_numero VARCHAR(40) NULL,
    situacao_titulo_s360 INT NULL,
    situacao_boleto_s360 INT NULL,
    status_cnab_s360 INT NULL,
    valor_pago DECIMAL(12, 2) NULL,
    valor_juros_pago DECIMAL(12, 2) NULL,
    valor_multa_pago DECIMAL(12, 2) NULL,
    valor_desconto_pago DECIMAL(12, 2) NULL,
    valor_acrescimo_pago DECIMAL(12, 2) NULL,
    data_baixa DATE NULL,
    data_compensacao DATE NULL,
    -- A criação do título ficou sem resposta: antes de tentar de novo, procurar o título pelo código no histórico.
    emissao_incerta BOOLEAN NOT NULL DEFAULT FALSE,
    bloqueada_s360 BOOLEAN NOT NULL DEFAULT FALSE,
    fatura_substituida BOOLEAN NOT NULL DEFAULT FALSE,
    falha_motivo VARCHAR(500) NULL,
    observacao VARCHAR(300) NULL,
    disponibilizada_em DATETIME(6) NULL,
    disponibilizada_por BIGINT NULL,
    vencida_avisada BOOLEAN NOT NULL DEFAULT FALSE,
    consultada_em DATETIME(6) NULL,
    criada_em DATETIME(6) NOT NULL,
    criada_por BIGINT NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    chave_ativa VARCHAR(60) GENERATED ALWAYS AS (
        CASE WHEN situacao <> 'CANCELADA' THEN CONCAT(associado_id, ':', uc_id, ':', competencia) END) STORED,
    CONSTRAINT cobranca_pk PRIMARY KEY (id),
    CONSTRAINT cobranca_codigo_uk UNIQUE (codigo),
    CONSTRAINT cobranca_ativa_uk UNIQUE (chave_ativa),
    CONSTRAINT cobranca_situacao_ck CHECK (situacao IN ('PROCESSANDO', 'AGUARDANDO', 'VENCIDA', 'PARCIAL', 'PAGA',
                                                        'RENEGOCIADA', 'FALHA', 'CANCELADA')),
    CONSTRAINT cobranca_tarifa_origem_ck CHECK (tarifa_origem IN ('FATURA', 'INFORMADA')),
    CONSTRAINT cobranca_valor_ck CHECK (valor > 0),
    CONSTRAINT cobranca_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT cobranca_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id),
    CONSTRAINT cobranca_fatura_fk FOREIGN KEY (fatura_id) REFERENCES fatura_concessionaria (id),
    CONSTRAINT cobranca_criada_por_fk FOREIGN KEY (criada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cobranca_situacao_ix ON cobranca (situacao, vencimento);
CREATE INDEX cobranca_associado_ix ON cobranca (associado_id, competencia);
CREATE INDEX cobranca_fatura_ix ON cobranca (fatura_id);

-- Histórico da cobrança (somente inclusão). Autor nulo: o sistema (consulta periódica ou webhook).
CREATE TABLE cobranca_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cobranca_id BIGINT NOT NULL,
    tipo VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    detalhe VARCHAR(500) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT cobranca_evento_pk PRIMARY KEY (id),
    CONSTRAINT cobranca_evento_cobranca_fk FOREIGN KEY (cobranca_id) REFERENCES cobranca (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cobranca_evento_ix ON cobranca_evento (cobranca_id, ocorrido_em, id);

-- Eventos recebidos no webhook da Devex: corpo bruto guardado antes de responder, idempotente pelo SHA-256.
CREATE TABLE webhook_devex (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    corpo MEDIUMBLOB NOT NULL,
    situacao VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    tentativas INT NOT NULL DEFAULT 0,
    erro VARCHAR(500) NULL,
    recebido_em DATETIME(6) NOT NULL,
    processado_em DATETIME(6) NULL,
    CONSTRAINT webhook_devex_pk PRIMARY KEY (id),
    CONSTRAINT webhook_devex_sha_uk UNIQUE (sha256),
    CONSTRAINT webhook_devex_situacao_ck CHECK (situacao IN ('RECEBIDO', 'PROCESSADO', 'IGNORADO', 'FALHA'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX webhook_devex_situacao_ix ON webhook_devex (situacao, recebido_em);

-- Links de pagamento Pix (renegociação ou avulso). Cartão fica fora do escopo atual.
CREATE TABLE link_pagamento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    codigo VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    associado_id BIGINT NOT NULL,
    finalidade VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    valor DECIMAL(12, 2) NOT NULL,
    descricao VARCHAR(300) NOT NULL,
    valido_ate DATE NOT NULL,
    guid VARCHAR(64) NULL,
    pix_copia_cola VARCHAR(600) NULL,
    pix_tx_id VARCHAR(64) NULL,
    situacao VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    pago BOOLEAN NOT NULL DEFAULT FALSE,
    falha_motivo VARCHAR(500) NULL,
    cobrancas_origem VARCHAR(500) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    consultado_em DATETIME(6) NULL,
    CONSTRAINT link_pagamento_pk PRIMARY KEY (id),
    CONSTRAINT link_pagamento_codigo_uk UNIQUE (codigo),
    CONSTRAINT link_pagamento_finalidade_ck CHECK (finalidade IN ('RENEGOCIACAO', 'AVULSA')),
    CONSTRAINT link_pagamento_situacao_ck CHECK (situacao IN ('ATIVO', 'EXPIRADO', 'FALHA')),
    CONSTRAINT link_pagamento_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT link_pagamento_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
