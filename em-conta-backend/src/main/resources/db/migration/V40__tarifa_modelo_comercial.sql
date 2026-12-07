-- M12 (decisões provisórias de 07/12/2026).
-- Tarifa da fatura: preço unitário com tributos do item de consumo (R$/kWh), extraído do DANF3E da Energisa MS
-- ou informado na conferência. Nula nas faturas já registradas: a geração da cobrança pede a tarifa.
ALTER TABLE fatura_concessionaria
    ADD COLUMN tarifa_kwh DECIMAL(10, 6) NULL AFTER energia_compensada_kwh,
    ADD CONSTRAINT fatura_tarifa_ck CHECK (tarifa_kwh IS NULL OR tarifa_kwh >= 0);

-- Modelo comercial do associado. Sem valor padrão: os existentes ficam nulos até alguém informar, e a cobrança
-- fica bloqueada enquanto isso.
ALTER TABLE associado
    ADD COLUMN modelo_comercial VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD CONSTRAINT associado_modelo_comercial_ck CHECK (
        modelo_comercial IS NULL OR modelo_comercial IN ('ASSOCIACAO', 'LOCACAO', 'AUTOCONSUMO', 'VAREJO'));

-- Parâmetros da cobrança, sem valor: o documento não os define e o administrador preenche.
INSERT INTO parametro_sistema (chave, valor, atualizado_em, atualizado_por) VALUES
    ('COBRANCA_DESCONTO_PERCENTUAL', NULL, UTC_TIMESTAMP(6), NULL),
    ('COBRANCA_DIA_VENCIMENTO', NULL, UTC_TIMESTAMP(6), NULL);

-- Pendências abertas pela cobrança: revisão (título bloqueado na Solução 360, segunda via de fatura já paga) e
-- dados do pagador incompletos (DP-12). Categoria nova: FINANCEIRO.
ALTER TABLE pendencia DROP CHECK pendencia_categoria_ck;
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_categoria_ck CHECK (
        categoria IN ('DOCUMENTACAO', 'CADASTRO', 'CONTATO', 'UC', 'DUPLICIDADE', 'FINANCEIRO')),
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR')));
