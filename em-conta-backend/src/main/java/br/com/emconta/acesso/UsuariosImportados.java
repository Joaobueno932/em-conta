package br.com.emconta.acesso;

import br.com.emconta.acesso.auditoria.Auditoria;
import br.com.emconta.acesso.auditoria.TipoEvento;
import br.com.emconta.acesso.usuarios.Emails;
import br.com.emconta.acesso.usuarios.Usuario;
import br.com.emconta.acesso.usuarios.UsuarioRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuários criados por importação (vendedores do GDASH): situação CONVIDADO, sem senha, sem perfil e sem convite
 * enviado — não entram no sistema até alguém reenviar o convite pela tela de usuários e a pessoa aceitar. Identificados
 * pelo e-mail: se já existe, é reaproveitado.
 */
@Component
public class UsuariosImportados {

    public record Resultado(long id, boolean criado) {}

    private final UsuarioRepository usuarios;
    private final Auditoria auditoria;
    private final Clock clock;

    UsuariosImportados(UsuarioRepository usuarios, Auditoria auditoria, Clock clock) {
        this.usuarios = usuarios;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Usuário com o e-mail, se existe. */
    @Transactional(readOnly = true)
    public Optional<Long> porEmail(String email) {
        return usuarios.findByEmail(Emails.normalizar(email)).map(Usuario::getId);
    }

    /**
     * Garante o usuário do e-mail. Novo: CONVIDADO, sem perfil e sem convite enviado. E-mail ou nome inválidos lançam
     * exceção (vai para o relatório da importação).
     */
    @Transactional
    public Resultado garantir(long autor, String nome, String email) {
        String normalizado = Emails.normalizar(email);
        Optional<Usuario> existente = usuarios.findByEmail(normalizado);
        if (existente.isPresent()) {
            return new Resultado(existente.get().getId(), false);
        }
        Usuario usuario = usuarios.saveAndFlush(
                Usuario.convidar(Usuario.validarNome(nome), normalizado, Set.of(), clock.instant()));
        auditoria.registrar(TipoEvento.CONVITE_CRIADO, autor, usuario.getId(), null, "importacao=GDASH; perfis=[]");
        return new Resultado(usuario.getId(), true);
    }
}
