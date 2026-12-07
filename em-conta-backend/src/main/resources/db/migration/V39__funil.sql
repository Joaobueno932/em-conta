-- M10 — Funil de vendas (decisões provisórias de 06/12/2026, ver docs/decisoes-provisorias.md). Etapas, motivos de
-- perda e critérios de "não se encaixa" ficam em tabela, com os valores das pranchas (FV, OP, OV-V); a proposta
-- comercial fica fora até a DP-02. A conversão em associado acontece quando o contrato ligado é assinado.

CREATE TABLE funil_etapa (
    codigo VARCHAR(20) NOT NULL,
    rotulo VARCHAR(60) NOT NULL,
    ordem INT NOT NULL,
    -- Resultado final: a oportunidade não volta ao funil.
    resultado BOOLEAN NOT NULL,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT funil_etapa_pk PRIMARY KEY (codigo),
    CONSTRAINT funil_etapa_ordem_uk UNIQUE (ordem)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO funil_etapa (codigo, rotulo, ordem, resultado) VALUES
    ('OPORTUNIDADE', 'Oportunidades', 1, FALSE),
    ('NEGOCIACAO', 'Em negociação', 2, FALSE),
    ('PENDENTE', 'Pendente assinatura', 3, FALSE),
    ('ASSOCIADO', 'Associados', 4, TRUE),
    ('PERDIDO', 'Perdido', 5, TRUE),
    ('NAO_ENCAIXA', 'Não se encaixa', 6, TRUE);

CREATE TABLE funil_motivo_perda (
    id BIGINT NOT NULL AUTO_INCREMENT,
    rotulo VARCHAR(120) NOT NULL,
    ordem INT NOT NULL,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT funil_motivo_perda_pk PRIMARY KEY (id),
    CONSTRAINT funil_motivo_perda_rotulo_uk UNIQUE (rotulo)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO funil_motivo_perda (rotulo, ordem) VALUES
    ('Economia considerada insuficiente', 1),
    ('Sem retorno do contato', 2),
    ('Desistiu antes da assinatura', 3),
    ('Optou por outra empresa', 4);

-- Critério de qualificação: o rótulo do formulário e o do resumo da visão geral (FV-05).
CREATE TABLE funil_criterio (
    id BIGINT NOT NULL AUTO_INCREMENT,
    rotulo VARCHAR(120) NOT NULL,
    rotulo_resumo VARCHAR(120) NOT NULL,
    ordem INT NOT NULL,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT funil_criterio_pk PRIMARY KEY (id),
    CONSTRAINT funil_criterio_rotulo_uk UNIQUE (rotulo)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO funil_criterio (rotulo, rotulo_resumo, ordem) VALUES
    ('Consumo médio mínimo de 155 kWh', 'Consumo médio abaixo de 155 kWh', 1),
    ('Sem benefício social na conta', 'Benefício social na conta', 2),
    ('Concessionária / região atendida', 'Concessionária ou região não atendida', 3),
    ('Sem geração/injeção incompatível', 'Geração/injeção incompatível', 4);

CREATE TABLE oportunidade (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(200) NOT NULL,
    -- Somente dígitos, com DDD.
    telefone VARCHAR(15) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    cpf CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NULL,
    email VARCHAR(254) NULL,
    origem VARCHAR(12) NOT NULL,
    responsavel_id BIGINT NULL,
    etapa VARCHAR(20) NOT NULL,
    etapa_desde DATETIME(6) NOT NULL,
    motivo_perda_id BIGINT NULL,
    criterio_id BIGINT NULL,
    -- Observação da perda ou evidência do "não se encaixa".
    resultado_texto VARCHAR(500) NULL,
    resultado_em DATETIME(6) NULL,
    contrato_id BIGINT NULL,
    associado_id BIGINT NULL,
    pendencia VARCHAR(200) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por BIGINT NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT oportunidade_pk PRIMARY KEY (id),
    CONSTRAINT oportunidade_contrato_uk UNIQUE (contrato_id),
    CONSTRAINT oportunidade_origem_ck CHECK (origem IN ('WHATSAPP', 'LP', 'INDICACAO')),
    CONSTRAINT oportunidade_etapa_fk FOREIGN KEY (etapa) REFERENCES funil_etapa (codigo),
    CONSTRAINT oportunidade_motivo_fk FOREIGN KEY (motivo_perda_id) REFERENCES funil_motivo_perda (id),
    CONSTRAINT oportunidade_criterio_fk FOREIGN KEY (criterio_id) REFERENCES funil_criterio (id),
    CONSTRAINT oportunidade_responsavel_fk FOREIGN KEY (responsavel_id) REFERENCES usuario (id),
    CONSTRAINT oportunidade_criado_por_fk FOREIGN KEY (criado_por) REFERENCES usuario (id),
    CONSTRAINT oportunidade_contrato_fk FOREIGN KEY (contrato_id) REFERENCES contrato (id),
    CONSTRAINT oportunidade_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX oportunidade_etapa_ix ON oportunidade (etapa, etapa_desde, id);
CREATE INDEX oportunidade_telefone_ix ON oportunidade (telefone);
CREATE INDEX oportunidade_criado_ix ON oportunidade (criado_em);

CREATE TABLE oportunidade_tarefa (
    id BIGINT NOT NULL AUTO_INCREMENT,
    oportunidade_id BIGINT NOT NULL,
    titulo VARCHAR(120) NOT NULL,
    descricao VARCHAR(500) NULL,
    prazo DATE NOT NULL,
    responsavel_id BIGINT NOT NULL,
    concluida_em DATETIME(6) NULL,
    concluida_por BIGINT NULL,
    criada_em DATETIME(6) NOT NULL,
    CONSTRAINT oportunidade_tarefa_pk PRIMARY KEY (id),
    CONSTRAINT oportunidade_tarefa_oportunidade_fk FOREIGN KEY (oportunidade_id) REFERENCES oportunidade (id),
    CONSTRAINT oportunidade_tarefa_responsavel_fk FOREIGN KEY (responsavel_id) REFERENCES usuario (id),
    CONSTRAINT oportunidade_tarefa_concluida_por_fk FOREIGN KEY (concluida_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Histórico da oportunidade (somente inclusão). Etapas alcançadas ficam aqui (tipo ETAPA), para o resumo.
CREATE TABLE oportunidade_evento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    oportunidade_id BIGINT NOT NULL,
    tipo VARCHAR(12) NOT NULL,
    etapa VARCHAR(20) NULL,
    texto VARCHAR(300) NOT NULL,
    corpo VARCHAR(500) NULL,
    autor_usuario_id BIGINT NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT oportunidade_evento_pk PRIMARY KEY (id),
    CONSTRAINT oportunidade_evento_tipo_ck CHECK (tipo IN ('ETAPA', 'NOTA', 'ATIVIDADE')),
    CONSTRAINT oportunidade_evento_oportunidade_fk FOREIGN KEY (oportunidade_id) REFERENCES oportunidade (id),
    CONSTRAINT oportunidade_evento_autor_fk FOREIGN KEY (autor_usuario_id) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX oportunidade_evento_ix ON oportunidade_evento (oportunidade_id, ocorrido_em, id);
CREATE INDEX oportunidade_evento_etapa_ix ON oportunidade_evento (tipo, etapa, oportunidade_id);
