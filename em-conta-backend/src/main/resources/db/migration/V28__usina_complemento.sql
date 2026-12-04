-- Complemento cadastral da usina (UL-01, UV-01, UI-01): responsável interno, coordenadas, dados técnicos,
-- disponibilidade para novos vínculos, tags e a estimativa de geração mensal. Todos opcionais (DP-01).
-- "Recebe novos clientes" é cadastral: não representa disponibilidade energética apurada nem rateio.
-- Instituição/investidor (RN-CLI-07) fica de fora até a definição do responsável.

ALTER TABLE usina
    ADD COLUMN responsavel_id BIGINT NULL,
    ADD COLUMN latitude DECIMAL(8, 6) NULL,
    ADD COLUMN longitude DECIMAL(9, 6) NULL,
    ADD COLUMN potencia_kwp DECIMAL(12, 3) NULL,
    ADD COLUMN marca_inversores VARCHAR(60) NULL,
    ADD COLUMN quantidade_inversores INT NULL,
    ADD COLUMN recebe_novos_clientes BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT usina_responsavel_fk FOREIGN KEY (responsavel_id) REFERENCES usuario (id),
    -- As duas coordenadas juntas, em graus decimais (WGS 84).
    ADD CONSTRAINT usina_coordenadas_ck CHECK (
        (latitude IS NULL) = (longitude IS NULL)
        AND (latitude IS NULL OR latitude BETWEEN -90 AND 90)
        AND (longitude IS NULL OR longitude BETWEEN -180 AND 180)),
    ADD CONSTRAINT usina_potencia_ck CHECK (potencia_kwp IS NULL OR potencia_kwp > 0),
    ADD CONSTRAINT usina_inversores_ck CHECK (quantidade_inversores IS NULL OR quantidade_inversores > 0);

CREATE INDEX usina_responsavel_ix ON usina (responsavel_id);
CREATE INDEX usina_cidade_ix ON usina (cidade);

-- Tags livres da usina; a mesma tag (sem acentos e caixa) não se repete na usina.
CREATE TABLE usina_tag (
    usina_id BIGINT NOT NULL,
    chave VARCHAR(40) NOT NULL,
    nome VARCHAR(40) NOT NULL,
    CONSTRAINT usina_tag_pk PRIMARY KEY (usina_id, chave),
    CONSTRAINT usina_tag_usina_fk FOREIGN KEY (usina_id) REFERENCES usina (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Estimativa de geração por mês do ano (1 a 12), em kWh. É estimativa cadastral, não geração medida, e
-- guarda a fonte, o autor e o instante do lançamento (decisão do responsável em 02/12/2026; RN-GER-01/02).
-- Hoje a única fonte é o lançamento manual; as demais (monitoramento, inversor, concessionária, arquivo)
-- chegam com o módulo de geração.
CREATE TABLE usina_estimativa_mensal (
    usina_id BIGINT NOT NULL,
    mes TINYINT NOT NULL,
    energia_kwh DECIMAL(14, 3) NOT NULL,
    fonte VARCHAR(30) NOT NULL,
    registrado_em DATETIME(6) NOT NULL,
    registrado_por BIGINT NOT NULL,
    CONSTRAINT usina_estimativa_mensal_pk PRIMARY KEY (usina_id, mes),
    CONSTRAINT usina_estimativa_mes_ck CHECK (mes BETWEEN 1 AND 12),
    CONSTRAINT usina_estimativa_energia_ck CHECK (energia_kwh >= 0),
    CONSTRAINT usina_estimativa_fonte_ck CHECK (fonte IN ('LANCAMENTO_MANUAL')),
    CONSTRAINT usina_estimativa_usina_fk FOREIGN KEY (usina_id) REFERENCES usina (id),
    CONSTRAINT usina_estimativa_autor_fk FOREIGN KEY (registrado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
