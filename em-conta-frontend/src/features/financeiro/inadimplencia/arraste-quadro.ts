import { computed, nextTick, onBeforeUnmount, reactive, ref, type Ref } from 'vue'

import type { Cartao, Coluna } from './inadimplencia-api'

/**
 * Arrastar e soltar do quadro de inadimplência por eventos de ponteiro (mouse, toque e caneta):
 *
 * - o cartão "levanta" (sombra, escala e leve rotação) e acompanha o ponteiro;
 * - um espaço reservado marca a posição de destino, e a coluna de destino fica destacada;
 * - os outros cartões abrem espaço com transição (TransitionGroup da página) e o cartão encaixa ao soltar;
 * - solto noutra coluna, o cartão fica lá "pendente" enquanto o modal do movimento está aberto; cancelar o devolve à
 *   coluna de origem com animação (FLIP).
 *
 * Com `prefers-reduced-motion: reduce`, nada é animado (as posições mudam na hora). Esc cancela o arraste.
 */
export interface Pendente {
  id: number
  origem: Coluna
  destino: Coluna
  indice: number
  confirmado: boolean
}

/** Distância (px) que o ponteiro precisa andar para virar arraste (abaixo disso é clique). */
const LIMIAR = 6
const DURACAO_MS = 220

export function movimentoReduzido(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia('(prefers-reduced-motion: reduce)').matches
    : false
}

export function useArrasteQuadro(opcoes: {
  podeTratar: Ref<boolean>
  aoSoltar: (k: Cartao, destino: Coluna) => void
}) {
  const estado = reactive({
    cartao: null as Cartao | null,
    ativo: false,
    x: 0,
    y: 0,
    dx: 0,
    dy: 0,
    largura: 0,
    altura: 0,
    inicioX: 0,
    inicioY: 0,
    alvo: null as Coluna | null,
    indice: 0,
    indiceOrigem: 0,
    soltando: false,
  })
  const pendente = ref<Pendente | null>(null)
  let ignorarClique = false

  /** Coluna e posição onde o espaço reservado aparece (a origem, quando não está sobre outra coluna). */
  const vaga = computed(() => {
    if (!estado.cartao || !estado.ativo) return null
    return estado.alvo
      ? { coluna: estado.alvo, indice: estado.indice }
      : { coluna: estado.cartao.coluna, indice: estado.indiceOrigem }
  })

  function aoPressionar(e: PointerEvent, k: Cartao, indiceOrigem: number) {
    if (!opcoes.podeTratar.value || e.button !== 0 || estado.soltando) return
    const alvo = e.currentTarget as HTMLElement
    const r = alvo.getBoundingClientRect()
    Object.assign(estado, {
      cartao: k,
      ativo: false,
      inicioX: e.clientX,
      inicioY: e.clientY,
      dx: e.clientX - r.left,
      dy: e.clientY - r.top,
      largura: r.width,
      altura: r.height,
      x: r.left,
      y: r.top,
      alvo: null,
      indice: 0,
      indiceOrigem,
    })
    window.addEventListener('pointermove', aoMover)
    window.addEventListener('pointerup', aoLargar)
    window.addEventListener('pointercancel', cancelar)
    window.addEventListener('keydown', aoTeclar)
  }

  function aoMover(e: PointerEvent) {
    const k = estado.cartao
    if (!k) return
    if (!estado.ativo) {
      if (Math.hypot(e.clientX - estado.inicioX, e.clientY - estado.inicioY) < LIMIAR) return
      estado.ativo = true
    }
    e.preventDefault()
    estado.x = e.clientX - estado.dx
    estado.y = e.clientY - estado.dy
    const coluna = document
      .elementFromPoint?.(e.clientX, e.clientY)
      ?.closest<HTMLElement>('[data-coluna]')
    const nome = (coluna?.dataset.coluna as Coluna | undefined) ?? null
    estado.alvo = nome && nome !== k.coluna ? nome : null
    if (coluna && estado.alvo) {
      const cartoes = Array.from(coluna.querySelectorAll<HTMLElement>('[data-cartao]')).filter(
        (el) => el.dataset.cartao !== String(k.id),
      )
      estado.indice = cartoes.filter((el) => {
        const r = el.getBoundingClientRect()
        return r.top + r.height / 2 < e.clientY
      }).length
    }
  }

  async function aoLargar() {
    remover()
    const k = estado.cartao
    if (!k || !estado.ativo) {
      estado.cartao = null
      return
    }
    ignorarClique = true
    setTimeout(() => (ignorarClique = false), 0)
    const destino = estado.alvo
    const indice = estado.indice
    await encaixar()
    const solto = !!destino && opcoes.podeTratar.value
    if (solto) pendente.value = { id: k.id, origem: k.coluna, destino, indice, confirmado: false }
    limpar()
    if (solto) opcoes.aoSoltar(k, destino!)
  }

  /** Leva o cartão levantado até o espaço reservado e espera a animação. */
  async function encaixar() {
    estado.soltando = true
    const flutuante = document.querySelector<HTMLElement>('[data-cartao-flutuante]')
    const espaco = document.querySelector<HTMLElement>('[data-vaga]')
    if (!flutuante || !espaco || movimentoReduzido() || typeof flutuante.animate !== 'function')
      return
    const r = espaco.getBoundingClientRect()
    const animacao = flutuante.animate(
      [
        {},
        {
          transform: `translate(${r.left - estado.x}px, ${r.top - estado.y}px) rotate(0deg) scale(1)`,
          boxShadow: '0 1px 2px rgb(0 0 0 / 10%)',
        },
      ],
      { duration: DURACAO_MS, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)', fill: 'forwards' },
    )
    await animacao.finished.catch(() => undefined)
  }

  function cancelar() {
    remover()
    limpar()
  }

  function aoTeclar(e: KeyboardEvent) {
    if (e.key === 'Escape') cancelar()
  }

  function limpar() {
    Object.assign(estado, { cartao: null, ativo: false, alvo: null, soltando: false })
  }

  function remover() {
    window.removeEventListener('pointermove', aoMover)
    window.removeEventListener('pointerup', aoLargar)
    window.removeEventListener('pointercancel', cancelar)
    window.removeEventListener('keydown', aoTeclar)
  }

  /** O clique que termina um arraste não abre o modal do caso. */
  const deveIgnorarClique = () => ignorarClique

  /** O movimento foi gravado: o cartão fica no destino até o quadro recarregar. */
  function confirmar() {
    if (pendente.value) pendente.value.confirmado = true
  }

  /** O quadro recarregou depois do movimento gravado: os dados já mostram a coluna certa. */
  function concluir() {
    if (pendente.value?.confirmado) pendente.value = null
  }

  /** O modal foi cancelado: o cartão volta à coluna de origem, animado (FLIP). */
  async function desfazer() {
    const p = pendente.value
    if (!p || p.confirmado) return
    const el = document.querySelector<HTMLElement>(`[data-cartao="${p.id}"]`)
    const antes = el?.getBoundingClientRect()
    pendente.value = null
    await nextTick()
    const depois = document.querySelector<HTMLElement>(`[data-cartao="${p.id}"]`)
    if (!antes || !depois || movimentoReduzido() || typeof depois.animate !== 'function') return
    const r = depois.getBoundingClientRect()
    depois.animate(
      [
        { transform: `translate(${antes.left - r.left}px, ${antes.top - r.top}px)` },
        { transform: 'translate(0, 0)' },
      ],
      { duration: DURACAO_MS + 80, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)' },
    )
  }

  onBeforeUnmount(remover)

  return {
    estado,
    pendente,
    vaga,
    aoPressionar,
    deveIgnorarClique,
    confirmar,
    concluir,
    desfazer,
  }
}
