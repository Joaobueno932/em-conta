-- M9 — Contratos (decisões provisórias de 06/12/2026, ver docs/decisoes-provisorias.md): documento gerado do
-- modelo disponível (M8) com os dados do associado, assinatura eletrônica por um adaptador (falso nesta etapa),
-- ordem sequencial (associado, depois a Em Conta), lembretes pelo parâmetro LEMBRETE_ASSINATURA_HORAS e
-- cancelamento com motivo. Nada é apagado.

CREATE TABLE contrato (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    tipo VARCHAR(12) NOT NULL,
    modelo_id BIGINT NOT NULL,
    modelo_nome VARCHAR(120) NOT NULL,
    modelo_versao INT NOT NULL,
    -- RASCUNHO: gerado e não enviado (o sistema de assinatura falhou); os demais acompanham as assinaturas.
    situacao VARCHAR(12) NOT NULL,
    documento_chave VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    documento_tamanho BIGINT NOT NULL,
    envelope VARCHAR(80) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    enviado_em DATETIME(6) NULL,
    concluido_em DATETIME(6) NULL,
    cancelado_em DATETIME(6) NULL,
    cancelado_por BIGINT NULL,
    motivo_cancelamento VARCHAR(60) NULL,
    observacao_cancelamento VARCHAR(500) NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT contrato_pk PRIMARY KEY (id),
    CONSTRAINT contrato_tipo_ck CHECK (tipo IN ('ADESAO', 'ADITIVO', 'CANCELAMENTO')),
    CONSTRAINT contrato_situacao_ck CHECK (
        situacao IN ('RASCUNHO', 'AGUARDANDO', 'PARCIAL', 'ASSINADO', 'RECUSADO', 'CANCELADO')),
    CONSTRAINT contrato_cancelado_ck CHECK ((situacao = 'CANCELADO') = (cancelado_em IS NOT NULL)),
    CONSTRAINT contrato_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT contrato_modelo_fk FOREIGN KEY (modelo_id) REFERENCES modelo_documento (id),
    CONSTRAINT contrato_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT contrato_cancelado_por_fk FOREIGN KEY (cancelado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX contrato_lista_ix ON contrato (situacao, criado_em, id);
CREATE INDEX contrato_associado_ix ON contrato (associado_id, situacao);

CREATE TABLE contrato_uc (
    contrato_id BIGINT NOT NULL,
    uc_id BIGINT NOT NULL,
    CONSTRAINT contrato_uc_pk PRIMARY KEY (contrato_id, uc_id),
    CONSTRAINT contrato_uc_contrato_fk FOREIGN KEY (contrato_id) REFERENCES contrato (id),
    CONSTRAINT contrato_uc_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Signatários em ordem: 1 = associado, 2 = Em Conta. Só o da vez recebe o pedido de assinatura.
CREATE TABLE contrato_signatario (
    id BIGINT NOT NULL AUTO_INCREMENT,
    contrato_id BIGINT NOT NULL,
    ordem INT NOT NULL,
    papel VARCHAR(12) NOT NULL,
    nome VARCHAR(200) NOT NULL,
    email VARCHAR(254) NOT NULL,
    situacao VARCHAR(10) NOT NULL,
    enviado_em DATETIME(6) NULL,
    assinado_em DATETIME(6) NULL,
    recusado_em DATETIME(6) NULL,
    motivo_recusa VARCHAR(300) NULL,
    lembretes INT NOT NULL DEFAULT 0,
    ultimo_lembrete_em DATETIME(6) NULL,
    CONSTRAINT contrato_signatario_pk PRIMARY KEY (id),
    CONSTRAINT contrato_signatario_ordem_uk UNIQUE (contrato_id, ordem),
    CONSTRAINT contrato_signatario_papel_ck CHECK (papel IN ('ASSOCIADO', 'EM_CONTA')),
    CONSTRAINT contrato_signatario_situacao_ck CHECK (situacao IN ('PENDENTE', 'ENVIADO', 'ASSINADO', 'RECUSADO')),
    CONSTRAINT contrato_signatario_contrato_fk FOREIGN KEY (contrato_id) REFERENCES contrato (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX contrato_signatario_lembrete_ix ON contrato_signatario (situacao, enviado_em);

-- Trilha do contrato (somente inclusão). Autor nulo: o sistema ou o sistema de assinatura.
CREATE TABLE contrato_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    contrato_id BIGINT NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    detalhe VARCHAR(300) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT contrato_evento_pk PRIMARY KEY (id),
    CONSTRAINT contrato_evento_tipo_ck CHECK (tipo IN (
        'GERADO', 'ENVIADO', 'FALHA_ENVIO', 'LEMBRETE', 'ASSINADO', 'RECUSADO', 'CONCLUIDO', 'CANCELADO')),
    CONSTRAINT contrato_evento_contrato_fk FOREIGN KEY (contrato_id) REFERENCES contrato (id),
    CONSTRAINT contrato_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX contrato_evento_ix ON contrato_evento (contrato_id, ocorrido_em, id);
