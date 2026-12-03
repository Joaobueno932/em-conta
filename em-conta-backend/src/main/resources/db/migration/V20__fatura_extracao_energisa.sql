-- Extração da fatura da Energisa MS (layout DANF3E). A UC passa a ser conferida pelo campo "Número da UC"
-- da fatura; um número em outro trecho do documento não valida o vínculo. Importações anteriores mantêm a
-- conferência com que foram registradas.

ALTER TABLE fatura_importacao
    DROP CHECK fatura_importacao_uc_doc_ck,
    DROP CHECK fatura_importacao_leitura_ck,
    -- Valor do campo "Número da UC" como impresso na fatura (nulo quando não foi lido com segurança).
    ADD COLUMN uc_documento VARCHAR(40) NULL AFTER uc_no_documento,
    -- Campos não preenchidos por ambiguidade ou formato não reconhecido: objeto JSON campo → motivo.
    ADD COLUMN pendencias_extracao JSON NULL AFTER dados_extraidos,
    ADD CONSTRAINT fatura_importacao_uc_doc_ck
        CHECK (uc_no_documento IN ('ENCONTRADA', 'NAO_ENCONTRADA', 'NAO_IDENTIFICADA')),
    ADD CONSTRAINT fatura_importacao_leitura_ck CHECK (leitura IN ('LAYOUT_NAO_HOMOLOGADO', 'ENERGISA_MS_DANF3E'));
