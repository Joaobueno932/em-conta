-- API do cliente (app/portal; RN-APP-01 a 08). Decisões do responsável em 07/12/2026 e provisórias em
-- docs/decisoes-provisorias.md (M14). Conta de PESSOA, separada dos usuários internos: N contas por associado
-- (PJ com várias pessoas), cada uma com nome, e-mail e CPF próprios; uma pessoa pode acessar mais de um associado.

CREATE TABLE cliente_conta (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(150) NOT NULL,
    -- E-mail normalizado (minúsculas) e CPF só com dígitos: ambos servem de login.
    email VARCHAR(254) NOT NULL,
    cpf CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    senha_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL,
    situacao VARCHAR(10) NOT NULL,
    termos_versao INT NULL,
    termos_aceitos_em DATETIME(6) NULL,
    -- IP do aceite (LGPD). Guardado como recebido; nunca vai para log.
    termos_ip VARCHAR(45) NULL,
    criada_em DATETIME(6) NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT cliente_conta_pk PRIMARY KEY (id),
    CONSTRAINT cliente_conta_email_uk UNIQUE (email),
    CONSTRAINT cliente_conta_cpf_uk UNIQUE (cpf),
    CONSTRAINT cliente_conta_cpf_ck CHECK (cpf REGEXP '^[0-9]{11}$'),
    CONSTRAINT cliente_conta_situacao_ck CHECK (situacao IN ('ATIVA', 'BLOQUEADA'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Acesso da conta a um associado. TITULAR (PF), REPRESENTANTE (PJ; convida e revoga as demais) ou MEMBRO.
CREATE TABLE cliente_acesso (
    id BIGINT NOT NULL AUTO_INCREMENT,
    conta_id BIGINT NOT NULL,
    associado_id BIGINT NOT NULL,
    papel VARCHAR(15) NOT NULL,
    concedido_em DATETIME(6) NOT NULL,
    -- Quem concedeu: usuário interno, outra conta (representante) ou nenhum (autocadastro).
    concedido_por_usuario BIGINT NULL,
    concedido_por_conta BIGINT NULL,
    revogado_em DATETIME(6) NULL,
    revogado_por_usuario BIGINT NULL,
    revogado_por_conta BIGINT NULL,
    ativo_chave VARCHAR(41) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (CASE WHEN revogado_em IS NULL THEN CONCAT(conta_id, ':', associado_id) END) STORED,
    CONSTRAINT cliente_acesso_pk PRIMARY KEY (id),
    CONSTRAINT cliente_acesso_ativo_uk UNIQUE (ativo_chave),
    CONSTRAINT cliente_acesso_papel_ck CHECK (papel IN ('TITULAR', 'REPRESENTANTE', 'MEMBRO')),
    CONSTRAINT cliente_acesso_conta_fk FOREIGN KEY (conta_id) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_acesso_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT cliente_acesso_usuario_fk FOREIGN KEY (concedido_por_usuario) REFERENCES usuario (id),
    CONSTRAINT cliente_acesso_conta_concedente_fk FOREIGN KEY (concedido_por_conta) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_acesso_revogado_usuario_fk FOREIGN KEY (revogado_por_usuario) REFERENCES usuario (id),
    CONSTRAINT cliente_acesso_revogado_conta_fk FOREIGN KEY (revogado_por_conta) REFERENCES cliente_conta (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cliente_acesso_associado_ix ON cliente_acesso (associado_id, revogado_em);
CREATE INDEX cliente_acesso_conta_ix ON cliente_acesso (conta_id, revogado_em);

-- Convite de uma pessoa para acessar o associado (pelo administrador ou pelo representante). O token só existe
-- como hash; o link vai por e-mail para o endereço da pessoa convidada.
CREATE TABLE cliente_convite (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    nome VARCHAR(150) NOT NULL,
    email VARCHAR(254) NOT NULL,
    cpf CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    papel VARCHAR(15) NOT NULL,
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    expira_em DATETIME(6) NOT NULL,
    usado_em DATETIME(6) NULL,
    cancelado_em DATETIME(6) NULL,
    criado_em DATETIME(6) NOT NULL,
    criado_por_usuario BIGINT NULL,
    criado_por_conta BIGINT NULL,
    CONSTRAINT cliente_convite_pk PRIMARY KEY (id),
    CONSTRAINT cliente_convite_token_uk UNIQUE (token_hash),
    CONSTRAINT cliente_convite_papel_ck CHECK (papel IN ('TITULAR', 'REPRESENTANTE', 'MEMBRO')),
    CONSTRAINT cliente_convite_autor_ck CHECK (criado_por_usuario IS NOT NULL OR criado_por_conta IS NOT NULL),
    CONSTRAINT cliente_convite_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT cliente_convite_usuario_fk FOREIGN KEY (criado_por_usuario) REFERENCES usuario (id),
    CONSTRAINT cliente_convite_conta_fk FOREIGN KEY (criado_por_conta) REFERENCES cliente_conta (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cliente_convite_associado_ix ON cliente_convite (associado_id, criado_em);

-- Códigos de uso único (6 dígitos, só o hash): LOGIN (para o e-mail da conta) e AUTOCADASTRO (para o contato já
-- cadastrado no associado). A solicitação é identificada por um id opaco; a de documento inexistente não grava
-- nada (a resposta é a mesma). CADASTRO: código já conferido, que autoriza concluir o autocadastro.
CREATE TABLE cliente_codigo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    solicitacao CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    finalidade VARCHAR(15) NOT NULL,
    conta_id BIGINT NULL,
    associado_id BIGINT NULL,
    codigo_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    tentativas INT NOT NULL DEFAULT 0,
    expira_em DATETIME(6) NOT NULL,
    usado_em DATETIME(6) NULL,
    criado_em DATETIME(6) NOT NULL,
    CONSTRAINT cliente_codigo_pk PRIMARY KEY (id),
    CONSTRAINT cliente_codigo_solicitacao_uk UNIQUE (solicitacao),
    CONSTRAINT cliente_codigo_finalidade_ck CHECK (finalidade IN ('LOGIN', 'AUTOCADASTRO', 'CADASTRO')),
    CONSTRAINT cliente_codigo_conta_fk FOREIGN KEY (conta_id) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_codigo_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Refresh tokens: opacos, só o hash, rotativos. Cada login abre uma família; reapresentar um token já trocado
-- revoga a família inteira (sinal de roubo).
CREATE TABLE cliente_refresh (
    id BIGINT NOT NULL AUTO_INCREMENT,
    familia CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    conta_id BIGINT NOT NULL,
    associado_id BIGINT NULL,
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    emitido_em DATETIME(6) NOT NULL,
    expira_em DATETIME(6) NOT NULL,
    trocado_em DATETIME(6) NULL,
    revogado_em DATETIME(6) NULL,
    CONSTRAINT cliente_refresh_pk PRIMARY KEY (id),
    CONSTRAINT cliente_refresh_token_uk UNIQUE (token_hash),
    CONSTRAINT cliente_refresh_conta_fk FOREIGN KEY (conta_id) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_refresh_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cliente_refresh_familia_ix ON cliente_refresh (familia);
CREATE INDEX cliente_refresh_conta_ix ON cliente_refresh (conta_id, revogado_em);

-- Limite de tentativas da API do cliente (login, código, autocadastro), persistido como o do acesso interno.
CREATE TABLE cliente_limite_tentativa (
    tipo VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    chave CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    tentativas INT NOT NULL,
    janela_inicio DATETIME(6) NOT NULL,
    bloqueado_ate DATETIME(6) NULL,
    CONSTRAINT cliente_limite_tentativa_pk PRIMARY KEY (tipo, chave)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Trilha da conta (somente inclusão): tudo o que a pessoa faz pela API do cliente, com o associado ativo.
-- detalhe nunca leva senha, token, código ou documento completo.
CREATE TABLE cliente_auditoria (
    id BIGINT NOT NULL AUTO_INCREMENT,
    conta_id BIGINT NULL,
    associado_id BIGINT NULL,
    acao VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    referencia VARCHAR(60) NULL,
    detalhe VARCHAR(300) NULL,
    ocorrido_em DATETIME(6) NOT NULL,
    CONSTRAINT cliente_auditoria_pk PRIMARY KEY (id),
    CONSTRAINT cliente_auditoria_conta_fk FOREIGN KEY (conta_id) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_auditoria_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cliente_auditoria_conta_ix ON cliente_auditoria (conta_id, ocorrido_em, id);
CREATE INDEX cliente_auditoria_associado_ix ON cliente_auditoria (associado_id, ocorrido_em, id);

-- Termos de uso e política de privacidade (LGPD). O texto ainda não existe: é publicado por um administrador.
-- A versão vigente é a maior; quando muda, o aceite é pedido de novo.
CREATE TABLE cliente_termos (
    versao INT NOT NULL,
    texto MEDIUMTEXT NOT NULL,
    publicada_em DATETIME(6) NOT NULL,
    publicada_por BIGINT NOT NULL,
    CONSTRAINT cliente_termos_pk PRIMARY KEY (versao),
    CONSTRAINT cliente_termos_autor_fk FOREIGN KEY (publicada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Pedido de alteração cadastral feito pelo cliente: não altera o cadastro, vira pendência para a equipe.
CREATE TABLE cliente_alteracao_cadastral (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    conta_id BIGINT NOT NULL,
    -- Lista JSON de {campo, valorAtual, valorPedido}.
    alteracoes JSON NOT NULL,
    observacao VARCHAR(500) NULL,
    pendencia_id BIGINT NULL,
    criada_em DATETIME(6) NOT NULL,
    CONSTRAINT cliente_alteracao_pk PRIMARY KEY (id),
    CONSTRAINT cliente_alteracao_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT cliente_alteracao_conta_fk FOREIGN KEY (conta_id) REFERENCES cliente_conta (id),
    CONSTRAINT cliente_alteracao_pendencia_fk FOREIGN KEY (pendencia_id) REFERENCES pendencia (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX cliente_alteracao_associado_ix ON cliente_alteracao_cadastral (associado_id, criada_em);

-- Pendência aberta pelo pedido do cliente (resolvida por uma pessoa, com motivo).
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR', 'ALTERACAO_CLIENTE')));

-- Documentos do associado visíveis ao cliente: só os marcados pela equipe (decisão provisória).
ALTER TABLE associado_documento ADD COLUMN visivel_cliente BOOLEAN NOT NULL DEFAULT FALSE;

-- Atendimento: canal APP (chamados do cliente) ao lado do WhatsApp. Um contato APP por associado; as mensagens
-- de entrada guardam a conta (pessoa) que escreveu.
ALTER TABLE atd_contato
    MODIFY wa_id VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN canal VARCHAR(10) NOT NULL DEFAULT 'WHATSAPP',
    ADD COLUMN associado_app_id BIGINT NULL,
    ADD CONSTRAINT atd_contato_canal_ck CHECK (canal IN ('WHATSAPP', 'APP')),
    ADD CONSTRAINT atd_contato_canal_dados_ck CHECK (
        (canal = 'WHATSAPP' AND wa_id IS NOT NULL AND associado_app_id IS NULL)
        OR (canal = 'APP' AND wa_id IS NULL AND associado_app_id IS NOT NULL)),
    ADD CONSTRAINT atd_contato_associado_app_uk UNIQUE (associado_app_id),
    ADD CONSTRAINT atd_contato_associado_app_fk FOREIGN KEY (associado_app_id) REFERENCES associado (id);

ALTER TABLE atd_mensagem
    ADD COLUMN autor_conta_cliente_id BIGINT NULL,
    ADD CONSTRAINT atd_mensagem_autor_conta_fk FOREIGN KEY (autor_conta_cliente_id) REFERENCES cliente_conta (id);

ALTER TABLE atd_anexo
    ADD COLUMN autor_conta_cliente_id BIGINT NULL,
    ADD CONSTRAINT atd_anexo_autor_conta_fk FOREIGN KEY (autor_conta_cliente_id) REFERENCES cliente_conta (id);
