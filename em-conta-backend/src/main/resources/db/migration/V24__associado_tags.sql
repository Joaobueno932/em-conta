-- Tags do associado (protótipo: popover "Gerenciar Tags", NA-01 e AD-01). Catálogo compartilhado pela
-- equipe: o nome é único sem diferenciar maiúsculas nem acentos (collation utf8mb4_0900_ai_ci), e uma tag
-- criada no formulário fica disponível para todos os associados. O protótipo não tem edição nem exclusão de
-- tags, então o catálogo só cresce.
CREATE TABLE tag_associado (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(40) NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    CONSTRAINT tag_associado_pk PRIMARY KEY (id),
    CONSTRAINT tag_associado_nome_uk UNIQUE (nome),
    CONSTRAINT tag_associado_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE associado_tag (
    associado_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    CONSTRAINT associado_tag_pk PRIMARY KEY (associado_id, tag_id),
    CONSTRAINT associado_tag_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT associado_tag_tag_fk FOREIGN KEY (tag_id) REFERENCES tag_associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX associado_tag_tag_ix ON associado_tag (tag_id);
