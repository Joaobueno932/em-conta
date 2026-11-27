<script setup lang="ts">
/**
 * Estado vazio e de erro das listagens (componente "Sem resultados" do protótipo, lido pelo MCP
 * figma): círculo com o ícone, título em negrito, texto cinza e, quando há, a ação em botão de
 * contorno verde ("Limpar busca", "Tentar novamente"). As pranchas usam a mesma instância reduzida:
 * 85 % em Contratos e 80 % em Pendências e Histórico — `escala` reproduz cada uma a partir das medidas
 * do componente (círculo de 118 px, título de 28 px, texto de 17 px). `tom="erro"` é o círculo
 * vermelho-claro do erro ao carregar.
 */
withDefaults(
  defineProps<{
    titulo: string
    texto: string
    icone: string
    acao?: string
    escala?: number
    tom?: 'destaque' | 'erro'
  }>(),
  { escala: 0.85, tom: 'destaque' },
)
const emit = defineEmits<{ acao: [] }>()
</script>

<template>
  <div
    class="sem-resultados"
    :role="tom === 'erro' ? 'alert' : 'status'"
    :style="{ '--escala': escala }"
  >
    <span class="circulo" :class="`circulo--${tom}`"><img :src="icone" alt="" /></span>
    <strong>{{ titulo }}</strong>
    <p>{{ texto }}</p>
    <button v-if="acao" type="button" class="acao" @click="emit('acao')">{{ acao }}</button>
  </div>
</template>

<style scoped>
.sem-resultados {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: calc(12px * var(--escala));
  padding: calc(16px * var(--escala)) 0;
  line-height: normal;
  text-align: center;
}

.circulo {
  display: flex;
  align-items: center;
  justify-content: center;
  width: calc(118px * var(--escala));
  height: calc(118px * var(--escala));
  border-radius: calc(60px * var(--escala));
  background: var(--cor-destaque-suave);
}

.circulo--erro {
  background: var(--cor-erro-fundo);
}

.circulo img {
  display: block;
}

strong {
  font-size: calc(28px * var(--escala));
  font-weight: 700;
}

p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: calc(17px * var(--escala));
}

.acao {
  padding: calc(12px * var(--escala)) calc(34px * var(--escala));
  border: calc(1.5px * var(--escala)) solid var(--cor-destaque);
  border-radius: calc(10px * var(--escala));
  background: var(--cor-superficie);
  color: var(--cor-destaque);
  font: inherit;
  font-size: calc(15px * var(--escala));
  font-weight: 500;
  line-height: normal;
  cursor: pointer;
}

.acao:hover {
  background: var(--cor-destaque-suave);
}
</style>
