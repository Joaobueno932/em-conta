import { computed, ref } from 'vue'

/**
 * Tema da interface (UM-02..UM-04 e TM-01..TM-06): Claro, Escuro ou "Usar tema do sistema". A
 * escolha fica neste navegador (localStorage) e vira `data-tema` em <html>; os tokens de
 * tokens.css fazem o resto. No modo sistema, segue `prefers-color-scheme` e muda junto com ele.
 */
export type PreferenciaTema = 'claro' | 'escuro' | 'sistema'

const CHAVE = 'em-conta:tema'
const ROTULOS: Record<PreferenciaTema, string> = {
  claro: 'Claro',
  escuro: 'Escuro',
  sistema: 'Sistema',
}

function lerPreferencia(): PreferenciaTema {
  try {
    const salvo = localStorage.getItem(CHAVE)
    if (salvo === 'claro' || salvo === 'escuro' || salvo === 'sistema') return salvo
  } catch {
    /* sem armazenamento: vale o claro */
  }
  return 'claro'
}

const preferencia = ref<PreferenciaTema>(lerPreferencia())
const consultaSistema =
  typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia('(prefers-color-scheme: dark)')
    : null
const sistemaEscuro = ref(consultaSistema?.matches ?? false)
consultaSistema?.addEventListener?.('change', (e) => (sistemaEscuro.value = e.matches))

const aplicado = computed<'claro' | 'escuro'>(() =>
  preferencia.value === 'sistema' ? (sistemaEscuro.value ? 'escuro' : 'claro') : preferencia.value,
)

function aplicar() {
  if (typeof document === 'undefined') return
  document.documentElement.dataset.tema = aplicado.value
}

/** Aplica o tema salvo ao abrir a aplicação. */
export function iniciarTema() {
  aplicar()
}

export function useTema() {
  function escolher(valor: PreferenciaTema) {
    preferencia.value = valor
    try {
      localStorage.setItem(CHAVE, valor)
    } catch {
      /* sem armazenamento: vale só nesta visita */
    }
    aplicar()
  }
  consultaSistema?.addEventListener?.('change', aplicar)
  return {
    preferencia,
    aplicado,
    rotulo: computed(() => ROTULOS[preferencia.value]),
    escolher,
  }
}
