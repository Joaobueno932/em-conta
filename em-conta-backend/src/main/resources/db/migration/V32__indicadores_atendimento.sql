-- Indicadores do Dashboard do atendimento: calculados das tabelas atd_*, sem tabela própria. Os índices abaixo
-- servem às consultas da primeira atribuição (eventos por atendimento e tipo) e dos encerrados por período.

CREATE INDEX atd_evento_atendimento_tipo_ix ON atd_evento (atendimento_id, tipo, ocorrido_em);
CREATE INDEX atd_atendimento_encerrado_ix ON atd_atendimento (situacao, encerrado_em);
