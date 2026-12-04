-- Instituição: o investidor dono das fazendas (RN-CLI-07; regra confirmada pelo responsável em 04/12/2026).
-- Uma instituição tem várias fazendas e cada fazenda pertence a uma só. A usina herda a instituição da fazenda;
-- só a usina sem fazenda guarda a própria. Nada é copiado: a instituição efetiva sai da visão
-- usina_instituicao_efetiva. As colunas nascem anuláveis porque fazendas e usinas atuais não têm instituição;
-- depois do preenchimento, uma migration futura torna fazenda.instituicao_id obrigatória e exige fazenda ou
-- instituição na usina.

CREATE TABLE instituicao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(150) NOT NULL,
    -- Nome sem acentos e em minúsculas: duas instituições não têm o mesmo nome.
    chave_nome VARCHAR(150) NOT NULL,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT instituicao_pk PRIMARY KEY (id),
    CONSTRAINT instituicao_chave_nome_uk UNIQUE (chave_nome),
    CONSTRAINT instituicao_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT instituicao_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX instituicao_nome_ix ON instituicao (nome);

ALTER TABLE fazenda
    ADD COLUMN instituicao_id BIGINT NULL,
    ADD CONSTRAINT fazenda_instituicao_fk FOREIGN KEY (instituicao_id) REFERENCES instituicao (id);

CREATE INDEX fazenda_instituicao_ix ON fazenda (instituicao_id);

-- Só para usina sem fazenda: com fazenda, a instituição é a dela. O MySQL aplica CHECK desde a 8.0.16.
ALTER TABLE usina
    ADD COLUMN instituicao_id BIGINT NULL,
    ADD CONSTRAINT usina_instituicao_fk FOREIGN KEY (instituicao_id) REFERENCES instituicao (id),
    ADD CONSTRAINT usina_fazenda_ou_instituicao_ck CHECK (fazenda_id IS NULL OR instituicao_id IS NULL);

CREATE INDEX usina_instituicao_ix ON usina (instituicao_id);

-- Instituição efetiva de cada usina: a da fazenda ou, sem fazenda, a própria. Única fonte para listagens,
-- filtros e indicadores.
CREATE VIEW usina_instituicao_efetiva AS
SELECT u.id AS usina_id, COALESCE(f.instituicao_id, u.instituicao_id) AS instituicao_id
FROM usina u
LEFT JOIN fazenda f ON f.id = u.fazenda_id;

-- Cadastro, edição e situação da instituição entram no mesmo histórico de fazendas e usinas.
ALTER TABLE historico_usinas
    ADD COLUMN instituicao_id BIGINT NULL,
    ADD CONSTRAINT historico_usinas_instituicao_fk FOREIGN KEY (instituicao_id) REFERENCES instituicao (id);

CREATE INDEX historico_usinas_instituicao_ix ON historico_usinas (instituicao_id, ocorrido_em, id);
