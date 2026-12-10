-- Importação do GDASH (clientes e cobranças) e o ciclo do associado (respostas do responsável em 10/12/2026; decisões
-- provisórias em docs/decisoes-provisorias.md; passo a passo em docs/importacao-gdash.md).

-- ------------------------------------------------------------------ associado
-- Situação (ciclo): assinou o contrato = CADASTRADO (aguardando ativação); recebeu a primeira cobrança = ATIVO;
-- saída concluída = INATIVO. BENEMERITO: futuro investidor, só cadastrado: nunca recebe cobrança, não entra no rateio
-- e não gera comissão. Antes de assinar, a pessoa é oportunidade no funil, não associado.
ALTER TABLE associado
    ADD COLUMN situacao VARCHAR(12) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'CADASTRADO',
    ADD COLUMN situacao_desde DATETIME(6) NULL,
    -- Desconto do associado (%). Vazio: a cobrança usa o parâmetro COBRANCA_DESCONTO_PERCENTUAL.
    ADD COLUMN desconto_percentual DECIMAL(5, 2) NULL,
    -- Investidor do associado (instituição), mesmo sem usina.
    ADD COLUMN instituicao_id BIGINT NULL,
    -- Marcas de inadimplência (lista separada por vírgula de SCPC, PROTESTO, COBRANCA_JUDICIAL) e a data.
    ADD COLUMN negativacao VARCHAR(60) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN negativado_em DATE NULL,
    -- Pediu cancelamento e assinou o termo: o rateio notifica a Energisa e para a compensação. Sai ao virar INATIVO.
    ADD COLUMN descadastrar BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN motivo_saida VARCHAR(500) NULL,
    ADD COLUMN saida_assinada_em DATE NULL,
    ADD COLUMN representante_nome VARCHAR(200) NULL,
    ADD COLUMN representante_cpf CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN captado_em DATE NULL,
    ADD COLUMN assinado_em DATE NULL,
    ADD COLUMN ativado_em DATE NULL,
    ADD COLUMN origem_detalhe VARCHAR(120) NULL,
    -- Dados que vieram do GDASH: só referência (o e-mail é do GDASH e nunca recebe envio).
    ADD COLUMN gdash_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN importado_gdash_em DATETIME(6) NULL,
    ADD COLUMN situacao_gdash VARCHAR(40) NULL,
    ADD COLUMN email_concessionaria VARCHAR(254) NULL,
    ADD COLUMN valor_fatura_locacao DECIMAL(12, 2) NULL,
    ADD CONSTRAINT associado_gdash_uk UNIQUE (gdash_id),
    ADD CONSTRAINT associado_situacao_ck CHECK (situacao IN ('CADASTRADO', 'ATIVO', 'INATIVO', 'BENEMERITO')),
    ADD CONSTRAINT associado_desconto_ck CHECK (
        desconto_percentual IS NULL OR (desconto_percentual >= 0 AND desconto_percentual < 100)),
    ADD CONSTRAINT associado_negativacao_ck CHECK (
        negativacao IS NULL OR negativacao REGEXP '^(SCPC|PROTESTO|COBRANCA_JUDICIAL)(,(SCPC|PROTESTO|COBRANCA_JUDICIAL))*$'),
    ADD CONSTRAINT associado_representante_cpf_ck CHECK (
        representante_cpf IS NULL OR representante_cpf REGEXP '^[0-9]{11}$'),
    ADD CONSTRAINT associado_instituicao_fk FOREIGN KEY (instituicao_id) REFERENCES instituicao (id);

CREATE INDEX associado_situacao_ix ON associado (situacao);
CREATE INDEX associado_instituicao_ix ON associado (instituicao_id);

-- Associados que já existem: ATIVO quem já recebeu cobrança da Em Conta; os demais, CADASTRADO.
UPDATE associado a
SET a.situacao = 'ATIVO'
WHERE EXISTS (SELECT 1 FROM cobranca c WHERE c.associado_id = a.id AND c.valor > 0
                                         AND c.situacao NOT IN ('PROCESSANDO', 'FALHA', 'CANCELADA'));
UPDATE associado SET situacao_desde = atualizado_em;

-- ------------------------------------------------------------------ unidade consumidora
ALTER TABLE unidade_consumidora
    ADD COLUMN numero_instalacao VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN consumo_medio_kwh DECIMAL(12, 2) NULL,
    ADD COLUMN tipo_ligacao VARCHAR(20) NULL;

CREATE INDEX uc_numero_instalacao_ix ON unidade_consumidora (numero_instalacao);

-- ------------------------------------------------------------------ cobrança (M12)
-- Desconto com casas decimais (o desconto do associado pode ser 25,6%).
ALTER TABLE cobranca MODIFY desconto_percentual DECIMAL(5, 2) NOT NULL;

-- Pendências: "descadastrar" para o time de rateio (categoria nova RATEIO).
ALTER TABLE pendencia DROP CHECK pendencia_categoria_ck;
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_categoria_ck CHECK (
        categoria IN ('DOCUMENTACAO', 'CADASTRO', 'CONTATO', 'UC', 'DUPLICIDADE', 'FINANCEIRO', 'RATEIO')),
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR', 'ALTERACAO_CLIENTE',
                                                'SEM_VENDEDOR', 'DESCADASTRAR')));

-- ------------------------------------------------------------------ funil (M10)
-- Oportunidades importadas do GDASH (EM NEGOCIAÇÃO, LP NOVO, PENDENTE ASSINATURA, PERDIDO). A pendente assinatura
-- importada não tem contrato no sistema: o contrato é gerado e ligado depois.
ALTER TABLE oportunidade DROP CHECK oportunidade_origem_ck;
ALTER TABLE oportunidade
    ADD COLUMN gdash_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN importada_gdash_em DATETIME(6) NULL,
    ADD COLUMN sem_contrato_gdash BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT oportunidade_gdash_uk UNIQUE (gdash_id),
    ADD CONSTRAINT oportunidade_origem_ck CHECK (origem IN ('WHATSAPP', 'LP', 'INDICACAO', 'GDASH'));

-- ------------------------------------------------------------------ cobranças históricas do GDASH
-- Somente leitura e fora da tabela cobranca: nada da Solução 360, notificação, aviso de vencida, comissão nem a regra
-- de uma cobrança por UC e competência as alcança. Situação atualizada pela reimportação ou pela baixa manual.
CREATE TABLE cobranca_gdash (
    id BIGINT NOT NULL AUTO_INCREMENT,
    gdash_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    gdash_cliente_id VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    associado_id BIGINT NOT NULL,
    uc_id BIGINT NULL,
    competencia CHAR(7) CHARACTER SET ascii COLLATE ascii_bin NULL,
    vencimento DATE NULL,
    pagamento DATE NULL,
    situacao VARCHAR(25) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    situacao_gdash VARCHAR(40) NULL,
    codigo_barras VARCHAR(80) NULL,
    valor_total DECIMAL(12, 2) NULL,
    valor_pago DECIMAL(12, 2) NULL,
    multas_juros DECIMAL(12, 2) NULL,
    desconto DECIMAL(12, 2) NULL,
    valor_fatura_concessionaria DECIMAL(12, 2) NULL,
    outros_valores_spe DECIMAL(12, 2) NULL,
    consumo_compensado_kwh DECIMAL(12, 3) NULL,
    usina_nome VARCHAR(150) NULL,
    usina_id BIGINT NULL,
    empresa VARCHAR(150) NULL,
    transacao_id VARCHAR(60) NULL,
    url VARCHAR(500) NULL,
    criada_gdash_em DATETIME(6) NULL,
    atualizada_gdash_em DATETIME(6) NULL,
    -- Baixa manual registrada pelo financeiro (prevalece sobre a reimportação; divergência vai para o relatório).
    baixa_manual_em DATE NULL,
    baixa_manual_valor DECIMAL(12, 2) NULL,
    baixa_manual_observacao VARCHAR(300) NULL,
    baixa_manual_por BIGINT NULL,
    importada_em DATETIME(6) NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT cobranca_gdash_pk PRIMARY KEY (id),
    CONSTRAINT cobranca_gdash_uk UNIQUE (gdash_id),
    CONSTRAINT cobranca_gdash_situacao_ck CHECK (situacao IN ('PAGA', 'VENCIDA', 'AGUARDANDO_PAGAMENTO')),
    CONSTRAINT cobranca_gdash_competencia_ck CHECK (
        competencia IS NULL OR competencia REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT cobranca_gdash_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT cobranca_gdash_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id),
    CONSTRAINT cobranca_gdash_usina_fk FOREIGN KEY (usina_id) REFERENCES usina (id),
    CONSTRAINT cobranca_gdash_baixa_por_fk FOREIGN KEY (baixa_manual_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cobranca_gdash_associado_ix ON cobranca_gdash (associado_id, competencia);
CREATE INDEX cobranca_gdash_uc_ix ON cobranca_gdash (uc_id, competencia);
CREATE INDEX cobranca_gdash_situacao_ix ON cobranca_gdash (situacao, vencimento);
CREATE INDEX cobranca_gdash_pagamento_ix ON cobranca_gdash (pagamento);

-- Trilha da cobrança histórica (somente inclusão): importação, atualização e baixa manual.
CREATE TABLE cobranca_gdash_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cobranca_gdash_id BIGINT NOT NULL,
    tipo VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    detalhe VARCHAR(500) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT cobranca_gdash_evento_pk PRIMARY KEY (id),
    CONSTRAINT cobranca_gdash_evento_cobranca_fk FOREIGN KEY (cobranca_gdash_id) REFERENCES cobranca_gdash (id),
    CONSTRAINT cobranca_gdash_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cobranca_gdash_evento_ix ON cobranca_gdash_evento (cobranca_gdash_id, ocorrido_em, id);

-- Cada execução do importador (simulação ou gravação), com as contagens; sem dados pessoais.
CREATE TABLE importacao_gdash (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tipo VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    modo VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    autor_usuario_id BIGINT NOT NULL,
    iniciada_em DATETIME(6) NOT NULL,
    concluida_em DATETIME(6) NULL,
    contagens JSON NULL,
    CONSTRAINT importacao_gdash_pk PRIMARY KEY (id),
    CONSTRAINT importacao_gdash_tipo_ck CHECK (tipo IN ('GDASH', 'MODELO_COMERCIAL')),
    CONSTRAINT importacao_gdash_modo_ck CHECK (modo IN ('SIMULACAO', 'GRAVACAO')),
    CONSTRAINT importacao_gdash_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
