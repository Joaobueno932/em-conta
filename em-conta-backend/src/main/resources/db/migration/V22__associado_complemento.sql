-- Complemento cadastral do associado (protótipo: NA-01 a NA-05, ED-01, AD-01 e AD-07): número do cliente,
-- origem do contato, concessionária e endereço da sede, dados pessoais (só PF) e preferências de
-- comunicação. Todos opcionais enquanto o DP-01 não define os obrigatórios (decisão do responsável em
-- 02/12/2026). Origem, gênero, estado civil e nacionalidade são listas fixas, as das pranchas.
ALTER TABLE associado
    ADD COLUMN numero_cliente VARCHAR(30) NULL,
    ADD COLUMN origem VARCHAR(30) NULL,
    ADD COLUMN concessionaria VARCHAR(30) NULL,
    ADD COLUMN endereco_cep CHAR(8) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN endereco_logradouro VARCHAR(150) NULL,
    ADD COLUMN endereco_numero VARCHAR(20) NULL,
    ADD COLUMN endereco_complemento VARCHAR(80) NULL,
    ADD COLUMN endereco_bairro VARCHAR(80) NULL,
    ADD COLUMN endereco_cidade VARCHAR(100) NULL,
    ADD COLUMN endereco_uf CHAR(2) NULL,
    ADD COLUMN nascimento DATE NULL,
    ADD COLUMN genero VARCHAR(20) NULL,
    ADD COLUMN estado_civil VARCHAR(20) NULL,
    ADD COLUMN nacionalidade VARCHAR(20) NULL,
    ADD COLUMN naturalidade VARCHAR(100) NULL,
    ADD COLUMN relatorio_email BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN relatorio_whatsapp BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN acesso_portal BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT associado_origem_ck
        CHECK (origem IN ('PROSPECCAO_COMERCIAL', 'WHATSAPP', 'LP_NOVO', 'INDICACAO', 'OUTRO')),
    ADD CONSTRAINT associado_concessionaria_ck CHECK (concessionaria IN ('ENERGISA_MS')),
    ADD CONSTRAINT associado_cep_ck CHECK (endereco_cep IS NULL OR endereco_cep REGEXP '^[0-9]{8}$'),
    ADD CONSTRAINT associado_genero_ck CHECK (genero IN ('FEMININO', 'MASCULINO', 'OUTRO', 'NAO_INFORMADO')),
    ADD CONSTRAINT associado_estado_civil_ck
        CHECK (estado_civil IN ('SOLTEIRO', 'CASADO', 'DIVORCIADO', 'VIUVO', 'UNIAO_ESTAVEL')),
    ADD CONSTRAINT associado_nacionalidade_ck CHECK (nacionalidade IN ('BRASILEIRA', 'ESTRANGEIRA')),
    ADD CONSTRAINT associado_pessoais_ck CHECK (
        tipo = 'PF'
        OR (nascimento IS NULL AND genero IS NULL AND estado_civil IS NULL AND nacionalidade IS NULL
            AND naturalidade IS NULL));
