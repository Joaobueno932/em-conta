-- Decisões provisórias de 06/12/2026 (M4 e M6).

-- "Ocupado": não recebe distribuição automática, mas aceita transferência manual.
ALTER TABLE atd_presenca DROP CHECK atd_presenca_situacao_ck;
ALTER TABLE atd_presenca ADD CONSTRAINT atd_presenca_situacao_ck CHECK (situacao IN ('DISPONIVEL', 'AUSENTE', 'OCUPADO'));

-- Respostas rápidas pessoais: dono preenchido = só ele vê e edita; nulo = compartilhada com a equipe. O atalho é
-- único entre as compartilhadas e, para cada pessoa, entre as dela (pode repetir o de uma compartilhada).
ALTER TABLE atd_resposta_rapida
    ADD COLUMN dono_id BIGINT NULL,
    ADD COLUMN dono_chave BIGINT GENERATED ALWAYS AS (coalesce(dono_id, 0)) STORED,
    ADD CONSTRAINT atd_resposta_rapida_dono_fk FOREIGN KEY (dono_id) REFERENCES usuario (id);
ALTER TABLE atd_resposta_rapida DROP INDEX atd_resposta_rapida_atalho_uk;
ALTER TABLE atd_resposta_rapida ADD CONSTRAINT atd_resposta_rapida_atalho_uk UNIQUE (dono_chave, atalho);

-- Preferências de notificação por tipo: sem linha, o tipo está ligado. Menção e atribuição não podem ser
-- desligadas (regra na aplicação).
CREATE TABLE notificacao_preferencia (
    usuario_id BIGINT NOT NULL,
    tipo VARCHAR(40) NOT NULL,
    ativa BOOLEAN NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    CONSTRAINT notificacao_preferencia_pk PRIMARY KEY (usuario_id, tipo),
    CONSTRAINT notificacao_preferencia_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
