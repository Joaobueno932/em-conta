<script setup lang="ts">
import { computed, ref } from 'vue'

import { campo, type Bloco } from './documentos.mock'

/**
 * A folha A4 do modelo (DE-02 e PV-01 a PV-04, pelo PDF): cabeçalho "EM CONTA — Energia Renovável ·
 * Documento modelo", título, os blocos e o rodapé. Em `editar`, cada parágrafo é editável e os campos
 * `{{chave}}` viram fichas verdes não editáveis (vermelhas quando não reconhecidos); o bloco de UCs é a
 * tabela repetível. Em `campos`, a prévia mostra as fichas; em `dados`, os valores de exemplo
 * destacados em amarelo e os ausentes em vermelho.
 */
const props = defineProps<{
  titulo: string
  blocos: Bloco[]
  modo: 'editar' | 'leitura' | 'campos' | 'dados'
  dados?: Record<string, string>
  ucs?: Record<string, string>[]
}>()
const emit = defineEmits<{
  alterar: [blocos: Bloco[]]
  naoReconhecido: [chave: string]
  configurarUcs: []
}>()

const raiz = ref<HTMLElement | null>(null)
let ultimo: { indice: number; faixa: Range } | null = null

const escapar = (t: string) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
function ficha(chave: string) {
  const c = campo(chave)
  if (props.modo === 'dados') {
    const valor = props.dados?.[chave]
    return valor
      ? `<mark class="valor">${escapar(valor)}</mark>`
      : `<mark class="valor ausente">${escapar(c?.rotulo ?? chave)} · não informado</mark>`
  }
  return c
    ? `<span class="ficha" contenteditable="false" data-campo="${chave}">${escapar(c.rotulo)}</span>`
    : `<button type="button" class="ficha ficha--erro" contenteditable="false" data-campo="${chave}">Campo não reconhecido: {{${escapar(chave)}}}</button>`
}
const html = (texto: string) =>
  escapar(texto).replace(/\{\{(\w+)\}\}/g, (_, chave: string) => ficha(chave))

/** Texto do parágrafo de volta, com as fichas como `{{chave}}`. */
function serializar(el: HTMLElement): string {
  let t = ''
  el.childNodes.forEach((n) => {
    if (n.nodeType === Node.TEXT_NODE) t += n.textContent ?? ''
    else if (n instanceof HTMLElement && n.dataset.campo) t += `{{${n.dataset.campo}}}`
    else t += n.textContent ?? ''
  })
  return t.replace(/ /g, ' ')
}
function aoEditar() {
  const els = raiz.value?.querySelectorAll<HTMLElement>('[data-bloco]') ?? []
  const novos = props.blocos.map((b, i) => {
    const el = [...els].find((e) => Number(e.dataset.bloco) === i)
    return b.tipo !== 'ucs' && el ? { ...b, texto: serializar(el) } : b
  })
  emit('alterar', novos)
}
function lembrarCursor(indice: number) {
  const sel = window.getSelection?.()
  if (sel && sel.rangeCount) ultimo = { indice, faixa: sel.getRangeAt(0).cloneRange() }
}
function aoClicar(e: MouseEvent) {
  const alvo = (e.target as HTMLElement).closest<HTMLElement>('.ficha--erro')
  if (alvo?.dataset.campo) emit('naoReconhecido', alvo.dataset.campo)
}

/** "Inserir campo" e o painel de campos (DE-03): na posição do cursor ou no fim do último parágrafo. */
function inserirCampo(chave: string) {
  const els = [...(raiz.value?.querySelectorAll<HTMLElement>('[data-bloco]') ?? [])].filter(
    (e) => e.isContentEditable,
  )
  const temp = document.createElement('span')
  temp.innerHTML = ficha(chave)
  const no = temp.firstChild!
  const alvo = ultimo && els.find((e) => Number(e.dataset.bloco) === ultimo!.indice)
  if (alvo && ultimo && alvo.contains(ultimo.faixa.startContainer)) {
    ultimo.faixa.insertNode(no)
    ultimo.faixa.setStartAfter(no)
  } else els[els.length - 1]?.append(' ', no)
  aoEditar()
}
defineExpose({ inserirCampo })

const editavel = computed(() => props.modo === 'editar')
const celula = (uc: Record<string, string>, chave: string) =>
  props.modo === 'dados' ? (uc[chave] ?? '—') : ''
</script>

<template>
  <!-- TM-04: o papel fica claro em qualquer tema ("papel preservado"). -->
  <div ref="raiz" class="folha tema-claro-fixo" :class="`folha--${modo}`" @click="aoClicar">
    <p class="cabecalho-folha">EM CONTA — Energia Renovável · Documento modelo</p>
    <h2 class="titulo-folha">{{ titulo.toUpperCase() }}</h2>
    <p class="subtitulo-folha">
      {{
        modo === 'dados'
          ? 'Prévia com dados ilustrativos · não gera contrato'
          : 'Modelo demonstrativo · conteúdo não aprovado juridicamente'
      }}
    </p>
    <template v-for="(b, i) in blocos" :key="`${i}-${b.tipo}`">
      <h3 v-if="b.tipo === 'titulo'" class="secao">{{ b.texto }}</h3>
      <div
        v-else-if="b.tipo === 'paragrafo'"
        class="paragrafo"
        :data-bloco="i"
        :contenteditable="editavel ? 'true' : 'false'"
        :aria-label="editavel ? `Parágrafo ${i + 1}` : undefined"
        :role="editavel ? 'textbox' : undefined"
        :aria-multiline="editavel ? 'true' : undefined"
        @input="aoEditar"
        @keyup="lembrarCursor(i)"
        @mouseup="lembrarCursor(i)"
        v-html="html(b.texto) || (editavel ? '' : '&nbsp;')"
      />
      <div v-else class="bloco-ucs" :class="{ editavel }">
        <button v-if="editavel" type="button" class="rotulo-bloco" @click="emit('configurarUcs')">
          Bloco repetível · uma linha por UC do contrato
        </button>
        <table>
          <thead>
            <tr>
              <th v-for="c in b.colunas" :key="c">
                {{
                  {
                    uc_numero: 'Nº da UC',
                    uc_endereco: 'Endereço',
                    uc_consumo: 'Consumo médio',
                    desconto: 'Desconto',
                  }[c] ??
                  campo(c)?.rotulo ??
                  c
                }}
              </th>
            </tr>
          </thead>
          <tbody>
            <template v-if="modo === 'dados'">
              <tr v-for="(uc, n) in ucs ?? []" :key="n">
                <td v-for="c in b.colunas" :key="c">{{ celula(uc, c) }}</td>
              </tr>
            </template>
            <tr v-else>
              <td v-for="c in b.colunas" :key="c">
                <span class="ficha" :class="{ 'ficha--erro': !campo(c) }">{{
                  campo(c)?.rotulo ?? c
                }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
    <p class="rodape-folha">
      <span>Conteúdo demonstrativo — não é texto jurídico aprovado</span>
      <span>Página 1 de 3</span>
    </p>
  </div>
</template>

<style scoped>
/* Folha: 595 × 842 (A4 a 72 dpi), margens de 36 px, Times New Roman de 11 px. */
.folha {
  box-sizing: border-box;
  width: 595px;
  min-height: 842px;
  padding: 28px 36px 24px;
  background: #fff;
  box-shadow: 0 2px 10px rgb(13 38 20 / 12%);
  color: #1e2420;
  font-family: 'Times New Roman', Times, serif;
  font-size: 11px;
  line-height: 1.6;
}

.cabecalho-folha,
.rodape-folha {
  margin: 0;
  color: #9aa19c;
  font-family: Inter, system-ui, sans-serif;
  font-size: 8px;
}

.titulo-folha {
  margin: 24px 0 2px;
  font-size: 15px;
  font-weight: 700;
  text-align: center;
}

.subtitulo-folha {
  margin: 0 0 14px;
  color: #7a817c;
  font-size: 9px;
  font-style: italic;
  text-align: center;
}

.secao {
  margin: 12px 0 6px;
  font-size: 11px;
  font-weight: 700;
}

.paragrafo {
  min-height: 1.6em;
  margin: 0 0 6px;
  border-radius: 2px;
  outline: none;
}

.folha--editar .paragrafo:hover,
.folha--editar .paragrafo:focus {
  background: #f7faf8;
}

.paragrafo :deep(.ficha),
.bloco-ucs .ficha {
  display: inline-block;
  margin: 0 2px;
  padding: 0 6px;
  border: 1px solid var(--cor-destaque-borda);
  border-radius: 10px;
  background: var(--cor-destaque-suave);
  color: var(--cor-destaque-forte);
  font-family: Inter, system-ui, sans-serif;
  font-size: 10.6px;
  font-weight: 500;
  line-height: 1.5;
}

.paragrafo :deep(.ficha--erro),
.bloco-ucs .ficha--erro {
  border-color: #f3c9c6;
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
  cursor: pointer;
}

.paragrafo :deep(.valor) {
  padding: 0 3px;
  background: #fff3b0;
  color: inherit;
}

.paragrafo :deep(.valor.ausente) {
  background: var(--cor-erro-suave);
  color: var(--cor-erro);
}

.folha--campos .paragrafo :deep(.ficha) {
  background: #fff3b0;
  border-color: #f0dc7a;
  color: #6d5a00;
}

.bloco-ucs {
  margin: 4px 0 10px;
}

.bloco-ucs.editavel {
  padding: 4px;
  border: 1px dashed var(--cor-destaque);
  background: #f7fbf8;
}

.rotulo-bloco {
  margin-bottom: 4px;
  padding: 0;
  border: none;
  background: none;
  color: var(--cor-destaque-forte);
  font-family: Inter, system-ui, sans-serif;
  font-size: 10px;
  font-weight: 600;
  cursor: pointer;
}

.bloco-ucs table {
  width: 100%;
  border-collapse: collapse;
}

.bloco-ucs th,
.bloco-ucs td {
  padding: 4px 6px;
  border-bottom: 1px solid #e8ece9;
  font-family: Inter, system-ui, sans-serif;
  font-size: 10px;
  text-align: left;
}

.bloco-ucs th {
  background: #f2f4f2;
  font-weight: 600;
}

.rodape-folha {
  display: flex;
  justify-content: space-between;
  margin-top: 40px;
}
</style>
