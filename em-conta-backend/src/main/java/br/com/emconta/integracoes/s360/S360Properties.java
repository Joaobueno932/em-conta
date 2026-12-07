package br.com.emconta.integracoes.s360;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração da Solução 360 (Devex). Valores vêm de variáveis de ambiente ou arquivo local ignorado pelo Git;
 * nada fica no repositório. Com {@code provedor = REAL}, a aplicação não sobe sem todos os obrigatórios (a
 * mensagem lista os nomes, nunca os valores).
 *
 * @param provedor {@code FALSO} (padrão: adaptador em memória) ou {@code REAL}
 * @param url URL base da Solução 360 (homologação ou produção, a fornecer pela Devex)
 * @param tenant identificador do cliente, enviado no cabeçalho {@code tenant} de toda chamada
 * @param email e-mail do usuário de serviço
 * @param telefone telefone do usuário de serviço ({@code phoneNumber} do login)
 * @param senha senha do usuário de serviço (nunca vai para log)
 * @param empresaId empresa do título (id a confirmar com a Devex, como os demais abaixo)
 * @param unidadeNegocioId unidade de negócio do título
 * @param tipoTituloId tipo de título
 * @param servicoFinanceiroId serviço financeiro
 * @param formaPagamentoId forma de pagamento (boleto)
 * @param contaCorrenteId conta corrente de recebimento
 * @param convenioCobrancaId convênio de cobrança (juros, multa e desconto ficam nele, decisão provisória)
 * @param produtoId produto do item do título
 * @param unidadeId unidade de medida do item
 * @param centroId centro (de custo/resultado) do item
 * @param contaContabilId conta contábil do item
 * @param contaOrcamentariaId conta orçamentária do item
 */
@ConfigurationProperties("emconta.s360")
public record S360Properties(
        @DefaultValue("FALSO") String provedor,
        URI url,
        String tenant,
        String email,
        String telefone,
        String senha,
        String empresaId,
        String unidadeNegocioId,
        String tipoTituloId,
        String servicoFinanceiroId,
        String formaPagamentoId,
        String contaCorrenteId,
        String convenioCobrancaId,
        String produtoId,
        String unidadeId,
        String centroId,
        String contaContabilId,
        String contaOrcamentariaId,
        @DefaultValue("5s") Duration timeoutConexao,
        @DefaultValue("20s") Duration timeoutResposta) {

    /** Nomes (não valores) dos obrigatórios que faltam para o provedor real. */
    public List<String> faltando() {
        Map<String, Object> obrigatorios = new LinkedHashMap<>();
        obrigatorios.put("url", url);
        obrigatorios.put("tenant", tenant);
        obrigatorios.put("email", email);
        obrigatorios.put("telefone", telefone);
        obrigatorios.put("senha", senha);
        obrigatorios.put("empresa-id", empresaId);
        obrigatorios.put("unidade-negocio-id", unidadeNegocioId);
        obrigatorios.put("tipo-titulo-id", tipoTituloId);
        obrigatorios.put("servico-financeiro-id", servicoFinanceiroId);
        obrigatorios.put("forma-pagamento-id", formaPagamentoId);
        obrigatorios.put("conta-corrente-id", contaCorrenteId);
        obrigatorios.put("convenio-cobranca-id", convenioCobrancaId);
        obrigatorios.put("produto-id", produtoId);
        obrigatorios.put("unidade-id", unidadeId);
        obrigatorios.put("centro-id", centroId);
        obrigatorios.put("conta-contabil-id", contaContabilId);
        obrigatorios.put("conta-orcamentaria-id", contaOrcamentariaId);
        List<String> faltando = new ArrayList<>();
        obrigatorios.forEach((nome, valor) -> {
            if (valor == null || valor.toString().isBlank()) {
                faltando.add("emconta.s360." + nome);
            }
        });
        return faltando;
    }

    /** Sem a senha e o e-mail: seguro para {@code toString} acidental em log. */
    @Override
    public String toString() {
        return "S360Properties[provedor=" + provedor + ", url=" + url + "]";
    }
}
