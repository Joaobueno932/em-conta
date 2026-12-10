package br.com.emconta.acesso.usuarios;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Perfis atribuíveis. Nesta entrega existe apenas o perfil técnico de administrador. Os perfis de
 * negócio (comercial, atendimento, operação, financeiro, gestão) aguardam a matriz de permissões
 * aprovada.
 *
 * <p>As permissões de cada perfil são listadas explicitamente: uma permissão nova não é concedida a
 * nenhum perfil sem estar aqui. Perfis e permissões vivem no código, não no banco, então esta lista é
 * o equivalente controlado (versionado e revisado) de uma migration de concessão.
 */
public enum Perfil {
    ADMINISTRADOR(
            "Administrador",
            EnumSet.of(
                    Permissao.USUARIOS_CONSULTAR,
                    Permissao.USUARIOS_CONVIDAR,
                    Permissao.USUARIOS_EDITAR,
                    Permissao.USUARIOS_ATRIBUIR_PERFIS,
                    Permissao.USUARIOS_ALTERAR_SITUACAO,
                    Permissao.EQUIPE_CONSULTAR,
                    Permissao.ASSOCIADOS_CONSULTAR,
                    Permissao.ASSOCIADOS_CADASTRAR,
                    Permissao.ASSOCIADOS_EDITAR,
                    Permissao.ASSOCIADOS_CONSULTAR_HISTORICO,
                    Permissao.ASSOCIADOS_CONFIGURAR_CAMPOS,
                    Permissao.ASSOCIADOS_ANOTAR,
                    Permissao.ASSOCIADOS_CONSULTAR_DOCUMENTOS,
                    Permissao.ASSOCIADOS_ENVIAR_DOCUMENTOS,
                    Permissao.UCS_CONSULTAR,
                    Permissao.UCS_CADASTRAR,
                    Permissao.UCS_EDITAR,
                    Permissao.USINAS_CONSULTAR,
                    Permissao.USINAS_CADASTRAR,
                    Permissao.USINAS_EDITAR,
                    Permissao.USINAS_CONSULTAR_HISTORICO,
                    Permissao.INSTITUICOES_CONSULTAR,
                    Permissao.INSTITUICOES_CADASTRAR,
                    Permissao.INSTITUICOES_EDITAR,
                    Permissao.INSTITUICOES_ALTERAR_SITUACAO,
                    Permissao.VINCULOS_USINA_CONSULTAR,
                    Permissao.VINCULOS_USINA_CRIAR,
                    Permissao.VINCULOS_USINA_ENCERRAR,
                    Permissao.CONTRATOS_CONSULTAR,
                    Permissao.CONTRATOS_ENVIAR,
                    Permissao.CONTRATOS_CANCELAR,
                    Permissao.FUNIL_CONSULTAR,
                    Permissao.FUNIL_EDITAR,
                    Permissao.METAS_CONSULTAR,
                    Permissao.METAS_EDITAR,
                    Permissao.COMISSOES_CONSULTAR,
                    Permissao.COMISSOES_APROVAR,
                    Permissao.COMISSOES_PAGAR,
                    Permissao.COBRANCAS_CONSULTAR,
                    Permissao.COBRANCAS_EMITIR,
                    Permissao.PORTAL_GERENCIAR_ACESSOS,
                    Permissao.PORTAL_PUBLICAR_TERMOS,
                    Permissao.COBRANCAS_CANCELAR,
                    Permissao.COBRANCAS_DISPONIBILIZAR,
                    Permissao.COBRANCAS_GDASH_BAIXAR,
                    Permissao.PENDENCIAS_CONSULTAR,
                    Permissao.PENDENCIAS_TRATAR,
                    Permissao.FATURAS_CONCESSIONARIA_CONSULTAR,
                    Permissao.FATURAS_CONCESSIONARIA_IMPORTAR,
                    Permissao.FATURAS_CONCESSIONARIA_CONFERIR,
                    Permissao.ATENDIMENTO_CONSULTAR,
                    Permissao.ATENDIMENTO_ASSUMIR,
                    Permissao.ATENDIMENTO_RESPONDER,
                    Permissao.ATENDIMENTO_TRANSFERIR,
                    Permissao.ATENDIMENTO_ENCERRAR,
                    Permissao.ATENDIMENTO_VINCULAR_ASSOCIADO,
                    Permissao.ATENDIMENTO_REPROCESSAR,
                    Permissao.ATENDIMENTO_CLASSIFICAR,
                    Permissao.ATENDIMENTO_CONSULTAR_INDICADORES,
                    Permissao.SETORES_CADASTRAR,
                    Permissao.SETORES_EDITAR,
                    Permissao.SETORES_ALTERAR_SITUACAO,
                    Permissao.ETIQUETAS_CADASTRAR,
                    Permissao.ETIQUETAS_EDITAR,
                    Permissao.ETIQUETAS_ALTERAR_SITUACAO,
                    Permissao.TRIAGEM_CONFIGURAR,
                    Permissao.RESPOSTAS_RAPIDAS_CONSULTAR,
                    Permissao.ATENDIMENTO_GERENCIAR_RESPOSTAS,
                    Permissao.CONFIGURACOES_CONSULTAR,
                    Permissao.CONFIGURACOES_EDITAR,
                    Permissao.AUDITORIA_CONSULTAR,
                    Permissao.DOCUMENTOS_CONSULTAR,
                    Permissao.DOCUMENTOS_EDITAR,
                    Permissao.DOCUMENTOS_DISPONIBILIZAR));

    private final String nome;
    private final Set<Permissao> permissoes;

    Perfil(String nome, Set<Permissao> permissoes) {
        this.nome = nome;
        this.permissoes = Collections.unmodifiableSet(permissoes);
    }

    public String nome() {
        return nome;
    }

    public Set<Permissao> permissoes() {
        return permissoes;
    }
}
