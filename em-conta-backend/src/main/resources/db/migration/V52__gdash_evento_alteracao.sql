-- Reimportação do GDASH: cada mudança de vencimento, valor, valor pago ou situação vira um evento ALTERACAO_IMPORTADA
-- da cobrança, com o campo, o valor anterior e o novo (ocorrido_em = momento da importação).
ALTER TABLE cobranca_gdash_evento ADD COLUMN campo VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL;
ALTER TABLE cobranca_gdash_evento ADD COLUMN valor_anterior VARCHAR(40) NULL;
ALTER TABLE cobranca_gdash_evento ADD COLUMN valor_novo VARCHAR(40) NULL;
ALTER TABLE cobranca_gdash_evento ADD CONSTRAINT cobranca_gdash_evento_campo_ck CHECK (
    campo IS NULL OR campo IN ('VENCIMENTO', 'VALOR_TOTAL', 'VALOR_PAGO', 'SITUACAO'));
