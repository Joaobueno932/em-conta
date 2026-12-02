<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'

import alertaCampo from '@/shared/assets/figma/alerta-18-erro-campo.svg'
import curvaBase from '@/shared/assets/figma/sessao-curva-base.svg'
import curvaTopo from '@/shared/assets/figma/sessao-curva-topo.svg'
import faixaBase from '@/shared/assets/figma/sessao-faixa-base.svg'
import faixaTopo from '@/shared/assets/figma/sessao-faixa-topo.svg'
import MarcaEmConta from '@/shared/components/MarcaEmConta.vue'

/**
 * Estrutura das telas de sessão (Entrar, Esqueceu sua senha?, Criar nova senha) pelas pranchas
 * "🔐 Sessão", lidas pelo MCP figma (LG-01 a NS-07): fundo com os oito vetores do quadro e cartão de
 * 440 px centralizado, com a logo, a divisória e o título, 16 px entre os blocos. O conteúdo de cada
 * tela vai no slot padrão; avisos de sessão (sessão expirada) vão no slot `aviso`, entre a divisória
 * e o título.
 */
const props = defineProps<{ titulo: string }>()

// Quando o estado muda (e-mail enviado, link expirado, senha alterada), o título muda e recebe o
// foco, para que o leitor de tela anuncie a nova tela.
const tituloEl = ref<HTMLHeadingElement | null>(null)
watch(
  () => props.titulo,
  () => nextTick(() => tituloEl.value?.focus()),
)

/**
 * Vetores do fundo com as posições do quadro (LG-01, nó 525:61438): a caixa, o giro e a margem da
 * imagem dentro do giro são os do Figma. Os de cima ficam presos ao canto superior direito; os de
 * baixo, ao inferior esquerdo.
 */
interface Camada {
  imagem: string
  caixa: Record<string, number>
  giro?: { graus: number; largura: number; altura: number }
  margem: string
}
const curvasTopo = [
  [-80.63, -339],
  [-104.42, -396],
  [-150.42, -413],
].map(([right, top]): Camada => ({
  imagem: curvaTopo,
  caixa: { right: right!, top: top!, width: 633.423, height: 904.884 },
  giro: { graus: -112.58, largura: 840, altura: 336.678 },
  margem: '-0.3% 0 -0.21% 0',
}))
const curvasBase = [
  [-619, -430.55],
  [-663, -452.55],
  [-757, -474.55],
].map(([left, bottom]): Camada => ({
  imagem: curvaBase,
  caixa: { left: left!, bottom: bottom!, width: 1732.546, height: 1168.547 },
  giro: { graus: 27.08, largura: 1726, altura: 430 },
  margem: '-0.23% 0 -0.2% 0',
}))
const CAMADAS: Camada[] = [
  ...curvasTopo,
  {
    imagem: faixaTopo,
    caixa: { right: -42, top: -14.5, width: 625.5, height: 334.5 },
    margem: '-0.7% -3.13% -1.26% -3.18%',
  },
  {
    imagem: faixaBase,
    caixa: { left: -200, bottom: -162.7, width: 1174.236, height: 539.697 },
    giro: { graus: 8.48, largura: 1131, altura: 377 },
    margem: '-4.42% -1.22% -3.83% -0.98%',
  },
  ...curvasBase,
]
const px = (medidas: Record<string, number>) =>
  Object.fromEntries(Object.entries(medidas).map(([k, v]) => [k, `${v}px`]))
const alertaCampoUrl = `url("${alertaCampo}")`
</script>

<template>
  <div class="sessao">
    <div class="fundo" aria-hidden="true">
      <div v-for="(c, i) in CAMADAS" :key="i" class="camada" :style="px(c.caixa)">
        <div
          v-if="c.giro"
          class="giro"
          :style="{
            width: `${c.giro.largura}px`,
            height: `${c.giro.altura}px`,
            transform: `rotate(${c.giro.graus}deg)`,
          }"
        >
          <span class="imagem" :style="{ inset: c.margem }"><img :src="c.imagem" alt="" /></span>
        </div>
        <span v-else class="imagem" :style="{ inset: c.margem }"
          ><img :src="c.imagem" alt=""
        /></span>
      </div>
    </div>

    <main class="cartao-sessao">
      <MarcaEmConta />
      <div class="divisoria" />
      <slot name="aviso" />
      <h1 ref="tituloEl" tabindex="-1">{{ titulo }}</h1>
      <slot />
    </main>
  </div>
</template>

<style scoped>
.sessao {
  position: relative;
  display: grid;
  place-items: center;
  box-sizing: border-box;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 24px 16px;
  overflow: hidden;
  background: var(--cor-fundo);
}

.fundo {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.camada {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
}

.giro {
  position: relative;
  flex: none;
}

.camada > .imagem,
.giro > .imagem {
  position: absolute;
}

.imagem img {
  display: block;
  width: 100%;
  height: 100%;
}

/* Card — Entrar: 440 px, 32 × 36 px de respiro, raio de 18 px e 16 px entre os blocos. */
.cartao-sessao {
  position: relative;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 16px;
  width: 100%;
  max-width: 440px;
  padding: 32px 36px;
  border: 1px solid var(--cor-borda);
  border-radius: 18px;
  background: var(--cor-superficie);
  line-height: normal;
}

.cartao-sessao > :deep(.marca-em-conta) {
  align-self: center;
}

.divisoria {
  height: 1px;
  background: var(--cor-borda);
}

h1 {
  margin: 0;
  color: var(--cor-texto);
  font-size: 22px;
  font-weight: 700;
  line-height: normal;
  text-align: center;
}

h1:focus {
  outline: none;
}

/* Conteúdo das telas (vem dos slots): formulários com 16 px entre os campos. */
.cartao-sessao :deep(form),
.cartao-sessao :deep(.bloco) {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* Input do protótipo: rótulo de 14 px Medium com "*" vermelho, caixa de 42 px (11 × 14 px de
   respiro, raio de 8 px, texto de 15 px) a 6 px do rótulo. */
.cartao-sessao :deep(.campo) {
  gap: 6px;
  margin: 0;
}

.cartao-sessao :deep(label) {
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 500;
  line-height: normal;
}

.cartao-sessao :deep(.obrigatorio) {
  color: var(--cor-erro-icone);
}

.cartao-sessao :deep(input) {
  box-sizing: border-box;
  width: 100%;
  height: 42px;
  padding: 0 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  font: inherit;
  font-size: 15px;
}

/* Input em erro: borda de 1,5 px e o alerta de 18 px no fim da caixa (depois do olho, na senha). */
.cartao-sessao :deep(input[aria-invalid='true']) {
  padding: 0 41.5px 0 13.5px;
  border: 1.5px solid var(--cor-erro-icone);
  background: var(--cor-superficie) v-bind(alertaCampoUrl) no-repeat right 13.5px center / 18px 18px;
}

.cartao-sessao :deep(.campo-senha input) {
  padding-right: 42px;
}

.cartao-sessao :deep(.campo-senha input[aria-invalid='true']) {
  padding-right: 69.5px;
}

.cartao-sessao :deep(.campo-senha button.alternar) {
  right: 7px;
}

.cartao-sessao :deep(.campo-senha:has(input[aria-invalid='true']) button.alternar) {
  right: 34.5px;
}

.cartao-sessao :deep(.ajuda) {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 12px;
  line-height: normal;
}

.cartao-sessao :deep(.ajuda--erro) {
  color: var(--cor-erro-icone);
}

.cartao-sessao :deep(.descricao) {
  margin: 0;
  color: var(--cor-texto);
  font-size: 14px;
  line-height: normal;
}

.cartao-sessao :deep(.descricao--suave) {
  color: var(--cor-texto-2);
  font-size: 13px;
}

/* Mensagem de erro do formulário: 14 px vermelho, centralizada em 276 px. */
.cartao-sessao :deep(.resumo-erro) {
  align-self: center;
  max-width: 276px;
  margin: 0;
  color: var(--cor-erro-icone);
  font-size: 14px;
  line-height: normal;
  text-align: center;
}

/* Botão principal (Button do protótipo): gradiente, 11 × 20 px, raio de 10 px, seta de 19,2 px. */
.cartao-sessao :deep(.principal) {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  box-sizing: border-box;
  width: 100%;
  min-height: 41.2px;
  padding: 11px 20px;
  border: none;
  border-radius: 10px;
  background: var(--gradiente-primario);
  color: var(--cor-texto-sobre-destaque);
  font: inherit;
  font-size: 15px;
  font-weight: 500;
  line-height: normal;
  text-decoration: none;
  cursor: pointer;
}

.cartao-sessao :deep(.principal img) {
  display: block;
}

.cartao-sessao :deep(.principal:hover:not(:disabled)) {
  background: var(--cor-destaque-forte);
}

/* Durante o envio o botão mantém o texto (o spinner do protótipo é exportado vazio). */
.cartao-sessao :deep(.principal:disabled) {
  opacity: 1;
  cursor: progress;
}

/* "Esqueci minha senha": 13 px Medium sublinhado, à direita, 8 px abaixo da senha. */
.cartao-sessao :deep(.link-lateral) {
  align-self: flex-end;
  margin: -8px 0 0;
  font-size: 13px;
  font-weight: 500;
  line-height: normal;
}

.cartao-sessao :deep(.link-lateral a),
.cartao-sessao :deep(.link-voltar a),
.cartao-sessao :deep(.link-voltar button) {
  color: var(--cor-destaque-forte);
  font-weight: 500;
  text-decoration: underline;
  text-underline-position: from-font;
}

/* "Voltar ao Login" e "Tentar outro e-mail": seta de 16 px a 4 px do texto, centralizados. */
.cartao-sessao :deep(.link-voltar) {
  display: flex;
  justify-content: center;
  margin: 0;
  font-size: 13px;
  line-height: normal;
}

.cartao-sessao :deep(.link-voltar > a),
.cartao-sessao :deep(.link-voltar > button) {
  display: inline-flex;
  align-items: flex-start;
  gap: 4px;
  padding: 0;
  border: none;
  background: none;
  font: inherit;
  font-weight: 500;
  cursor: pointer;
}

.cartao-sessao :deep(.link-voltar img) {
  display: block;
}

/* Aviso de sessão expirada: alerta-suave, 12 × 14 px, relógio de 18 px a 10 px do texto de 13 px. */
.cartao-sessao :deep(.alerta) {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 12px 14px;
  border: none;
  border-radius: 8px;
  color: var(--cor-texto);
  font-size: 13px;
  line-height: normal;
}

.cartao-sessao :deep(.alerta img) {
  display: block;
  flex-shrink: 0;
}

.cartao-sessao :deep(.alerta--aviso) {
  background: var(--cor-alerta-suave);
}

.cartao-sessao :deep(.alerta--sucesso) {
  background: var(--cor-destaque-suave);
}

.cartao-sessao :deep(.alerta--info) {
  background: var(--cor-superficie-2);
}

/* Celular: cartão na largura disponível e vetores do fundo pela metade. */
@media (max-width: 30rem) {
  .cartao-sessao {
    padding: 24px 20px;
  }

  .fundo {
    transform: scale(0.5);
    transform-origin: center;
  }
}
</style>
