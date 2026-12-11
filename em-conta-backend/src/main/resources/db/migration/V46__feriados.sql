-- Feriados para o calendário de dias úteis (inadimplência: "Contatar hoje" e prazos em dias úteis).
-- Abrangência: nacional, estadual (MS) ou municipal (Campo Grande). Nada é apagado: a exclusão marca a linha.
CREATE TABLE feriado (
    id BIGINT NOT NULL AUTO_INCREMENT,
    data DATE NOT NULL,
    nome VARCHAR(80) NOT NULL,
    abrangencia VARCHAR(20) NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NULL,
    excluido_em DATETIME(6) NULL,
    excluido_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    -- Um feriado vigente por data.
    data_vigente DATE GENERATED ALWAYS AS (CASE WHEN excluido_em IS NULL THEN data END) STORED,
    CONSTRAINT feriado_pk PRIMARY KEY (id),
    CONSTRAINT feriado_data_vigente_uk UNIQUE (data_vigente),
    CONSTRAINT feriado_abrangencia_ck CHECK (abrangencia IN ('NACIONAL', 'MS', 'CAMPO_GRANDE')),
    CONSTRAINT feriado_exclusao_ck CHECK ((excluido_em IS NULL) = (excluido_por IS NULL)),
    CONSTRAINT feriado_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT feriado_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id),
    CONSTRAINT feriado_excluido_por_fk FOREIGN KEY (excluido_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX feriado_data_ix ON feriado (data);

ALTER TABLE auditoria_configuracao DROP CHECK auditoria_configuracao_area_ck;
ALTER TABLE auditoria_configuracao
    ADD CONSTRAINT auditoria_configuracao_area_ck CHECK (area IN ('EMPRESA', 'PARAMETROS', 'FERIADOS'));

-- 2027: feriados nacionais de lei, Criação do Estado (MS) e aniversário de Campo Grande. Carnaval e Corpus Christi
-- dependem de decreto (ponto facultativo) e não entram aqui: o administrador cadastra quando o decreto sair.
INSERT INTO feriado (data, nome, abrangencia, criado_em, atualizado_em)
VALUES
    ('2027-01-01', 'Confraternização Universal', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-03-26', 'Sexta-feira Santa', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-04-21', 'Tiradentes', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-05-01', 'Dia do Trabalho', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-08-26', 'Aniversário de Campo Grande', 'CAMPO_GRANDE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-09-07', 'Independência do Brasil', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-10-11', 'Criação do Estado de Mato Grosso do Sul', 'MS', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-10-12', 'Nossa Senhora Aparecida', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-11-02', 'Finados', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-11-15', 'Proclamação da República', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-11-20', 'Dia Nacional de Zumbi e da Consciência Negra', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('2027-12-25', 'Natal', 'NACIONAL', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));

INSERT INTO auditoria_configuracao (ocorrido_em, autor_id, area, acao, referencia, campo, antes, depois, justificativa)
VALUES (UTC_TIMESTAMP(6), NULL, 'FERIADOS', 'VALOR_INICIAL', '2027', 'feriados', NULL, '12 feriados',
        'Carga inicial de 2027: feriados nacionais de lei, Criação do Estado (MS) e aniversário de Campo Grande.');
