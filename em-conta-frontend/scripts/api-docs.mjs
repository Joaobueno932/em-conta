// Páginas estáticas da documentação da API (Redoc) em ../em-conta-backend/docs/api/, para entregar a quem for
// consumir a API sem abrir o Swagger (que só existe no profile local):
//
//   - redoc.standalone.js (Redoc 3.3.0, MIT), versionado uma vez só, sem CDN;
//   - <grupo>.json, cópia do contrato versionado de cada grupo (contract/);
//   - <grupo>.html, página pequena que carrega o JSON ao lado com o Redoc local.
//
// As páginas usam módulo JavaScript e buscam o JSON: abra por um servidor HTTP estático
// (ex.: `npx http-server ../em-conta-backend/docs/api`), não direto do disco.
//
//   npm run api-docs          gera as páginas e copia os JSON
//   npm run api-docs:check    falha se algum JSON ou página estiver desatualizado (usado no verify)
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const backend = fileURLToPath(new URL('../../em-conta-backend/', import.meta.url))
const destino = join(backend, 'docs', 'api')
const GRUPOS = [
  { contrato: 'openapi.json', nome: 'interna', titulo: 'Em Conta API — sistema interno' },
  {
    contrato: 'openapi-cliente.json',
    nome: 'cliente',
    titulo: 'Em Conta API — app/portal do cliente',
  },
  {
    contrato: 'openapi-integracoes.json',
    nome: 'integracoes',
    titulo: 'Em Conta API — webhooks de integração',
  },
]
const conferir = process.argv.includes('--check')

if (!existsSync(join(backend, 'contract'))) {
  console.log('Backend não encontrado ao lado do frontend; páginas da API não conferidas.')
  process.exit(0)
}

function pagina(g) {
  return `<!doctype html>
<html lang="pt-BR">
  <head>
    <meta charset="utf-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1" />
    <title>${g.titulo}</title>
  </head>
  <body>
    <noscript>Esta documentação precisa de JavaScript.</noscript>
    <redoc spec-url="${g.nome}.json"></redoc>
    <script type="module" src="redoc.standalone.js"></script>
  </body>
</html>
`
}

const esperados = GRUPOS.flatMap((g) => [
  [`${g.nome}.json`, readFileSync(join(backend, 'contract', g.contrato), 'utf8')],
  [`${g.nome}.html`, pagina(g)],
])

if (!existsSync(join(destino, 'redoc.standalone.js'))) {
  console.error('docs/api/redoc.standalone.js ausente (Redoc 3.3.0, versionado uma vez só).')
  process.exit(1)
}

let desatualizados = 0
for (const [arquivo, conteudo] of esperados) {
  const caminho = join(destino, arquivo)
  if (conferir) {
    const semCr = (t) => t.replace(/\r\n/g, '\n')
    if (!existsSync(caminho) || semCr(readFileSync(caminho, 'utf8')) !== semCr(conteudo)) {
      console.error(`docs/api/${arquivo} desatualizado: rode npm run api-docs`)
      desatualizados++
    }
  } else {
    mkdirSync(destino, { recursive: true })
    writeFileSync(caminho, conteudo)
    console.log(`docs/api/${arquivo} gerado.`)
  }
}
process.exit(desatualizados ? 1 : 0)
