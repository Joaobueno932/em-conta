-- Foto diária da carteira de inadimplência (indicadores, etapa 6). A série começa no primeiro dia em que o job
-- rodar: nada é inventado para trás.

-- Por data, coluna, investidor (0 = sem investidor) e origem. Origem TOTAL: todos os casos (quantidade sem dupla
-- contagem); EM_CONTA e GDASH: os casos com valor vencido daquela origem e só o valor dela.
CREATE TABLE inad_foto (
    data DATE NOT NULL,
    coluna VARCHAR(20) NOT NULL,
    instituicao_id BIGINT NOT NULL,
    origem VARCHAR(10) NOT NULL,
    quantidade INT NOT NULL,
    valor DECIMAL(14, 2) NOT NULL,
    registrada_em DATETIME(6) NOT NULL,
    CONSTRAINT inad_foto_pk PRIMARY KEY (data, coluna, instituicao_id, origem),
    CONSTRAINT inad_foto_origem_ck CHECK (origem IN ('TOTAL', 'EM_CONTA', 'GDASH'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Casos que estavam para "contatar hoje" quando a foto do dia foi tirada (cobertura do indicador de contatos).
CREATE TABLE inad_foto_contatar (
    data DATE NOT NULL,
    caso_id BIGINT NOT NULL,
    CONSTRAINT inad_foto_contatar_pk PRIMARY KEY (data, caso_id),
    CONSTRAINT inad_foto_contatar_caso_fk FOREIGN KEY (caso_id) REFERENCES inad_caso (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
