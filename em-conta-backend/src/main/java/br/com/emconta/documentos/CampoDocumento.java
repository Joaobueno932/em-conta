package br.com.emconta.documentos;

import java.util.Arrays;
import java.util.Optional;

/**
 * Catálogo dos campos dinâmicos dos modelos ({@code {{chave}}} no texto). Fica no código: a geração de documentos
 * saberá preencher cada um a partir da origem indicada. O exemplo serve só à prévia (dados fictícios, mascarados).
 * Os campos do grupo de UCs só aparecem na tabela repetível de UCs.
 */
public enum CampoDocumento {
    NOME("nome", "Nome / razão social", "Cadastro da pessoa contratante", Grupo.PESSOA, "Larissa Moreira Santos"),
    DOCUMENTO("documento", "CPF / CNPJ", "Cadastro da pessoa contratante", Grupo.PESSOA, "***.***.448-**"),
    TELEFONE("telefone", "Telefone (WhatsApp)", "Contatos", Grupo.PESSOA, "(67) 9****-7731"),
    EMAIL("email", "E-mail", "Contatos", Grupo.PESSOA, "lar***@email.com"),
    REPRESENTANTE("representante", "Representante legal", "Cadastro PJ", Grupo.PESSOA, "—"),
    ENDERECO(
            "endereco",
            "Endereço completo",
            "Endereço do cadastro",
            Grupo.ENDERECO,
            "Rua das Acácias, 120 · Campo Grande/MS"),
    CEP("cep", "CEP", "Endereço do cadastro", Grupo.ENDERECO, "79000-000"),
    CIDADE("cidade", "Cidade / UF", "Endereço do cadastro", Grupo.ENDERECO, "Campo Grande/MS"),
    UC_NUMERO("uc_numero", "Número da UC", "UC", Grupo.UCS, "6***8840"),
    UC_ENDERECO("uc_endereco", "Endereço da UC", "UC", Grupo.UCS, "Rua das Acácias, 120 · Campo Grande/MS"),
    UC_CONSUMO("uc_consumo", "Consumo médio", "Fatura da concessionária", Grupo.UCS, "410 kWh"),
    DESCONTO("desconto", "Percentual de desconto", "Proposta aceita", Grupo.CONDICOES, "15%"),
    VALOR_PREVISTO("valor_previsto", "Valor previsto a pagar", "Simulação da proposta", Grupo.CONDICOES, "R$ 196,30"),
    VENCIMENTO("vencimento", "Dia de vencimento preferencial", "Proposta aceita", Grupo.CONDICOES, "10"),
    PROPOSTA("proposta", "Proposta aceita (nº e versão)", "Funil de vendas", Grupo.CONDICOES, "PC-2026-0412 v2"),
    CONTRATADA(
            "contratada",
            "Razão social da contratada",
            "Configuração da empresa",
            Grupo.CONTRATO,
            "Em Conta — Energia Renovável"),
    CNPJ_CONTRATADA(
            "cnpj_contratada", "CNPJ da contratada", "Configuração da empresa", Grupo.CONTRATO, "**.***.***/0001-**"),
    CONTRATO_NUMERO("contrato_numero", "Número do contrato", "Gerado na emissão", Grupo.CONTRATO, "CT-2026-0188"),
    TOTAL_VENCIDO("total_vencido", "Total vencido", "Caso de inadimplência", Grupo.INADIMPLENCIA, "R$ 412,80"),
    VENCIMENTO_MAIS_ANTIGO(
            "vencimento_mais_antigo",
            "Vencimento mais antigo em aberto",
            "Caso de inadimplência",
            Grupo.INADIMPLENCIA,
            "10/09/2026"),
    DIAS_ATRASO("dias_atraso", "Dias em atraso (D+n)", "Caso de inadimplência", Grupo.INADIMPLENCIA, "62"),
    COBRANCAS_VENCIDAS(
            "cobrancas_vencidas",
            "Quantidade de cobranças vencidas",
            "Caso de inadimplência",
            Grupo.INADIMPLENCIA,
            "2");

    public enum Grupo {
        PESSOA("Pessoa contratante"),
        ENDERECO("Endereço"),
        UCS("Unidades consumidoras"),
        CONDICOES("Condições comerciais aprovadas"),
        CONTRATO("Dados do contrato"),
        INADIMPLENCIA("Inadimplência (avisos por e-mail)");

        private final String rotulo;

        Grupo(String rotulo) {
            this.rotulo = rotulo;
        }

        public String rotulo() {
            return rotulo;
        }
    }

    private final String chave;
    private final String rotulo;
    private final String origem;
    private final Grupo grupo;
    private final String exemplo;

    CampoDocumento(String chave, String rotulo, String origem, Grupo grupo, String exemplo) {
        this.chave = chave;
        this.rotulo = rotulo;
        this.origem = origem;
        this.grupo = grupo;
        this.exemplo = exemplo;
    }

    public String chave() {
        return chave;
    }

    public String rotulo() {
        return rotulo;
    }

    public String origem() {
        return origem;
    }

    public Grupo grupo() {
        return grupo;
    }

    public String exemplo() {
        return exemplo;
    }

    public static Optional<CampoDocumento> porChave(String chave) {
        return Arrays.stream(values()).filter(c -> c.chave.equals(chave)).findFirst();
    }
}
