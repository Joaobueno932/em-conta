import { render, screen } from '@testing-library/vue'
import { nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AvisosFlutuantes from '../AvisosFlutuantes.vue'
import { avisar, avisosAtivos, fecharAviso } from '../use-avisos'

function avisoDe(titulo: string) {
  const aviso = screen.getByText(titulo).closest('.aviso')
  if (!aviso) throw new Error(`aviso "${titulo}" não encontrado`)
  return aviso
}

describe('avisos flutuantes', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => {
    for (const a of avisosAtivos.value) fecharAviso(a.id)
    vi.useRealTimers()
  })

  it('tom erro tem cor de erro, ícone de X e o prefixo "Erro:" no título', async () => {
    render(AvisosFlutuantes)
    avisar('Meta não excluída', 'A meta tem apuração fechada.', undefined, 'erro')
    await nextTick()

    const aviso = avisoDe('Meta não excluída')
    expect(aviso.classList).toContain('aviso--erro')
    expect(aviso.querySelector('strong')?.textContent).toBe('Erro: Meta não excluída')
    expect(aviso.querySelector('img')?.getAttribute('src')).toMatch(/x-circulo-22-erro/)
    expect(screen.getByRole('status').textContent).toContain('Erro: Meta não excluída')
  })

  it('sucesso e info não levam o prefixo nem o ícone de erro', async () => {
    render(AvisosFlutuantes)
    avisar('Meta criada')
    avisar('Download iniciado', undefined, undefined, 'info')
    await nextTick()

    for (const [titulo, tom, icone] of [
      ['Meta criada', 'aviso--sucesso', /check-circulo-22/],
      ['Download iniciado', 'aviso--info', /informacao-22-info/],
    ] as const) {
      const aviso = avisoDe(titulo)
      expect(aviso.classList).toContain(tom)
      expect(aviso.querySelector('strong')?.textContent).toBe(titulo)
      expect(aviso.querySelector('img')?.getAttribute('src')).toMatch(icone)
    }
    expect(screen.queryByText(/Erro:/)).toBeNull()
  })

  it('o aviso de erro some sozinho como os demais', async () => {
    render(AvisosFlutuantes)
    avisar('Aprovação não concluída', undefined, undefined, 'erro')
    await nextTick()
    expect(screen.getByText('Aprovação não concluída')).toBeTruthy()

    vi.advanceTimersByTime(6000)
    await nextTick()
    expect(screen.queryByText('Aprovação não concluída')).toBeNull()
  })
})
