-- M13 — Metas e comissões (respostas do responsável em 09/12/2026; decisões provisórias em
-- docs/decisoes-provisorias.md). Nada de regra de comissão vem do documento: a base (principal recebido da primeira
-- cobrança paga do associado) e o percentual (parâmetro vazio) foram decididos pelo responsável.

-- Percentual da comissão: nasce sem valor; enquanto vazio, nenhuma comissão é apurada.
INSERT INTO parametro_sistema (chave, valor, atualizado_em, atualizado_por) VALUES
    ('COMISSAO_PERCENTUAL', NULL, UTC_TIMESTAMP(6), NULL);

-- Meta de um indicador do catálogo, da equipe ou de uma pessoa, num mês (AAAA-MM). Uma por alvo, indicador e mês.
CREATE TABLE meta_comercial (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alvo VARCHAR(10) NOT NULL,
    usuario_id BIGINT NULL,
    indicador VARCHAR(40) NOT NULL,
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    valor_alvo DECIMAL(14, 2) NOT NULL,
    criada_em DATETIME(6) NOT NULL,
    criada_por BIGINT NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    atualizada_por BIGINT NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    chave VARCHAR(80) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (CONCAT(alvo, ':', COALESCE(usuario_id, 0), ':', indicador, ':', competencia)) STORED,
    CONSTRAINT meta_comercial_pk PRIMARY KEY (id),
    CONSTRAINT meta_comercial_chave_uk UNIQUE (chave),
    CONSTRAINT meta_comercial_alvo_ck CHECK (
        (alvo = 'EQUIPE' AND usuario_id IS NULL) OR (alvo = 'USUARIO' AND usuario_id IS NOT NULL)),
    CONSTRAINT meta_comercial_competencia_ck CHECK (competencia REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT meta_comercial_valor_ck CHECK (valor_alvo > 0),
    CONSTRAINT meta_comercial_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT meta_comercial_criada_por_fk FOREIGN KEY (criada_por) REFERENCES usuario (id),
    CONSTRAINT meta_comercial_atualizada_por_fk FOREIGN KEY (atualizada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX meta_comercial_competencia_ix ON meta_comercial (competencia);

-- Mês fechado: ao aprovar todas as comissões do mês, a apuração das metas e as comissões ficam congeladas. O que
-- mudar depois vira ajuste no primeiro mês aberto seguinte.
CREATE TABLE fechamento_comercial (
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    fechado_em DATETIME(6) NOT NULL,
    fechado_por BIGINT NOT NULL,
    -- Apuração das metas no fechamento (JSON), exibida no lugar do cálculo ao vivo.
    apuracao JSON NOT NULL,
    CONSTRAINT fechamento_comercial_pk PRIMARY KEY (competencia),
    CONSTRAINT fechamento_comercial_por_fk FOREIGN KEY (fechado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Comissão do vendedor sobre o principal recebido da primeira cobrança paga do associado.
--   PREVISTA   primeira cobrança emitida (valor > 0); vendedor gravado aqui e não muda mais
--   APURADA    a primeira cobrança paga (principal > 0) foi baixada; base, percentual e valor gravados
--   APROVADA   aprovada por um administrador que não é o vendedor
--   PAGA       pagamento registrado (data e referência), sem integração com folha
--   ESTORNADA  pagamento-base desfeito (automático) ou estorno manual com motivo, antes da aprovação
--   DESCARTADA a cobrança da PREVISTA foi cancelada, renegociada ou falhou: some das listas, fica no histórico
-- AJUSTE: lançamento negativo no mês aberto seguinte, ligado à comissão APROVADA ou PAGA estornada depois.
CREATE TABLE comissao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tipo VARCHAR(10) NOT NULL,
    associado_id BIGINT NOT NULL,
    vendedor_id BIGINT NOT NULL,
    cobranca_id BIGINT NOT NULL,
    comissao_origem_id BIGINT NULL,
    situacao VARCHAR(12) NOT NULL,
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NULL,
    base_valor DECIMAL(12, 2) NULL,
    percentual INT NULL,
    valor DECIMAL(12, 2) NULL,
    motivo VARCHAR(300) NULL,
    aprovada_em DATETIME(6) NULL,
    aprovada_por BIGINT NULL,
    paga_em DATE NULL,
    pagamento_referencia VARCHAR(120) NULL,
    paga_registrada_por BIGINT NULL,
    criada_em DATETIME(6) NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Uma comissão por associado (fora as descartadas) e um ajuste por comissão de origem.
    unica_chave VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin GENERATED ALWAYS AS (
        CASE
            WHEN tipo = 'NORMAL' AND situacao <> 'DESCARTADA' THEN CONCAT('N:', associado_id)
            WHEN tipo = 'AJUSTE' THEN CONCAT('A:', comissao_origem_id)
        END) STORED,
    CONSTRAINT comissao_pk PRIMARY KEY (id),
    CONSTRAINT comissao_unica_uk UNIQUE (unica_chave),
    CONSTRAINT comissao_tipo_ck CHECK (tipo IN ('NORMAL', 'AJUSTE')),
    CONSTRAINT comissao_situacao_ck CHECK (
        situacao IN ('PREVISTA', 'APURADA', 'APROVADA', 'PAGA', 'ESTORNADA', 'DESCARTADA')),
    CONSTRAINT comissao_ajuste_ck CHECK ((tipo = 'AJUSTE') = (comissao_origem_id IS NOT NULL)),
    CONSTRAINT comissao_competencia_ck CHECK (competencia IS NULL OR competencia REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT comissao_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT comissao_vendedor_fk FOREIGN KEY (vendedor_id) REFERENCES usuario (id),
    CONSTRAINT comissao_cobranca_fk FOREIGN KEY (cobranca_id) REFERENCES cobranca (id),
    CONSTRAINT comissao_origem_fk FOREIGN KEY (comissao_origem_id) REFERENCES comissao (id),
    CONSTRAINT comissao_aprovada_por_fk FOREIGN KEY (aprovada_por) REFERENCES usuario (id),
    CONSTRAINT comissao_paga_por_fk FOREIGN KEY (paga_registrada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX comissao_competencia_ix ON comissao (competencia, situacao);
CREATE INDEX comissao_vendedor_ix ON comissao (vendedor_id, competencia);

-- Trilha da comissão (somente inclusão). Autor nulo: o sistema.
CREATE TABLE comissao_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    comissao_id BIGINT NOT NULL,
    tipo VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    detalhe VARCHAR(300) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT comissao_evento_pk PRIMARY KEY (id),
    CONSTRAINT comissao_evento_comissao_fk FOREIGN KEY (comissao_id) REFERENCES comissao (id),
    CONSTRAINT comissao_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX comissao_evento_ix ON comissao_evento (comissao_id, ocorrido_em, id);

-- Pendência automática "sem vendedor": associado com a primeira cobrança emitida e sem vendedor no cadastro.
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR', 'ALTERACAO_CLIENTE',
                                                'SEM_VENDEDOR')));
