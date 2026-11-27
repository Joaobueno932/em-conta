<script setup lang="ts">
/**
 * Estado vazio das listagens (componente "Sem resultados" do protótipo, lido pelo MCP figma):
 * círculo verde-claro de 100,3 px com o ícone, título de 23,8 px, texto de 14,45 px e, quando há,
 * a ação em botão de contorno verde ("Limpar busca"). As medidas fracionárias são as da instância
 * reduzida a 85 % nas pranchas.
 */
defineProps<{ titulo: string; texto: string; icone: string; acao?: string }>()
const emit = defineEmits<{ acao: [] }>()
</script>

<template>
  <div class="sem-resultados" role="status">
    <span class="circulo"><img :src="icone" alt="" /></span>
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
  gap: 10.2px;
  padding: 13.6px 0;
  line-height: normal;
  text-align: center;
}

.circulo {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100.3px;
  height: 100.3px;
  border-radius: 51px;
  background: var(--cor-destaque-suave);
}

.circulo img {
  display: block;
}

strong {
  font-size: 23.8px;
  font-weight: 700;
}

p {
  margin: 0;
  color: var(--cor-texto-2);
  font-size: 14.45px;
}

.acao {
  padding: 10.2px 28.9px;
  border: 1.275px solid var(--cor-destaque);
  border-radius: 8.5px;
  background: var(--cor-superficie);
  color: var(--cor-destaque);
  font: inherit;
  font-size: 12.75px;
  font-weight: 500;
  line-height: normal;
  cursor: pointer;
}

.acao:hover {
  background: var(--cor-destaque-suave);
}
</style>
