-- Ajustes da etapa 5 e avisos no sistema (sino) do acompanhamento de inadimplência.

-- Resultado do contato por e-mail enviado pelo sistema.
ALTER TABLE inad_evento DROP CHECK inad_evento_resultado_ck;
ALTER TABLE inad_evento ADD CONSTRAINT inad_evento_resultado_ck CHECK (resultado IS NULL OR resultado IN (
    'SEM_RESPOSTA', 'PROMESSA_PAGAMENTO', 'RECUSOU', 'CONTATO_INVALIDO', 'PAGOU', 'OUTRO', 'AVISO_ENVIADO'));

-- Qual aviso da régua o modelo "Aviso de inadimplência" é (só nesse tipo de modelo). Modelos antigos ficam sem
-- tipo e não enviam até alguém informar.
ALTER TABLE modelo_documento ADD COLUMN tipo_aviso VARCHAR(30) NULL;
ALTER TABLE modelo_documento ADD CONSTRAINT modelo_documento_tipo_aviso_ck CHECK (
    (tipo_aviso IS NULL OR tipo = 'AVISO_INADIMPLENCIA')
    AND (tipo_aviso IS NULL OR tipo_aviso IN (
        'COBRANCA_DIARIA', 'AVISO_PROTESTO', 'AVISO_NEGATIVACAO', 'AVISO_RESCISAO', 'AVISO_JUDICIALIZACAO')));

-- Prazo da retirada de protesto/negativação aberta na regularização, para os avisos de prazo.
ALTER TABLE inad_caso ADD COLUMN retirada_prazo DATE NULL;
ALTER TABLE inad_caso ADD COLUMN retirada_pendencia_id BIGINT NULL;

-- Avisos já disparados: um por evento (caso, tipo e chave do evento), sem repetir no dia seguinte.
CREATE TABLE inad_aviso (
    id BIGINT NOT NULL AUTO_INCREMENT,
    caso_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    chave VARCHAR(80) NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    CONSTRAINT inad_aviso_pk PRIMARY KEY (id),
    CONSTRAINT inad_aviso_caso_fk FOREIGN KEY (caso_id) REFERENCES inad_caso (id),
    CONSTRAINT inad_aviso_tipo_ck CHECK (tipo IN ('PROMESSA_VENCIDA', 'PARCELA_VENCIDA', 'ATRASADO_NA_REGUA',
        'RETIRADA_PRAZO', 'RETIRADA_VENCIDA')),
    CONSTRAINT inad_aviso_uk UNIQUE (caso_id, tipo, chave)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
