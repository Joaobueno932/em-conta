-- Configurações (US-POR-04/05): dados da empresa, parâmetros do sistema e a auditoria das alterações.

-- Dados da empresa: uma única linha (id = 1), criada vazia; o administrador preenche.
CREATE TABLE empresa (
    id TINYINT NOT NULL,
    razao_social VARCHAR(200) NULL,
    nome_fantasia VARCHAR(150) NULL,
    cnpj CHAR(14) CHARACTER SET ascii COLLATE ascii_bin NULL,
    email VARCHAR(320) NULL,
    telefone VARCHAR(20) NULL,
    endereco VARCHAR(300) NULL,
    cidade VARCHAR(100) NULL,
    uf CHAR(2) NULL,
    cep CHAR(8) CHARACTER SET ascii COLLATE ascii_bin NULL,
    atualizado_em DATETIME(6) NULL,
    atualizado_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT empresa_pk PRIMARY KEY (id),
    CONSTRAINT empresa_unica_ck CHECK (id = 1),
    CONSTRAINT empresa_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO empresa (id, versao) VALUES (1, 0);

-- Parâmetros do sistema. Título, unidade, limites e origem ficam no catálogo do código
-- (ParametroSistema); aqui só o valor vigente. Valor nulo: o documento não define, o administrador preenche.
CREATE TABLE parametro_sistema (
    chave VARCHAR(60) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    valor INT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    atualizado_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT parametro_sistema_pk PRIMARY KEY (chave),
    CONSTRAINT parametro_sistema_atualizado_por_fk FOREIGN KEY (atualizado_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Valores iniciais da Especificação funcional v1.3 (RN-CON-06, RN-SAI-01/04, RN-SAI-06). O limite de
-- inadimplência para o rateio (RN-RAT-03/04) não tem valor no documento.
INSERT INTO parametro_sistema (chave, valor, atualizado_em, atualizado_por) VALUES
    ('LEMBRETE_ASSINATURA_HORAS', 24, UTC_TIMESTAMP(6), NULL),
    ('INADIMPLENCIA_DESCADASTRAMENTO_DIAS', 60, UTC_TIMESTAMP(6), NULL),
    ('PRAZO_DESCADASTRO_DIAS', 90, UTC_TIMESTAMP(6), NULL),
    ('INADIMPLENCIA_LIMITACAO_RATEIO_DIAS', NULL, UTC_TIMESTAMP(6), NULL);

-- Auditoria das configurações: somente inclusão. Autor nulo = sistema (ex.: valor inicial da especificação).
-- A justificativa é obrigatória nos parâmetros; para a empresa, o serviço registra um texto padrão.
CREATE TABLE auditoria_configuracao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ocorrido_em DATETIME(6) NOT NULL,
    autor_id BIGINT NULL,
    area VARCHAR(20) NOT NULL,
    acao VARCHAR(30) NOT NULL,
    referencia VARCHAR(60) NOT NULL,
    campo VARCHAR(40) NULL,
    antes VARCHAR(500) NULL,
    depois VARCHAR(500) NULL,
    justificativa VARCHAR(500) NOT NULL,
    CONSTRAINT auditoria_configuracao_pk PRIMARY KEY (id),
    CONSTRAINT auditoria_configuracao_autor_fk FOREIGN KEY (autor_id) REFERENCES usuario (id),
    CONSTRAINT auditoria_configuracao_area_ck CHECK (area IN ('EMPRESA', 'PARAMETROS'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX auditoria_configuracao_ocorrido_ix ON auditoria_configuracao (ocorrido_em, id);
CREATE INDEX auditoria_configuracao_referencia_ix ON auditoria_configuracao (area, referencia, ocorrido_em);

INSERT INTO auditoria_configuracao (ocorrido_em, autor_id, area, acao, referencia, campo, antes, depois, justificativa)
VALUES
    (UTC_TIMESTAMP(6), NULL, 'PARAMETROS', 'VALOR_INICIAL', 'LEMBRETE_ASSINATURA_HORAS', 'valor', NULL, '24',
     'Valor inicial da Especificação funcional v1.3 (RN-CON-06).'),
    (UTC_TIMESTAMP(6), NULL, 'PARAMETROS', 'VALOR_INICIAL', 'INADIMPLENCIA_DESCADASTRAMENTO_DIAS', 'valor', NULL, '60',
     'Valor inicial da Especificação funcional v1.3 (RN-SAI-01 e RN-SAI-04).'),
    (UTC_TIMESTAMP(6), NULL, 'PARAMETROS', 'VALOR_INICIAL', 'PRAZO_DESCADASTRO_DIAS', 'valor', NULL, '90',
     'Valor inicial da Especificação funcional v1.3 (RN-SAI-06).');
