package br.com.emconta.acesso.usuarios;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demonstração local (1/8): usuários de teste, um por perfil, ativos e com a senha de teste do profile local. Só com
 * o profile {@code local} e {@code emconta.demo.habilitado=true}. Quem já existe fica como está (rodar de novo não
 * duplica nem troca senha).
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(10)
class DemoUsuariosLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUsuariosLocal.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String senha;
    private final String dominio;

    DemoUsuariosLocal(
            UsuarioRepository usuarios,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${emconta.demo.senha}") String senha,
            @Value("${emconta.demo.dominio}") String dominio) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.senha = senha;
        this.dominio = dominio;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, Perfil> pessoas = new LinkedHashMap<>();
        pessoas.put("Administradora Demo|admin", Perfil.ADMINISTRADOR);
        pessoas.put("Financeiro Demo|financeiro", Perfil.FINANCEIRO);
        pessoas.put("Vendas Demo|vendas", Perfil.VENDAS);
        pessoas.put("Gestão de Créditos Demo|creditos", Perfil.GESTAO_CREDITOS);
        PoliticaSenha.validar(senha);
        int criados = 0;
        for (var p : pessoas.entrySet()) {
            String[] partes = p.getKey().split("\\|");
            String email = Emails.normalizar(partes[1] + "@" + dominio);
            if (usuarios.findByEmail(email).isPresent()) {
                continue;
            }
            usuarios.saveAndFlush(Usuario.ativo(
                    Usuario.validarNome(partes[0]),
                    email,
                    passwordEncoder.encode(senha),
                    Set.of(p.getValue()),
                    clock.instant()));
            criados++;
        }
        log.info("Demonstração local: {} usuários de teste criados", criados);
    }
}
