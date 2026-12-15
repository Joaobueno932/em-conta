# Dados de demonstração (somente local)

Os dados de demonstração servem para testar o sistema no computador. São **sintéticos**: nomes, CPFs, UCs, e-mails e
valores são gerados no código, e nada vem de planilha real. Só existem no profile `local` e só rodam quando
`EMCONTA_DEMO_HABILITADO=true`. Podem rodar de novo sem problema: nada é duplicado.

## Como rodar

Com a infraestrutura do Compose no ar (`infra/`, `docker compose up -d --wait`), suba a API com a variável:

```powershell
docker build -t em-conta-backend .
docker run -d --name emconta-api --network em-conta_default -p 127.0.0.1:8080:8080 `
  -e SPRING_PROFILES_ACTIVE=local,api -e DB_HOST=mysql -e DB_PORT=3306 `
  -e SPRING_MAIL_HOST=mailpit -e SPRING_MAIL_PORT=1025 `
  -e EMCONTA_DEMO_HABILITADO=true `
  --env-file infra/armazenamento.env em-conta-backend
```

Os dados entram na subida, antes de a API atender. O log mostra uma linha "Demonstração local: …" por etapa.

## O que é criado

A tabela segue a ordem de execução.

| Etapa | Onde | O quê |
|---|---|---|
| 1 | `acesso` | Usuários ativos: administração, financeiro, vendas e gestão de créditos, no domínio `demo.emconta.local`. A senha de teste fica em `emconta.demo.senha` (`application-local.yml`). |
| 2 | `usinas` | 3 instituições (investidores) e 5 usinas, sendo 2 de locação. |
| 3 | `configuracoes` | Parâmetros de teste: desconto padrão 20%, dia de vencimento 10, comissão 12%. Passam pela alteração auditada. |
| 4 | `documentos` | Um modelo "Aviso de inadimplência" por aviso da régua, com versão disponível. O texto é de exemplo. |
| 5 | `portal` | Termos de uso do app com texto de exemplo, publicados só se ainda não houver termos. |
| 6 | `importacao` | Pelo importador do GDASH, com planilhas geradas em memória: 20 associados e 3 oportunidades no funil. Detalhes abaixo. |
| 7 | `faturamento` | Faturas da concessionária (inserção manual) dos dois últimos meses das UCs ativas, mais a inadimplência. Detalhes abaixo. |
| 8 | `atendimento` | Uma conversa de WhatsApp aguardando na fila, com a primeira mensagem do contato. Nada é enviado. |

**Etapa 6, importação.** Os 20 associados são 11 ativos, 3 aguardando ativação, 2 inativos, 2 beneméritos e 2 em
locação, com UCs, vínculos com usina e uma vendedora convidada. As 3 oportunidades do funil são 2 pendentes de
assinatura e 1 perdida. As cobranças históricas incluem pagas, aguardando pagamento e vencidas, com 5 a 400 dias de
atraso e duas marcas de negativação (SCPC e protesto).

**Etapa 7, inadimplência.** O quadro é sincronizado, um caso fica "Em acordo" com uma parcela vencida e três casos
recebem a pessoa do financeiro como responsável. A etapa também confere os avisos no sino e tira a foto do dia.

Os ids do GDASH começam com `DEMO-` e os e-mails terminam em `@demo.emconta.local`. Os vencimentos acompanham a data do
dia. Numa execução em outro dia, o importador atualiza as datas das mesmas cobranças sintéticas e registra a mudança,
sem criar cobranças novas.
