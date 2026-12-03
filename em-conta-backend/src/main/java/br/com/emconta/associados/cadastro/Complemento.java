package br.com.emconta.associados.cadastro;

import java.time.LocalDate;

/**
 * Complemento cadastral informado no cadastro e na edição do associado, antes da validação. Todos os
 * campos são opcionais enquanto o DP-01 não define os obrigatórios; os dados pessoais só se aplicam a PF.
 */
public record Complemento(
        String numeroCliente,
        OrigemContato origem,
        Concessionaria concessionaria,
        Endereco endereco,
        DadosPessoais dadosPessoais,
        Comunicacao comunicacao) {

    public static final Complemento VAZIO = new Complemento(null, null, null, null, null, null);

    /** Endereço da sede (PJ) ou residencial (PF). */
    public record Endereco(
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf) {}

    /** Somente PF (NA-02). Dados sensíveis: ficam fora da listagem e do histórico com valores. */
    public record DadosPessoais(
            LocalDate nascimento,
            Genero genero,
            EstadoCivil estadoCivil,
            Nacionalidade nacionalidade,
            String naturalidade) {}

    /** Preferências de comunicação (AD-07). Só registram a escolha; o envio depende de outros módulos. */
    public record Comunicacao(boolean relatorioEmail, boolean relatorioWhatsapp, boolean acessoPortal) {}
}
