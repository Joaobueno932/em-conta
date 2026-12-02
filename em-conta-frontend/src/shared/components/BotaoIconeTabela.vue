<script setup lang="ts">
/**
 * Botão só com ícone das barras de tabela ("Importar" e "Exportar" de AS-02, lidos pelo MCP figma):
 * borda, raio de 10 px, 10 px de respiro e o ícone de 20,4 px. O rótulo vai para o leitor de tela e
 * para o title, já que o botão não tem texto.
 */
defineProps<{ icone: string; rotulo: string }>()
</script>

<template>
  <button type="button" class="botao-icone-tabela" :aria-label="rotulo" :title="rotulo">
    <img :src="icone" alt="" />
  </button>
</template>

<style scoped>
.botao-icone-tabela {
  display: inline-flex;
  flex-shrink: 0;
  padding: 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-superficie);
  cursor: pointer;
}

.botao-icone-tabela:hover {
  background: var(--cor-superficie-2);
}

/* O download vem do Figma em 24 px e a instância da barra o desenha a 20,4 px. */
.botao-icone-tabela img {
  display: block;
  width: 20.4px;
  height: 20.4px;
}
</style>
