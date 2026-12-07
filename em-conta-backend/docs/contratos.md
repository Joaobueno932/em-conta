# Contratos e assinatura eletrônica (M9, V38)

Decisões provisórias de 06/12/2026 (ver decisoes-provisorias.md).

## Geração

`POST /api/v1/contratos` (`associadoId`, `ucIds`, `modeloId`) gera o documento da **versão disponível** do modelo
escolhido em Documentos (M8), com os campos do catálogo preenchidos pelo cadastro:

- pessoa contratante: nome, CPF/CNPJ completo e formatado, telefone e e-mail do primeiro contato que os tem,
  endereço, CEP e cidade/UF;
- UCs: número e endereço (o consumo médio sai "—" até a fatura ser a fonte);
- contratada: razão social e CNPJ de Configurações › Empresa;
- número do contrato: `CT-AAAA-NNNN` (ano de criação e id);
- condições comerciais (desconto, valor previsto, vencimento e proposta) saem "—" até a proposta existir (DP-02).

O PDF fica no armazenamento privado; o contrato guarda o modelo e a versão usados. `POST /contratos/previa` gera a
mesma coisa sem gravar (NC-05). Para gerar, o associado precisa de um e-mail num contato (`ASSOCIADO_SEM_EMAIL`) e o
modelo precisa de versão disponível (`MODELO_SEM_VERSAO_DISPONIVEL`).

## Assinatura

- Interface `AssinaturaEletronica`; o provedor real ainda não foi contratado e roda o `AssinaturaFalsa`
  (`emconta.assinatura.provedor` ausente ou `falso`), que não manda nada para fora.
- **Ordem sequencial**: signatário 1 = o associado (e-mail do contato); signatário 2 = a Em Conta (quem gerou o
  contrato). Só o da vez recebe o pedido; quando ele assina, o próximo recebe (`PARCIAL`); todos assinados,
  `ASSINADO` e o evento `ContratoAssinado`. Uma recusa: `RECUSADO` e `ContratoRecusado`. Quem gerou é avisado no
  sino nos dois casos.
- Falha do sistema de assinatura: o contrato fica `RASCUNHO`, com o evento `FALHA_ENVIO`, e pode ser reenviado
  (`POST …/{id}/envio`).
- O retorno chega por `Contratos.registrarRetorno`; com o falso, `POST …/{id}/assinaturas/simulacao` simula o retorno
  do signatário da vez (homologação).
- **Lembretes**: a cada 15 min (`emconta.contratos.lembretes`), o signatário da vez sem assinar há
  `LEMBRETE_ASSINATURA_HORAS` horas (desde o envio ou o último lembrete) recebe um lembrete; parâmetro sem valor,
  nenhum lembrete.

## Cancelamento

`POST …/{id}/cancelamento` (`versao`, `motivo`, `observacao`) enquanto `RASCUNHO`, `AGUARDANDO` ou `PARCIAL`. Motivos
(`GET …/motivos-cancelamento`): os das pranchas — "Dados do documento incorretos", "Signatário incorreto", "Documento
enviado em duplicidade", "Associado desistiu da adesão" — e "Outro", que exige a observação (ao menos 5 caracteres).

## Permissões

`contratos:consultar` (lista, detalhe, documento, motivos), `contratos:enviar` (candidatos, prévia, criação, reenvio,
simulação) e `contratos:cancelar`. Só o ADMINISTRADOR.

## Pendências

- Provedor real de assinatura (link de assinatura, documento assinado e trilha de auditoria vêm dele).
- Condições comerciais pela proposta (DP-02); signatários adicionais (representante legal de PJ, testemunhas).
