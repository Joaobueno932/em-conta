package br.com.emconta.associados;

import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * API pública para a importação de clientes do GDASH. Passa pelo cadastro do sistema (validações de documento,
 * contatos, endereço, histórico e pendências) e grava os campos que só a importação preenche. Idempotente pelo id do
 * GDASH: rodar de novo atualiza, nunca duplica.
 */
public interface ImportacaoAssociados {

    record Contato(String nome, String email, String telefone) {}

    record Endereco(
            String cep, String logradouro, String numero, String complemento, String bairro, String cidade, String uf) {

        public boolean completo() {
            return cep != null
                    && logradouro != null
                    && numero != null
                    && bairro != null
                    && cidade != null
                    && uf != null;
        }
    }

    /** Dados pessoais (só PF): valores já convertidos para os nomes dos enums do cadastro, ou nulos. */
    record DadosPessoais(
            LocalDate nascimento, String genero, String estadoCivil, String nacionalidade, String naturalidade) {}

    /**
     * UC da planilha. {@code classificacao} vem da coluna de classificação, quando a planilha tiver uma (a exportação
     * atual do GDASH não tem): preenche a UC sem classificação e nunca substitui a já informada.
     */
    record Uc(
            String numero,
            String numeroInstalacao,
            BigDecimal consumoMedioKwh,
            String tipoLigacao,
            ClassificacaoTarifaria classificacao) {}

    record Cliente(
            String gdashId,
            String tipo,
            String documento,
            String nome,
            List<Contato> contatos,
            Endereco endereco,
            DadosPessoais dadosPessoais,
            String origem,
            String origemDetalhe,
            SituacaoAssociado situacao,
            String situacaoGdash,
            boolean descadastrar,
            BigDecimal descontoPercentual,
            Long instituicaoId,
            Set<MarcaNegativacao> negativacao,
            LocalDate negativadoEm,
            String motivoSaida,
            LocalDate saidaAssinadaEm,
            String representanteNome,
            String representanteCpf,
            LocalDate captadoEm,
            LocalDate assinadoEm,
            LocalDate ativadoEm,
            String emailConcessionaria,
            BigDecimal valorFaturaLocacao,
            ModeloComercial modeloComercial,
            Long vendedorId,
            List<String> tags,
            String aditivo,
            Uc uc) {}

    enum Acao {
        CRIADO,
        ATUALIZADO,
        SEM_MUDANCA
    }

    /** {@code avisos}: o que entrou com ressalva (contato inválido descartado, UC de outro associado...). */
    record Resultado(Acao acao, long associadoId, Long ucId, List<String> avisos) {}

    /** Recusa do cliente inteiro (documento de outro cadastro, dado obrigatório inválido): vai para o relatório. */
    class Recusa extends RuntimeException {
        public Recusa(String mensagem) {
            super(mensagem);
        }
    }

    Resultado importar(long autor, Cliente cliente);

    /** Associado importado com o id do GDASH (para ligar as cobranças). */
    Optional<Long> associadoPorGdash(String gdashId);

    /** UCs do associado: id, número e nº da instalação (para resolver a UC das cobranças). */
    List<UcResumo> ucs(long associadoId);

    record UcResumo(long id, String numero, String numeroInstalacao) {}

    /** Associado pelo CPF/CNPJ (só dígitos), para o lote de modelo comercial. */
    Optional<Long> associadoPorDocumento(String documento);

    /**
     * Define o modelo comercial (lote por planilha), com histórico; nada muda se já é o mesmo. Locação exige usinas
     * exclusivas.
     *
     * @return true se mudou
     */
    boolean definirModeloComercial(long autor, long associadoId, ModeloComercial modelo);
}
