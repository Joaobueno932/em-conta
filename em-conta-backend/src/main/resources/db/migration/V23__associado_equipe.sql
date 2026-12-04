-- Equipe Em Conta do associado (protótipo: NA-01, AD-01 e os modais "Selecionar Responsáveis" e
-- "Compartilhar com"): um vendedor, os responsáveis e os usuários com quem o cadastro é compartilhado.
-- Registra só a atribuição; não restringe quem vê o cadastro (isso depende da matriz de permissões, DP-16).
CREATE TABLE associado_equipe (
    associado_id BIGINT NOT NULL,
    papel VARCHAR(15) NOT NULL,
    usuario_id BIGINT NOT NULL,
    CONSTRAINT associado_equipe_pk PRIMARY KEY (associado_id, papel, usuario_id),
    CONSTRAINT associado_equipe_papel_ck CHECK (papel IN ('VENDEDOR', 'RESPONSAVEL', 'COMPARTILHADO')),
    CONSTRAINT associado_equipe_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT associado_equipe_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Filtro "Responsável" da listagem.
CREATE INDEX associado_equipe_usuario_ix ON associado_equipe (usuario_id, papel, associado_id);
