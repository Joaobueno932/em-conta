-- Modelos de e-mail de aviso de inadimplência em Documentos (etapa 5 do quadro de inadimplência). Não viram
-- contrato: contrato_tipo_ck continua só com adesão, aditivo e cancelamento.
ALTER TABLE modelo_documento DROP CHECK modelo_documento_tipo_ck;
ALTER TABLE modelo_documento ADD CONSTRAINT modelo_documento_tipo_ck
    CHECK (tipo IN ('ADESAO', 'ADITIVO', 'CANCELAMENTO', 'AVISO_INADIMPLENCIA'));
