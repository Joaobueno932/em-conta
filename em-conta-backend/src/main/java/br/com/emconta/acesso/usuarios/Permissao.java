package br.com.emconta.acesso.usuarios;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * Permissões por ação e recurso ({@code recurso:acao}). Somente as operações implementadas têm
 * permissão; permissões de módulos de negócio serão criadas junto com eles.
 */
public enum Permissao {
    USUARIOS_CONSULTAR("usuarios:consultar"),
    USUARIOS_CONVIDAR("usuarios:convidar"),
    USUARIOS_EDITAR("usuarios:editar"),
    USUARIOS_ATRIBUIR_PERFIS("usuarios:atribuir-perfis"),
    USUARIOS_ALTERAR_SITUACAO("usuarios:alterar-situacao"),
    /** Nomes e perfis dos usuários ativos, para atribuir a associados e mencionar em notas (sem e-mail). */
    EQUIPE_CONSULTAR("equipe:consultar"),
    ASSOCIADOS_CONSULTAR("associados:consultar"),
    ASSOCIADOS_CADASTRAR("associados:cadastrar"),
    /** Dados cadastrais e contatos. */
    ASSOCIADOS_EDITAR("associados:editar"),
    ASSOCIADOS_CONSULTAR_HISTORICO("associados:consultar-historico"),
    /** Catálogo de campos personalizados do cadastro: criar, editar, ativar, desativar e excluir. */
    ASSOCIADOS_CONFIGURAR_CAMPOS("associados:configurar-campos"),
    /** Registrar notas na linha do tempo do associado, com menções (a leitura acompanha o histórico). */
    ASSOCIADOS_ANOTAR("associados:anotar"),
    /** Lista e conteúdo dos documentos do associado. */
    ASSOCIADOS_CONSULTAR_DOCUMENTOS("associados:consultar-documentos"),
    /** Enviar e remover documentos do associado. */
    ASSOCIADOS_ENVIAR_DOCUMENTOS("associados:enviar-documentos"),
    UCS_CONSULTAR("ucs:consultar"),
    UCS_CADASTRAR("ucs:cadastrar"),
    UCS_EDITAR("ucs:editar"),
    /** Usinas e fazendas. */
    USINAS_CONSULTAR("usinas:consultar"),
    USINAS_CADASTRAR("usinas:cadastrar"),
    USINAS_EDITAR("usinas:editar"),
    /** Histórico de usinas, fazendas e instituições, inclusive dos vínculos. */
    USINAS_CONSULTAR_HISTORICO("usinas:consultar-historico"),
    /** Instituições (investidores donos das fazendas): consultar, cadastrar, renomear, inativar e reativar. */
    INSTITUICOES_CONSULTAR("instituicoes:consultar"),
    INSTITUICOES_CADASTRAR("instituicoes:cadastrar"),
    INSTITUICOES_EDITAR("instituicoes:editar"),
    INSTITUICOES_ALTERAR_SITUACAO("instituicoes:alterar-situacao"),
    /** Vínculos cadastrais UC → usina (pela usina e pela ficha do associado). */
    VINCULOS_USINA_CONSULTAR("vinculos-usina:consultar"),
    VINCULOS_USINA_CRIAR("vinculos-usina:criar"),
    VINCULOS_USINA_ENCERRAR("vinculos-usina:encerrar"),
    /** Contratos: lista, detalhe, documento e trilha. */
    CONTRATOS_CONSULTAR("contratos:consultar"),
    /** Gerar, enviar e reenviar contratos para assinatura (e a prévia com os dados reais). */
    CONTRATOS_ENVIAR("contratos:enviar"),
    /** Cancelar a solicitação de assinatura ainda não concluída. */
    CONTRATOS_CANCELAR("contratos:cancelar"),
    /** Funil de vendas: oportunidades, detalhe, visão geral e a configuração (etapas, motivos e critérios). */
    FUNIL_CONSULTAR("funil:consultar"),
    /** Criar oportunidades, movê-las no funil, ligar o contrato, registrar o resultado e as tarefas. */
    FUNIL_EDITAR("funil:editar"),
    /** Metas comerciais: lista, catálogo de indicadores, apuração, detalhe por indicador e exportação (M13). */
    METAS_CONSULTAR("metas:consultar"),
    /** Criar, editar e excluir metas de meses ainda abertos. */
    METAS_EDITAR("metas:editar"),
    /** Comissões: lista, detalhe com histórico, resumo por vendedor, resultado comercial e exportação (M13). */
    COMISSOES_CONSULTAR("comissoes:consultar"),
    /** Aprovar as comissões apuradas do mês (nunca a própria), fechar o mês, estornar e sincronizar. */
    COMISSOES_APROVAR("comissoes:aprovar"),
    /** Registrar o pagamento da comissão aprovada. */
    COMISSOES_PAGAR("comissoes:pagar"),
    /** Cobranças: lista, detalhe, PDF, exportação, links e renegociações (M12). */
    COBRANCAS_CONSULTAR("cobrancas:consultar"),
    /** Gerar cobranças (avulsa e lote), nova tentativa, links Pix e eventos do webhook da Devex. */
    COBRANCAS_EMITIR("cobrancas:emitir"),
    /** Cancelar e alterar o vencimento (com pré-consulta de pagamento na Solução 360). */
    COBRANCAS_CANCELAR("cobrancas:cancelar"),
    /** Disponibilizar a cobrança registrada ao associado. */
    COBRANCAS_DISPONIBILIZAR("cobrancas:disponibilizar"),
    /**
     * Registrar a baixa manual de uma cobrança histórica do GDASH em aberto (data, valor e observação), enquanto ela
     * não migra para a Solução 360 (10/12/2026).
     */
    COBRANCAS_GDASH_BAIXAR("cobrancas-gdash:baixar"),
    /** Acompanhamento de inadimplência: quadro, casos, cobranças vencidas e histórico (11/12/2026). */
    INADIMPLENCIA_CONSULTAR("inadimplencia:consultar"),
    /** Mover os casos no quadro, registrar contatos e ações, acordos e parcelas, e atribuir o responsável. */
    INADIMPLENCIA_TRATAR("inadimplencia:tratar"),
    /** Portal do cliente: convidar pessoas, revogar acessos e ver a trilha da API do cliente no associado (M14). */
    PORTAL_GERENCIAR_ACESSOS("portal:gerenciar-acessos"),
    /** Publicar nova versão dos termos de uso e da política de privacidade do app/portal (M14). */
    PORTAL_PUBLICAR_TERMOS("portal:publicar-termos"),
    /** Pendências cadastrais: lista, detalhe e tratamento registrado. */
    PENDENCIAS_CONSULTAR("pendencias:consultar"),
    /**
     * Tratar pendências: abrir à mão, atribuir, resolver e corrigir o CPF/CNPJ (só dentro da pendência; decisão
     * provisória de 06/12/2026).
     */
    PENDENCIAS_TRATAR("pendencias:tratar"),
    /** Faturas da concessionária de uma UC: consultar as registradas, as importações e o arquivo original. */
    FATURAS_CONCESSIONARIA_CONSULTAR("faturas-concessionaria:consultar"),
    /** Importar o arquivo da fatura para a UC, conferir e registrar, ou descartar a importação. */
    FATURAS_CONCESSIONARIA_IMPORTAR("faturas-concessionaria:importar"),
    /**
     * Conferir a fatura registrada com a conferência pendente (segunda via ou inserção manual sem energia
     * compensada); separada do processamento (decisão provisória de 06/12/2026).
     */
    FATURAS_CONCESSIONARIA_CONFERIR("faturas-concessionaria:conferir"),
    /** Fila, conversa, linha do tempo, histórico, estado do canal e a própria presença. */
    ATENDIMENTO_CONSULTAR("atendimento:consultar"),
    ATENDIMENTO_ASSUMIR("atendimento:assumir"),
    /** Responder (só o responsável) e ser destinatário de transferências. */
    ATENDIMENTO_RESPONDER("atendimento:responder"),
    ATENDIMENTO_TRANSFERIR("atendimento:transferir"),
    ATENDIMENTO_ENCERRAR("atendimento:encerrar"),
    ATENDIMENTO_VINCULAR_ASSOCIADO("atendimento:vincular-associado"),
    /** Consultar e reprocessar eventos do webhook em falha. */
    ATENDIMENTO_REPROCESSAR("atendimento:reprocessar"),
    /** Definir setor e etiquetas do atendimento em andamento (só o responsável atual). */
    ATENDIMENTO_CLASSIFICAR("atendimento:classificar"),
    /** Indicadores do atendimento (Dashboard): espera, 1ª resposta, duração e desempenho por atendente. */
    ATENDIMENTO_CONSULTAR_INDICADORES("atendimento:consultar-indicadores"),
    /** Cadastro de setores do atendimento (a consulta acompanha {@code atendimento:consultar}). */
    SETORES_CADASTRAR("setores:cadastrar"),
    SETORES_EDITAR("setores:editar"),
    /** Ativar e desativar setores. */
    SETORES_ALTERAR_SITUACAO("setores:alterar-situacao"),
    /** Cadastro de etiquetas do atendimento (a consulta acompanha {@code atendimento:consultar}). */
    ETIQUETAS_CADASTRAR("etiquetas:cadastrar"),
    ETIQUETAS_EDITAR("etiquetas:editar"),
    /** Ativar e desativar etiquetas. */
    ETIQUETAS_ALTERAR_SITUACAO("etiquetas:alterar-situacao"),
    /** Ligar ou desligar a triagem inicial pelo WhatsApp e escolher o setor de cada opção do menu. */
    TRIAGEM_CONFIGURAR("triagem:configurar"),
    /** Catálogo de respostas rápidas: consultar (inclui o seletor da conversa). */
    RESPOSTAS_RAPIDAS_CONSULTAR("respostas-rapidas:consultar"),
    /**
     * Cadastrar, editar, ativar e desativar as respostas rápidas compartilhadas com a equipe (decisão provisória de
     * 06/12/2026). As pessoais, cada atendente ({@code atendimento:responder}) gerencia as suas.
     */
    ATENDIMENTO_GERENCIAR_RESPOSTAS("atendimento:gerenciar-respostas"),
    /** Dados da empresa e parâmetros do sistema, com o histórico de cada parâmetro. */
    CONFIGURACOES_CONSULTAR("configuracoes:consultar"),
    /** Editar os dados da empresa e alterar parâmetros (com justificativa). */
    CONFIGURACOES_EDITAR("configuracoes:editar"),
    /** Registro de auditoria das configurações, somente leitura. */
    AUDITORIA_CONSULTAR("auditoria:consultar"),
    /**
     * Relatório de revisão do administrador: cancelamentos de cobrança, mudanças de vencimento e baixas manuais do
     * GDASH, com autor, data, valor e motivo, filtrável por período e usuário, com exportação CSV (10/12/2026).
     */
    AUDITORIA_CONSULTAR_FINANCEIRO("auditoria:consultar-financeiro"),
    /** Simulador de economia: usar o simulador e ler a configuração vigente (15/12/2026). */
    SIMULADOR_USAR("simulador:usar"),
    /**
     * Configuração do simulador (tarifas, impostos, bandeiras, COSIP, usina e reajuste), com versões e auditoria. A
     * tarifa sem tributos dela é a da cobrança.
     */
    SIMULADOR_CONFIGURAR("simulador:configurar"),
    /** Modelos de documento: lista, versões, campos disponíveis e prévia. */
    DOCUMENTOS_CONSULTAR("documentos:consultar"),
    /** Criar e renomear modelos e editar o rascunho. */
    DOCUMENTOS_EDITAR("documentos:editar"),
    /** Tornar o rascunho a versão disponível (a usada ao gerar documentos). */
    DOCUMENTOS_DISPONIBILIZAR("documentos:disponibilizar");

    private final String autoridade;

    Permissao(String autoridade) {
        this.autoridade = autoridade;
    }

    /** Valor usado como {@code GrantedAuthority} no Spring Security. */
    public String autoridade() {
        return autoridade;
    }

    public static Set<Permissao> de(Collection<Perfil> perfis) {
        Set<Permissao> permissoes = EnumSet.noneOf(Permissao.class);
        perfis.forEach(perfil -> permissoes.addAll(perfil.permissoes()));
        return permissoes;
    }
}
