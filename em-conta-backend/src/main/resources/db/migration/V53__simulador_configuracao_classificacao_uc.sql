-- Simulador de economia, etapa 1 (plano aprovado em 15/12/2026): configuração do simulador em Configurações e
-- tarifa da cobrança tirada dela (fonte única), pela classificação tarifária da UC.

-- ------------------------------------------------------------------ configuração do simulador, versionada
-- Cada alteração grava uma versão nova, inteira (as anteriores ficam como estavam), com a data de início da vigência.
-- Numa data vale a versão de maior vigente_desde até ela (empate: a de maior número): o simulador usa a de hoje e a
-- cobrança, a da competência. O conteúdo é o JSON do simulador original, guardado como texto (a coluna JSON do MySQL
-- reescreve os números e muda o último dígito). A versão 1 traz os valores da planilha, vigentes desde 08/04/2026.
CREATE TABLE configuracao_simulador (
    versao INT NOT NULL,
    vigente_desde DATE NOT NULL,
    conteudo LONGTEXT NOT NULL,
    criada_em DATETIME(6) NOT NULL,
    criada_por BIGINT NULL,
    justificativa VARCHAR(500) NOT NULL,
    CONSTRAINT configuracao_simulador_pk PRIMARY KEY (versao),
    CONSTRAINT configuracao_simulador_json_ck CHECK (json_valid(conteudo)),
    CONSTRAINT configuracao_simulador_autor_fk FOREIGN KEY (criada_por) REFERENCES usuario (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO configuracao_simulador (versao, vigente_desde, conteudo, criada_em, criada_por, justificativa)
VALUES (1, '2026-04-08', '{
  "vigenciaTarifas": "2026-04-08",
  "impostos": {"icms": 0.17, "pis": 0.0165, "cofins": 0.076, "pisCofinsDemanda": 0.0608},
  "tarifas": {
    "baixaTensao": {"semImposto": 0.9866, "pisCofins": 0.0925},
    "baixaTensaoB4": {"semImposto": 0.7204, "pisCofins": 0.0925},
    "foraPonta": {"semImposto": 0.48504, "pisCofins": 0},
    "ponta": {"semImposto": 2.38151, "pisCofins": 0},
    "demanda": {"semImposto": 35.79}
  },
  "bandeiras": {"VERDE": 0, "AMARELA": 0.01885, "VERMELHA_P1": 0.04463, "VERMELHA_P2": 0.07877},
  "cosipResidencial": [
    {"minimo": 0, "maximo": 100, "valor": 0},
    {"minimo": 101, "maximo": 150, "valor": 27.627396297284537},
    {"minimo": 151, "maximo": 200, "valor": 30.69710699698282},
    {"minimo": 201, "maximo": 250, "valor": 42.97594979577595},
    {"minimo": 251, "maximo": 300, "valor": 46.04566049547423},
    {"minimo": 301, "maximo": 400, "valor": 49.115371195172514},
    {"minimo": 401, "maximo": 500, "valor": 55.254792594569075},
    {"minimo": 501, "maximo": 600, "valor": 58.32450329426736},
    {"minimo": 601, "maximo": 700, "valor": 61.39421399396564},
    {"minimo": 701, "maximo": 800, "valor": 64.46392469366391},
    {"minimo": 801, "maximo": 900, "valor": 70.60334609306048},
    {"minimo": 901, "maximo": 1000, "valor": 76.74276749245705},
    {"minimo": 1001, "maximo": 1500, "valor": 82.88218889185362},
    {"minimo": 1500, "maximo": 99999, "valor": 92.09}
  ],
  "cosipDemais": [
    {"minimo": 0, "maximo": 100, "valor": 3.07},
    {"minimo": 101, "maximo": 150, "valor": 58.32},
    {"minimo": 151, "maximo": 200, "valor": 85.9518995915519},
    {"minimo": 201, "maximo": 400, "valor": 138.13698148642268},
    {"minimo": 401, "maximo": 600, "valor": 159.62495638431068},
    {"minimo": 601, "maximo": 800, "valor": 174.97350988280206},
    {"minimo": 801, "maximo": 1000, "valor": 190.32206338129348},
    {"minimo": 1001, "maximo": 1500, "valor": 208.7403275794832},
    {"minimo": 1501, "maximo": 5000, "valor": 300.83164857043164},
    {"minimo": 5001, "maximo": 99999, "valor": 362.22586256439723}
  ],
  "consumoMinimo": {"MONOFASICO": 30, "BIFASICO": 50, "TRIFASICO": 100, "MEDIA_TENSAO": 0},
  "usina": {"capacidadeReferenciaKwhMes": 24000, "potenciaReferenciaKwp": 198},
  "projecao": {"reajusteAnual": 1.05, "anos": 5},
  "descontoPadrao": 0.2,
  "validadePropostaDias": 30,
  "institucional": {
    "nomeEmpresa": "Em Conta Energia Renovável — Associação",
    "distribuidora": "Energisa MS",
    "whatsapp": "(67) 99731-4368",
    "whatsappLink": "https://wa.me/5567997314368",
    "site": "sistema.fiems.com.br/agentes-energia"
  },
  "observacoesProposta": [
    "Valores estimados com base na tarifa vigente e taxas da concessionária.",
    "Esta simulação apresenta uma estimativa de economia com base no consumo médio da unidade.",
    "Os valores podem variar conforme o consumo real de energia compensada."
  ]
}', UTC_TIMESTAMP(6), NULL, 'Valores da planilha do simulador de economia (versão inicial).');

ALTER TABLE auditoria_configuracao DROP CHECK auditoria_configuracao_area_ck;
ALTER TABLE auditoria_configuracao
    ADD CONSTRAINT auditoria_configuracao_area_ck CHECK (area IN ('EMPRESA', 'PARAMETROS', 'FERIADOS', 'SIMULADOR'));

INSERT INTO auditoria_configuracao (ocorrido_em, autor_id, area, acao, referencia, campo, antes, depois, justificativa)
VALUES (UTC_TIMESTAMP(6), NULL, 'SIMULADOR', 'VALOR_INICIAL', 'VERSAO_1', NULL, NULL, NULL,
        'Valores da planilha do simulador de economia (versão inicial).');

-- ------------------------------------------------------------------ classificação tarifária da UC
-- Vazia nas UCs já cadastradas: a emissão da cobrança fica impedida até alguém informar (tela da UC, lote por
-- planilha ou fatura lida que traga a classificação).
ALTER TABLE unidade_consumidora
    ADD COLUMN classificacao_tarifaria VARCHAR(2) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD CONSTRAINT uc_classificacao_tarifaria_ck CHECK (classificacao_tarifaria IN ('B1', 'B2', 'B3', 'B4', 'MT'));

-- Lote de classificação por planilha, registrado como as outras importações.
ALTER TABLE importacao_gdash DROP CHECK importacao_gdash_tipo_ck;
ALTER TABLE importacao_gdash
    ADD CONSTRAINT importacao_gdash_tipo_ck CHECK (tipo IN ('GDASH', 'MODELO_COMERCIAL', 'CLASSIFICACAO_UC'));

-- Fatura lida com classificação diferente da UC: abre pendência, nunca sobrescreve.
ALTER TABLE pendencia DROP CHECK pendencia_regra_ck;
ALTER TABLE pendencia
    ADD CONSTRAINT pendencia_regra_ck CHECK (
        (origem = 'MANUAL' AND regra IS NULL)
        OR (origem = 'AUTOMATICA' AND regra IN ('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO',
                                                'REVISAO_COBRANCA', 'DADOS_PAGADOR', 'ALTERACAO_CLIENTE',
                                                'SEM_VENDEDOR', 'DESCADASTRAR', 'RETIRAR_PROTESTO_NEGATIVACAO',
                                                'CLASSIFICACAO_DIVERGENTE')));

-- ------------------------------------------------------------------ cobrança: tarifa da configuração do simulador
-- As cobranças novas usam a tarifa sem tributos da configuração vigente (origem SIMULADOR) e guardam a versão e a
-- classificação usadas. A tarifa lida da fatura fica só como referência. As já emitidas não mudam.
ALTER TABLE cobranca DROP CHECK cobranca_tarifa_origem_ck;
ALTER TABLE cobranca
    ADD CONSTRAINT cobranca_tarifa_origem_ck CHECK (tarifa_origem IN ('FATURA', 'INFORMADA', 'SIMULADOR')),
    ADD COLUMN configuracao_simulador_versao INT NULL,
    ADD COLUMN classificacao_tarifaria VARCHAR(2) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN tarifa_fatura_kwh DECIMAL(10, 6) NULL,
    ADD CONSTRAINT cobranca_configuracao_simulador_fk FOREIGN KEY (configuracao_simulador_versao)
        REFERENCES configuracao_simulador (versao);
