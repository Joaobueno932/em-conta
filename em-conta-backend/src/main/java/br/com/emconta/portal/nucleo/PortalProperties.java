package br.com.emconta.portal.nucleo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração da API do cliente ({@code emconta.cliente}). A chave do JWT vem só do ambiente
 * ({@code EMCONTA_CLIENTE_JWT_CHAVE}, pelo {@code .env}) e não tem valor padrão: sem ela a aplicação não sobe.
 * Na troca, a chave antiga vai para {@code EMCONTA_CLIENTE_JWT_CHAVE_ANTERIOR} e continua aceita na validação até
 * ser retirada (os tokens de acesso duram poucos minutos).
 */
@Validated
@ConfigurationProperties("emconta.cliente")
public record PortalProperties(
        @NotBlank(message = "defina EMCONTA_CLIENTE_JWT_CHAVE (pelo menos 32 caracteres) no ambiente") @Size(min = 32)
        String jwtChave,

        String jwtChaveAnterior,
        @DefaultValue("10m") Duration acessoValidade,
        @DefaultValue("30d") Duration refreshValidade,
        @DefaultValue("10m") Duration codigoValidade,
        @DefaultValue("3") int codigoTentativas,
        @DefaultValue("7d") Duration conviteValidade,
        @DefaultValue("30m") Duration cadastroValidade,
        /** Endereço do app/portal usado no link do convite; vazio usa o da API interna. */
        String urlPublica,
        @DefaultValue Requisicoes requisicoes) {

    /** Limite de requisições por conta (autenticadas) e por IP (todas), por minuto. */
    public record Requisicoes(
            @DefaultValue("120") int porConta,
            @DefaultValue("300") int porIp) {}
}
