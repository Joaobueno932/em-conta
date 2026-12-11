-- Regra de 11/12/2026: na locação a UC pode ter várias usinas vigentes (cada uma exclusiva do associado);
-- nos demais modelos, uma por vez. O banco passa a garantir só "um vínculo vigente por UC e usina";
-- a cardinalidade por modelo fica no cadastro de vínculos, com a linha da UC travada.
ALTER TABLE vinculo_uc_usina
    ADD COLUMN uc_usina_vigente VARCHAR(41) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (CASE WHEN fim IS NULL THEN CONCAT(uc_id, ':', usina_id) END) STORED,
    ADD CONSTRAINT vinculo_uc_usina_vigente_uk UNIQUE (uc_usina_vigente);
CREATE INDEX vinculo_uc_vigente_ix ON vinculo_uc_usina (uc_vigente);
ALTER TABLE vinculo_uc_usina DROP INDEX vinculo_uc_vigente_uk;
