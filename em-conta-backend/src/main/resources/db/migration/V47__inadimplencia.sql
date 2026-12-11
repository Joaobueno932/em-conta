-- Acompanhamento de inadimplência (quadro do Financeiro), etapa 2: o caso e a régua. Plano aprovado em 11/12/2026,
-- decisões provisórias em docs/decisoes-provisorias.md e regras em docs/inadimplencia.md.
--
-- Um caso por associado enquanto houver cobrança vencida (Em Conta e histórica do GDASH). As cobranças não são
-- copiadas: o total, a quantidade e o dia D (vencimento mais antigo em aberto) são lidos das tabelas de cobrança.

-- ------------------------------------------------------------------ associado: motivo do "Descadastrar"
-- CANCELAMENTO: o associado pediu e assinou o termo. INADIMPLENCIA: exclusão da usina pela régua de cobrança.
ALTER TABLE associado
    ADD COLUMN descadastrar_motivo VARCHAR(15) CHARACTER SET ascii COLLATE ascii_bin NULL;
UPDATE associado SET descadastrar_motivo = 'CANCELAMENTO' WHERE descadastrar;
ALTER TABLE associado
    ADD CONSTRAINT associado_descadastrar_motivo_ck CHECK (
        (descadastrar AND descadastrar_motivo IN ('CANCELAMENTO', 'INADIMPLENCIA'))
        OR (NOT descadastrar AND descadastrar_motivo IS NULL));

-- Pendência "retirar protesto/negativação" (obrigação legal depois do pagamento, ou ao prescrever).
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR', 'ALTERACAO_CLIENTE',
                                                'SEM_VENDEDOR', 'DESCADASTRAR', 'RETIRAR_PROTESTO_NEGATIVACAO')));

-- ------------------------------------------------------------------ caso
CREATE TABLE inad_caso (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    -- EM_COBRANCA, AVISO_PROTESTO, PROTESTADO, AVISO_NEGATIVACAO, NEGATIVADO, AVISO_JUDICIAL, COBRANCA_JUDICIAL,
    -- EM_ACORDO, PRESCRITO.
    coluna VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    situacao VARCHAR(12) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    responsavel_id BIGINT NULL,
    -- Vencimento mais antigo em aberto, atualizado a cada sincronização (o D da régua).
    vencimento_referencia DATE NOT NULL,
    coluna_desde DATETIME(6) NOT NULL,
    aberto_em DATETIME(6) NOT NULL,
    encerrado_em DATETIME(6) NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Um caso aberto por associado.
    aberto_associado BIGINT GENERATED ALWAYS AS (CASE WHEN situacao = 'ABERTO' THEN associado_id END) STORED,
    CONSTRAINT inad_caso_pk PRIMARY KEY (id),
    CONSTRAINT inad_caso_aberto_uk UNIQUE (aberto_associado),
    CONSTRAINT inad_caso_coluna_ck CHECK (coluna IN ('EM_COBRANCA', 'AVISO_PROTESTO', 'PROTESTADO', 'AVISO_NEGATIVACAO',
                                                    'NEGATIVADO', 'AVISO_JUDICIAL', 'COBRANCA_JUDICIAL', 'EM_ACORDO',
                                                    'PRESCRITO')),
    CONSTRAINT inad_caso_situacao_ck CHECK (situacao IN ('ABERTO', 'REGULARIZADO')),
    CONSTRAINT inad_caso_encerrado_ck CHECK ((situacao = 'ABERTO') = (encerrado_em IS NULL)),
    CONSTRAINT inad_caso_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT inad_caso_responsavel_fk FOREIGN KEY (responsavel_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX inad_caso_quadro_ix ON inad_caso (situacao, coluna);
CREATE INDEX inad_caso_associado_ix ON inad_caso (associado_id, situacao);

-- Histórico do caso (somente inclusão). Autor nulo: o sistema (entrada e saída automáticas).
--   ENTRADA, REGULARIZADO: automáticos. MOVIMENTO: de/para, com justificativa no retrocesso.
--   CONTATO: canal, tipo, resultado (promessa com data), observação. ACAO: tipo, data, protocolo, custo, observação.
--   RESPONSAVEL: atribuição. PARCELA_PAGA: registro "pagou" de uma parcela do acordo.
CREATE TABLE inad_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    caso_id BIGINT NOT NULL,
    tipo VARCHAR(15) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    coluna_de VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    coluna_para VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    -- Movimento para trás (exige justificativa): vai para o relatório de revisão do administrador.
    retrocesso BOOLEAN NOT NULL DEFAULT FALSE,
    canal VARCHAR(15) CHARACTER SET ascii COLLATE ascii_bin NULL,
    tipo_contato VARCHAR(25) CHARACTER SET ascii COLLATE ascii_bin NULL,
    resultado VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    acao VARCHAR(25) CHARACTER SET ascii COLLATE ascii_bin NULL,
    data_referencia DATE NULL,
    protocolo VARCHAR(60) NULL,
    valor DECIMAL(12, 2) NULL,
    detalhe VARCHAR(500) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT inad_evento_pk PRIMARY KEY (id),
    CONSTRAINT inad_evento_tipo_ck CHECK (tipo IN ('ENTRADA', 'REGULARIZADO', 'MOVIMENTO', 'CONTATO', 'ACAO',
                                                  'RESPONSAVEL', 'PARCELA_PAGA')),
    CONSTRAINT inad_evento_canal_ck CHECK (canal IS NULL OR canal IN ('EMAIL', 'WHATSAPP', 'TELEFONE', 'CARTA_AR',
                                                                     'PRESENCIAL')),
    CONSTRAINT inad_evento_tipo_contato_ck CHECK (tipo_contato IS NULL OR tipo_contato IN (
        'COBRANCA_DIARIA', 'AVISO_PROTESTO', 'AVISO_NEGATIVACAO', 'AVISO_RESCISAO', 'AVISO_JUDICIALIZACAO')),
    CONSTRAINT inad_evento_resultado_ck CHECK (resultado IS NULL OR resultado IN (
        'SEM_RESPOSTA', 'PROMESSA_PAGAMENTO', 'RECUSOU', 'CONTATO_INVALIDO', 'PAGOU', 'OUTRO')),
    CONSTRAINT inad_evento_acao_ck CHECK (acao IS NULL OR acao IN (
        'PROTESTO', 'RETIRADA_PROTESTO', 'NEGATIVACAO_SCPC', 'RETIRADA_NEGATIVACAO', 'EXCLUSAO_USINA',
        'RESCISAO_CONTRATO', 'AJUIZAMENTO', 'ACORDO', 'PRESCRICAO', 'OUTRO')),
    CONSTRAINT inad_evento_caso_fk FOREIGN KEY (caso_id) REFERENCES inad_caso (id),
    CONSTRAINT inad_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX inad_evento_caso_ix ON inad_evento (caso_id, ocorrido_em, id);
CREATE INDEX inad_evento_revisao_ix ON inad_evento (ocorrido_em, tipo);

-- Parcelas do acordo ("Em acordo"): data e valor de cada uma. O parcelamento como cobrança nova é etapa futura.
CREATE TABLE inad_parcela (
    id BIGINT NOT NULL AUTO_INCREMENT,
    caso_id BIGINT NOT NULL,
    -- Evento ACAO/ACORDO que registrou o acordo.
    acordo_evento_id BIGINT NOT NULL,
    numero INT NOT NULL,
    vencimento DATE NOT NULL,
    valor DECIMAL(12, 2) NOT NULL,
    paga_em DATE NULL,
    paga_registrada_por BIGINT NULL,
    CONSTRAINT inad_parcela_pk PRIMARY KEY (id),
    CONSTRAINT inad_parcela_uk UNIQUE (acordo_evento_id, numero),
    CONSTRAINT inad_parcela_valor_ck CHECK (valor > 0),
    CONSTRAINT inad_parcela_caso_fk FOREIGN KEY (caso_id) REFERENCES inad_caso (id),
    CONSTRAINT inad_parcela_acordo_fk FOREIGN KEY (acordo_evento_id) REFERENCES inad_evento (id),
    CONSTRAINT inad_parcela_paga_por_fk FOREIGN KEY (paga_registrada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX inad_parcela_caso_ix ON inad_parcela (caso_id, vencimento);

-- Lembretes: promessa de pagamento (data prometida) e parcela do acordo. Concluído quando cumprido ou substituído.
CREATE TABLE inad_lembrete (
    id BIGINT NOT NULL AUTO_INCREMENT,
    caso_id BIGINT NOT NULL,
    tipo VARCHAR(12) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    data DATE NOT NULL,
    valor DECIMAL(12, 2) NULL,
    parcela_id BIGINT NULL,
    evento_id BIGINT NOT NULL,
    concluido_em DATETIME(6) NULL,
    CONSTRAINT inad_lembrete_pk PRIMARY KEY (id),
    CONSTRAINT inad_lembrete_tipo_ck CHECK (tipo IN ('PROMESSA', 'PARCELA')),
    CONSTRAINT inad_lembrete_caso_fk FOREIGN KEY (caso_id) REFERENCES inad_caso (id),
    CONSTRAINT inad_lembrete_parcela_fk FOREIGN KEY (parcela_id) REFERENCES inad_parcela (id),
    CONSTRAINT inad_lembrete_evento_fk FOREIGN KEY (evento_id) REFERENCES inad_evento (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX inad_lembrete_caso_ix ON inad_lembrete (caso_id, concluido_em, data);
