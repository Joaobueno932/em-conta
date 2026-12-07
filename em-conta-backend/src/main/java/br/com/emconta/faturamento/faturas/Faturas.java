package br.com.emconta.faturamento.faturas;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** Tipos das faturas da concessionária e das suas importações, compartilhados por escrita e consulta. */
public final class Faturas {

    private Faturas() {}

    /** Situação da importação. As duas primeiras são "em aberto": aguardam uma decisão do operador. */
    public enum Situacao {
        AGUARDANDO_CONFERENCIA,
        /** Já existe fatura da mesma UC e competência; a existente é preservada até a revisão. */
        EM_CONFLITO,
        CONFIRMADA,
        DESCARTADA;

        boolean emAberto() {
            return this == AGUARDANDO_CONFERENCIA || this == EM_CONFLITO;
        }
    }

    /**
     * Conferência da UC pelo campo "Número da UC" da fatura. Um número que apareça em outro trecho do
     * documento não conta. Só {@code ENCONTRADA} permite registrar a fatura.
     */
    public enum UcNoDocumento {
        /** O campo traz o número da UC selecionada. */
        ENCONTRADA,
        /** O campo traz outro número: a fatura é de outra UC. */
        NAO_ENCONTRADA,
        /** O campo não foi lido com segurança (layout não reconhecido, campo ausente ou fora do formato). */
        NAO_IDENTIFICADA
    }

    /** Layout com que o documento foi lido. */
    public enum Leitura {
        /** Layout não reconhecido: nenhum campo extraído e a UC não pode ser conferida pelo campo. */
        LAYOUT_NAO_HOMOLOGADO,
        /** DANF3E da Energisa MS ({@link LayoutEnergisaMs}), comprovado com exemplo real. */
        ENERGISA_MS_DANF3E
    }

    /** Origem de cada campo da fatura registrada. */
    public enum Origem {
        EXTRAIDO,
        /** Extraído e alterado (ou apagado) na conferência; o valor extraído fica na importação. */
        CORRIGIDO,
        INFORMADO,
        NAO_IDENTIFICADO
    }

    public enum TipoEvento {
        IMPORTADA,
        /** O mesmo arquivo foi enviado de novo para a importação em aberto; nada foi duplicado. */
        ARQUIVO_REENVIADO,
        /** O campo da UC não foi lido; o operador informou a UC impressa e ela corresponde à selecionada. */
        UC_IDENTIFICADA_MANUALMENTE,
        CONFLITO_DETECTADO,
        FATURA_REGISTRADA,
        DESCARTADA,
        /** O original foi lido de novo (mesmo arquivo); os dados extraídos e a conferência da UC foram refeitos. */
        REPROCESSADA,
        /** A importação em conflito virou a nova versão (segunda via) da fatura da UC e competência. */
        SEGUNDA_VIA_REGISTRADA
    }

    /** Como a fatura entrou: pela importação de um arquivo ou digitada pelo operador. */
    public enum OrigemRegistro {
        ARQUIVO,
        MANUAL
    }

    /** Conferência separada do processamento (decisão provisória de 06/12/2026). */
    public enum Conferencia {
        PENDENTE,
        CONFERIDA
    }

    public enum TipoEventoFatura {
        REGISTRADA,
        INSERIDA_MANUALMENTE,
        SEGUNDA_VIA_REGISTRADA,
        SUBSTITUIDA,
        CONFERIDA
    }

    public record EventoFatura(TipoEventoFatura tipo, Instant ocorridoEm, long autorId) {}

    /**
     * Fatura registrada. {@code versaoDocumento} conta as vias da mesma UC e competência (1 = primeira);
     * só uma é {@code vigente}. Manual não tem importação nem arquivo.
     */
    public record Fatura(
            long id,
            long ucId,
            long associadoId,
            OrigemRegistro origemRegistro,
            int versaoDocumento,
            boolean vigente,
            Long substituidaPor,
            Conferencia conferencia,
            Instant conferidaEm,
            Long conferidaPor,
            long versao,
            YearMonth competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,
            BigDecimal tarifaKwh,
            Map<String, Origem> origem,
            Long importacaoId,
            String nomeArquivo,
            Instant registradaEm,
            long registradaPor) {

        public String identificador() {
            return Faturas.identificador(id, competencia);
        }

        public DadosFatura dados() {
            return new DadosFatura(
                    competencia,
                    valorConta,
                    vencimento,
                    leituraInicio,
                    leituraFim,
                    consumoKwh,
                    energiaCompensadaKwh,
                    tarifaKwh);
        }
    }

    /** {@code FAT-AAMM-NNNN}: competência e id, como os demais códigos derivados do id. */
    public static String identificador(long id, YearMonth competencia) {
        return "FAT-%02d%02d-%04d".formatted(competencia.getYear() % 100, competencia.getMonthValue(), id);
    }

    public record ImportacaoResumo(
            long id,
            Situacao situacao,
            String nomeArquivo,
            long tamanho,
            int paginas,
            UcNoDocumento ucNoDocumento,
            boolean ucInformadaManualmente,
            Long faturaId,
            Long faturaConflitoId,
            Instant criadoEm,
            long criadoPor) {}

    public record Divergencia(String campo, String existente, String importado) {}

    /** UC informada pelo operador (como impressa na fatura), por quem e quando. */
    public record IdentificacaoUc(String ucInformada, long informadaPor, Instant informadaEm) {}

    public record Evento(TipoEvento tipo, Instant ocorridoEm, long autorId) {}

    public record Importacao(
            ImportacaoResumo resumo,
            long versao,
            Leitura leitura,
            String ucDocumento,
            IdentificacaoUc identificacaoUc,
            DadosFatura extraidos,
            Map<String, String> pendencias,
            DadosFatura conferidos,
            List<Divergencia> divergencias,
            String motivoDescarte,
            Instant encerradoEm,
            Long encerradoPor,
            List<Evento> eventos) {}
}
