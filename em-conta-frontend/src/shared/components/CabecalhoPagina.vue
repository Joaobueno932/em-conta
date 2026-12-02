<script setup lang="ts">
/**
 * Título e subtítulo das páginas de módulo (pranchas de 1672 × 1100: título de 38 px, subtítulo de
 * 16 px), com as ações principais à direita. A trilha (breadcrumb), quando há, vai no slot `trilha`.
 * As variantes seguem o "Page Header" lido pelo MCP figma nas pranchas de Associados: `modulo`
 * (Contratos, Pendências, Histórico: 40 px e 17 px) e `detalhe` (detalhe do contrato: 32 px e
 * 15 px; `assistente` é o mesmo de Novo contrato, sem o espaçamento negativo do título), com 4 px
 * entre as linhas e as ações centralizadas na altura do bloco. `cadastro` é o de Novo associado e
 * Editar cadastro (NA-01, ED-01): 34 px com −0,68 px e subtítulo de 15 px.
 */
withDefaults(
  defineProps<{
    titulo: string
    subtitulo?: string
    variante?: 'padrao' | 'modulo' | 'detalhe' | 'assistente' | 'cadastro'
  }>(),
  { variante: 'padrao' },
)
</script>

<template>
  <header class="cabecalho-pagina" :class="`cabecalho-pagina--${variante}`">
    <div class="textos">
      <slot name="trilha" />
      <h1>{{ titulo }}</h1>
      <p v-if="subtitulo">{{ subtitulo }}</p>
    </div>
    <div v-if="$slots.acoes" class="acoes-pagina">
      <slot name="acoes" />
    </div>
  </header>
</template>

<style scoped>
.cabecalho-pagina {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 12px 24px;
  margin-bottom: 14px;
}

.textos {
  min-width: 0;
}

h1 {
  margin: 0;
  font-size: 38px;
  font-weight: 700;
  line-height: 46px;
  letter-spacing: -0.01em;
}

p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 16px;
  line-height: 24px;
}

.acoes-pagina {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.cabecalho-pagina--modulo,
.cabecalho-pagina--detalhe,
.cabecalho-pagina--assistente,
.cabecalho-pagina--cadastro {
  align-items: center;
  gap: 12px;
  margin-bottom: 0;
}

.cabecalho-pagina--modulo .textos,
.cabecalho-pagina--detalhe .textos,
.cabecalho-pagina--assistente .textos,
.cabecalho-pagina--cadastro .textos {
  display: flex;
  flex: 1 0 0;
  flex-direction: column;
  gap: 4px;
}

.cabecalho-pagina--modulo h1,
.cabecalho-pagina--detalhe h1,
.cabecalho-pagina--assistente h1,
.cabecalho-pagina--cadastro h1,
.cabecalho-pagina--modulo p,
.cabecalho-pagina--detalhe p,
.cabecalho-pagina--assistente p,
.cabecalho-pagina--cadastro p {
  line-height: normal;
}

.cabecalho-pagina--cadastro h1 {
  font-size: 34px;
  letter-spacing: -0.68px;
}

.cabecalho-pagina--cadastro p {
  font-size: 15px;
}

.cabecalho-pagina--modulo h1 {
  font-size: 40px;
  letter-spacing: -0.8px;
}

.cabecalho-pagina--modulo p {
  font-size: 17px;
}

.cabecalho-pagina--detalhe h1 {
  font-size: 32px;
  letter-spacing: -0.64px;
}

.cabecalho-pagina--detalhe p,
.cabecalho-pagina--assistente p {
  font-size: 15px;
}

.cabecalho-pagina--assistente h1 {
  font-size: 32px;
  letter-spacing: 0;
}

.cabecalho-pagina--modulo .acoes-pagina,
.cabecalho-pagina--detalhe .acoes-pagina,
.cabecalho-pagina--assistente .acoes-pagina {
  margin-bottom: 0;
}

@media (max-width: 40rem) {
  h1,
  .cabecalho-pagina--modulo h1,
  .cabecalho-pagina--detalhe h1 {
    font-size: 28px;
    line-height: 34px;
  }
}
</style>
