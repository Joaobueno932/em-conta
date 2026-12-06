-- Minha conta: telefone e foto do próprio usuário e as preferências pessoais (por ora, o tema).

ALTER TABLE usuario
    ADD COLUMN telefone VARCHAR(20) NULL,
    -- Chave do objeto no armazenamento (MinIO); a foto nunca fica no banco.
    ADD COLUMN foto_chave VARCHAR(200) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN foto_tipo VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN foto_atualizada_em DATETIME(6) NULL,
    ADD CONSTRAINT usuario_foto_ck CHECK ((foto_chave IS NULL) = (foto_tipo IS NULL));

-- Preferências por usuário, chave → valor. O serviço aceita só chaves e valores conhecidos (ex.: TEMA).
CREATE TABLE usuario_preferencia (
    usuario_id BIGINT NOT NULL,
    chave VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    valor VARCHAR(40) NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    CONSTRAINT usuario_preferencia_pk PRIMARY KEY (usuario_id, chave),
    CONSTRAINT usuario_preferencia_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
