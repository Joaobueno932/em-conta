-- Notificações no sistema (sino): uma linha por destinatário. Ler não resolve pendência nem altera o registro de
-- origem; só marca a notificação.
CREATE TABLE notificacao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    usuario_id BIGINT NOT NULL,
    tipo VARCHAR(40) NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    detalhe VARCHAR(300) NULL,
    -- Registro de origem, para a tela abrir (ex.: ATENDIMENTO + id). Pode deixar de existir ou ficar sem acesso.
    referencia_tipo VARCHAR(30) NULL,
    referencia_id BIGINT NULL,
    criada_em DATETIME(6) NOT NULL,
    lida_em DATETIME(6) NULL,
    CONSTRAINT notificacao_pk PRIMARY KEY (id),
    CONSTRAINT notificacao_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT notificacao_referencia_ck CHECK ((referencia_tipo IS NULL) = (referencia_id IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX notificacao_usuario_ix ON notificacao (usuario_id, lida_em, criada_em, id);

-- Registro de publicações do Spring Modulith (esquema v2 do spring-modulith-events-jdbc 2.1.2, MySQL). O nome
-- fica em maiúsculas porque é assim que o Modulith consulta (o MySQL no Linux diferencia caixa em tabelas).
CREATE TABLE EVENT_PUBLICATION (
    ID VARCHAR(36) NOT NULL,
    LISTENER_ID VARCHAR(512) NOT NULL,
    EVENT_TYPE VARCHAR(512) NOT NULL,
    SERIALIZED_EVENT VARCHAR(4000) NOT NULL,
    PUBLICATION_DATE TIMESTAMP(6) NOT NULL,
    COMPLETION_DATE TIMESTAMP(6) DEFAULT NULL NULL,
    STATUS VARCHAR(20),
    COMPLETION_ATTEMPTS INT,
    LAST_RESUBMISSION_DATE TIMESTAMP(6) DEFAULT NULL NULL,
    PRIMARY KEY (ID),
    INDEX EVENT_PUBLICATION_BY_COMPLETION_DATE_IDX (COMPLETION_DATE)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
