-- Documentos do associado (protótipo: AT-11/12, NC-04, RV-D e o painel de anexos de AD-01). Tipos da lista
-- fixa aprovada pelo responsável em 04/12/2026; PDF, JPG ou PNG até 10 MB. O arquivo fica no armazenamento de
-- objetos (chave_objeto); aqui ficam os metadados. A UC só se aplica à conta de energia e ao comprovante de
-- titularidade. Remoção lógica: o registro e o arquivo continuam guardados (RN-CLI-08).
CREATE TABLE associado_documento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    associado_id BIGINT NOT NULL,
    uc_id BIGINT NULL,
    tipo VARCHAR(40) NOT NULL,
    descricao VARCHAR(120) NULL,
    nome_arquivo VARCHAR(120) NOT NULL,
    formato VARCHAR(4) NOT NULL,
    tamanho BIGINT NOT NULL,
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    chave_objeto VARCHAR(200) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    enviado_em DATETIME(6) NOT NULL,
    enviado_por BIGINT NOT NULL,
    removido_em DATETIME(6) NULL,
    removido_por BIGINT NULL,
    versao BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT associado_documento_pk PRIMARY KEY (id),
    CONSTRAINT associado_documento_chave_uk UNIQUE (chave_objeto),
    CONSTRAINT associado_documento_tipo_ck CHECK (tipo IN (
        'IDENTIFICACAO', 'COMPROVANTE_ENDERECO', 'CONTRATO_SOCIAL', 'CARTAO_CNPJ', 'PROCURACAO',
        'CONTA_ENERGIA', 'COMPROVANTE_TITULARIDADE_UC', 'OUTRO')),
    CONSTRAINT associado_documento_formato_ck CHECK (formato IN ('PDF', 'JPG', 'PNG')),
    CONSTRAINT associado_documento_uc_ck
        CHECK (uc_id IS NULL OR tipo IN ('CONTA_ENERGIA', 'COMPROVANTE_TITULARIDADE_UC')),
    CONSTRAINT associado_documento_associado_fk FOREIGN KEY (associado_id) REFERENCES associado (id),
    CONSTRAINT associado_documento_uc_fk FOREIGN KEY (uc_id) REFERENCES unidade_consumidora (id),
    CONSTRAINT associado_documento_enviado_por_fk FOREIGN KEY (enviado_por) REFERENCES usuario (id),
    CONSTRAINT associado_documento_removido_por_fk FOREIGN KEY (removido_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX associado_documento_associado_ix ON associado_documento (associado_id, removido_em, enviado_em);
