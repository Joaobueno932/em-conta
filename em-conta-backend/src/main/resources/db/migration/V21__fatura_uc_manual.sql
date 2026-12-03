-- Identificação manual da UC quando a leitura não identifica o campo "Número da UC" (layout não reconhecido
-- ou campo fora do formato). O operador informa a UC impressa; o servidor compara com a UC selecionada e
-- registra o valor, o autor e o instante. A conferência pela leitura (uc_no_documento, uc_documento) não muda.

ALTER TABLE fatura_importacao
    ADD COLUMN uc_informada VARCHAR(40) NULL AFTER uc_documento,
    ADD COLUMN uc_informada_por BIGINT NULL AFTER uc_informada,
    ADD COLUMN uc_informada_em DATETIME(6) NULL AFTER uc_informada_por,
    ADD CONSTRAINT fatura_importacao_uc_informada_ck CHECK (
        (uc_informada IS NULL AND uc_informada_por IS NULL AND uc_informada_em IS NULL)
        OR (uc_informada IS NOT NULL AND uc_informada_por IS NOT NULL AND uc_informada_em IS NOT NULL
            AND uc_no_documento = 'NAO_IDENTIFICADA')),
    ADD CONSTRAINT fatura_importacao_uc_informada_por_fk FOREIGN KEY (uc_informada_por) REFERENCES usuario (id);

ALTER TABLE fatura_evento
    DROP CHECK fatura_evento_tipo_ck,
    ADD CONSTRAINT fatura_evento_tipo_ck CHECK (
        tipo IN ('IMPORTADA', 'ARQUIVO_REENVIADO', 'UC_IDENTIFICADA_MANUALMENTE', 'CONFLITO_DETECTADO',
                 'FATURA_REGISTRADA', 'DESCARTADA'));
