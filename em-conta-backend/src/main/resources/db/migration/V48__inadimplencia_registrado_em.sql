-- Quando o evento do caso foi registrado no sistema (auditoria). ocorrido_em guarda o momento informado,
-- que no contato pode ser anterior ao registro. Eventos já gravados: o registro é o próprio ocorrido_em.
ALTER TABLE inad_evento ADD COLUMN registrado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
UPDATE inad_evento SET registrado_em = ocorrido_em;
