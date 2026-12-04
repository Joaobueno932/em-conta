-- Notas da linha do tempo do associado (protótipo: AD-05, AD-10 e o compositor da aba Histórico), com menções
-- a usuários da equipe. Somente inclusão: o protótipo não edita nem apaga notas.
CREATE TABLE associado_nota (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    texto VARCHAR(2000) NOT NULL,
    autor_usuario_id BIGINT NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    CONSTRAINT associado_nota_pk PRIMARY KEY (id),
    CONSTRAINT associado_nota_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT associado_nota_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX associado_nota_associado_ix ON associado_nota (associado_id, criado_em, id);

CREATE TABLE associado_nota_mencao (
    nota_id BIGINT NOT NULL,
    usuario_id BIGINT NOT NULL,
    CONSTRAINT associado_nota_mencao_pk PRIMARY KEY (nota_id, usuario_id),
    CONSTRAINT associado_nota_mencao_nota_fk FOREIGN KEY (nota_id) REFERENCES associado_nota (id),
    CONSTRAINT associado_nota_mencao_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX associado_nota_mencao_usuario_ix ON associado_nota_mencao (usuario_id);
